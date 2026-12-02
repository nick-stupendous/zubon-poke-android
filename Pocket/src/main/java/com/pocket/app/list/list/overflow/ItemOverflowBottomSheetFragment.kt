package com.pocket.app.list.list.overflow

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import com.ideashower.readitlater.databinding.FragItemOverflowBottomSheetBinding
import com.pocket.analytics.api.UiEntityable
import com.pocket.analytics.appevents.SavesTab
import com.pocket.app.PocketSingleton
import com.pocket.app.tags.ItemsTaggingFragment
import com.pocket.local.db.ArticleDao
import com.pocket.repository.HighlightRepository
import com.pocket.sdk.api.generated.thing.Item
import com.pocket.sdk.offline.cache.AssetUser
import com.pocket.sdk.util.AbsPocketBottomSheetDialogFragment
import com.pocket.sdk2.view.LazyAssetBitmap
import com.pocket.sync.value.putThing
import com.pocket.sync.value.thingArg
import com.pocket.ui.util.LazyBitmapDrawable
import com.pocket.util.android.enumArg
import com.pocket.util.android.putEnum
import com.pocket.util.asFragmentActivity
import com.pocket.util.collectWhenResumed
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@AndroidEntryPoint
class ItemOverflowBottomSheetFragment : AbsPocketBottomSheetDialogFragment() {

    @Inject
    lateinit var pocketSingleton: PocketSingleton

    @Inject
    lateinit var articleDao: ArticleDao

    @Inject
    lateinit var highlightRepository: HighlightRepository

    private val viewModel by viewModels<ItemOverflowBottomSheetViewModel>()

    private var _binding: FragItemOverflowBottomSheetBinding? = null
    private val binding: FragItemOverflowBottomSheetBinding
        get() = _binding!!

    private val savesTab by enumArg<SavesTab>(ARG_SAVES_TAB)
    private val item by thingArg(ARG_ITEM, Item.JSON_CREATOR)

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragItemOverflowBottomSheetBinding.inflate(inflater, container, false)
        binding.lifecycleOwner = viewLifecycleOwner
        binding.viewModel = viewModel
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupScreenStateObserver()
        setupImageUrlObserver()
        setupAnalytics()
        injectCustomOptions()
        viewModel.onInitialized(item, savesTab)
    }

    private fun injectCustomOptions() {
        val parent = binding.addTags.parent as? ViewGroup ?: return
        val index = parent.indexOfChild(binding.addTags)
        val density = resources.displayMetrics.density
        val padH = (20 * density).toInt()
        val padV = (14 * density).toInt()
        val textColor = ContextCompat.getColor(requireContext(), com.pocket.ui.R.color.pkt_text_primary)

        val renameRow = TextView(requireContext()).apply {
            text = "Rename Title, Folder & Tags"
            textSize = 16f
            setTextColor(textColor)
            setPadding(padH, padV, padH, padV)
            setOnClickListener { showRenameAndFolderDialog() }
        }
        val quotesRow = TextView(requireContext()).apply {
            text = "View Favorite Quotes / Highlights"
            textSize = 16f
            setTextColor(textColor)
            setPadding(padH, padV, padH, padV)
            setOnClickListener { showQuotesDialog() }
        }
        val downloadRow = TextView(requireContext()).apply {
            text = "Download Offline HTML"
            textSize = 16f
            setTextColor(textColor)
            setPadding(padH, padV, padH, padV)
            setOnClickListener {
                val u = item.id_url?.url ?: item.given_url?.url ?: item.display_title
                com.pocket.app.reader.ArticleDownloader.downloadArticleToDownloads(requireContext(), u)
                dismiss()
            }
        }
        parent.addView(renameRow, index)
        parent.addView(quotesRow, index + 1)
        parent.addView(downloadRow, index + 2)
    }

    private fun showQuotesDialog() {
        val url = item.id_url?.url ?: item.given_url?.url ?: return
        val ctx = requireContext()
        viewLifecycleOwner.lifecycleScope.launch {
            val quotes = highlightRepository.getHighlightsFlow(url).first()
            if (quotes.isEmpty()) {
                Toast.makeText(ctx, "No saved quotes yet — select text while reading to highlight!", Toast.LENGTH_LONG).show()
                return@launch
            }
            val labels = quotes.map { "“${it.quote}”" }.toTypedArray()
            AlertDialog.Builder(ctx)
                .setTitle("Favorite Quotes (${quotes.size})")
                .setItems(labels) { _, which ->
                    val chosen = quotes[which].quote
                    val clipboard = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("Quote", chosen))
                    Toast.makeText(ctx, "Copied quote to clipboard", Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("Close", null)
                .show()
        }
    }

    private fun showRenameAndFolderDialog() {
        val url = item.id_url?.url ?: item.given_url?.url ?: return
        val ctx = requireContext()
        viewLifecycleOwner.lifecycleScope.launch {
            val entity = withContext(Dispatchers.IO) { articleDao.getByUrl(url) }
            val density = resources.displayMetrics.density
            val pad = (20 * density).toInt()
            val container = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(pad, pad, pad, 0)
            }
            val titleInput = EditText(ctx).apply {
                hint = "Custom Title"
                setText(entity?.customTitle ?: entity?.originalTitle ?: item.display_title ?: "")
            }
            val folderInput = EditText(ctx).apply {
                hint = "Folder (e.g. Work/Research)"
                setText(entity?.folderPath ?: "Uncategorized")
            }
            val tagsInput = EditText(ctx).apply {
                hint = "Tags (comma-separated)"
                setText(entity?.tags ?: "")
            }
            container.addView(titleInput)
            container.addView(folderInput)
            container.addView(tagsInput)

            AlertDialog.Builder(ctx)
                .setTitle("Edit Title, Folder & Tags")
                .setView(container)
                .setPositiveButton("Save") { _, _ ->
                    val newTitle = titleInput.text.toString().trim()
                    val newFolder = folderInput.text.toString().trim().ifEmpty { "Uncategorized" }
                    val newTags = tagsInput.text.toString().trim()
                    viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
                        if (entity != null) {
                            articleDao.updateTitle(entity.id, newTitle)
                            articleDao.moveToFolder(entity.id, newFolder)
                            articleDao.updateTags(entity.id, newTags)
                        }
                        withContext(Dispatchers.Main) {
                            Toast.makeText(ctx, "Saved changes", Toast.LENGTH_SHORT).show()
                            dismiss()
                        }
                    }
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private fun setupScreenStateObserver() {
        viewModel.uiState.collectWhenResumed(viewLifecycleOwner) {
            when (it.screenState) {
                ItemOverflowBottomSheetScreenState.CLOSING -> dismiss()
                ItemOverflowBottomSheetScreenState.OPEN_TAG_SCREEN -> {
                    ItemsTaggingFragment.show(context?.asFragmentActivity(), item, null)
                    dismiss()
                }
                else -> {}
            }
        }
    }

    private fun setupImageUrlObserver() {
        viewModel.uiState.collectWhenResumed(viewLifecycleOwner) {
            binding.image.setImageDrawable(
                LazyBitmapDrawable(
                    LazyAssetBitmap(
                        it.imageUrl,
                        AssetUser.forItem(item.time_added, item.idkey())
                    )
                )
            )
        }
    }

    private fun setupAnalytics() {
        binding.addTags.setUiEntityType(UiEntityable.Type.BUTTON)
        binding.markAsViewed.setUiEntityType(UiEntityable.Type.BUTTON)
        binding.archive.setUiEntityType(UiEntityable.Type.BUTTON)
        binding.delete.setUiEntityType(UiEntityable.Type.BUTTON)
    }

    companion object {
        private const val ARG_ITEM = "item"
        private const val ARG_SAVES_TAB = "savesTab"

        fun newInstance(
            item: Item,
            savesTab: SavesTab,
        ) = ItemOverflowBottomSheetFragment().apply {
            arguments = Bundle().apply {
                putThing(ARG_ITEM, item)
                putEnum(ARG_SAVES_TAB, savesTab)
            }
        }
    }
}
