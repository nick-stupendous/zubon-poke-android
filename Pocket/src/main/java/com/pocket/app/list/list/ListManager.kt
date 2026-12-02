package com.pocket.app.list.list

import com.pocket.local.db.ArticleDao
import com.pocket.local.db.ArticleEntity
import com.pocket.sdk.Pocket
import com.pocket.sdk.api.generated.enums.ItemFilterKey
import com.pocket.sdk.api.generated.enums.ItemSortKey
import com.pocket.sdk.api.generated.enums.ItemStatus
import com.pocket.sdk.api.generated.thing.Item
import com.pocket.sdk.api.generated.thing.Tag
import com.pocket.sdk.api.value.Timestamp
import com.pocket.sdk.api.value.UrlString
import com.pocket.sdk.util.data.DataSourceCache
import com.pocket.sdk2.api.legacy.PocketCache
import com.pocket.util.NoCompareMutableStateFlow
import com.pocket.util.NoCompareStateFlow
import com.pocket.util.prefs.Preferences
import com.pocket.util.prefs.StringPreference
import com.pocket.util.update
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ListManager @Inject constructor(
    private val pocket: Pocket,
    private val articleDao: ArticleDao,
    private val highlightRepository: com.pocket.repository.HighlightRepository,
    prefs: Preferences,
    private val pocketCache: PocketCache,
) {

    private val sortPreference: StringPreference = prefs.forUser("sort", ItemSortKey.NEWEST.value)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var collectJob: Job? = null

    private val _sortFilterState = MutableStateFlow(
        SortFilterState(
            sort = ItemSortKey.find(sortPreference.get()) ?: ItemSortKey.NEWEST,
        )
    )
    val sortFilterState: StateFlow<SortFilterState> = _sortFilterState
    private val _list = NoCompareMutableStateFlow<List<Any>>(listOf())
    val list: NoCompareStateFlow<List<Any>> = _list
    private val _loadState = MutableStateFlow(DataSourceCache.LoadState.LOADED)
    val loadState: StateFlow<DataSourceCache.LoadState> = _loadState

    var isSearching: Boolean = false
    var isRemoteData: Boolean = false

    init {
        refreshCache()
    }

    private fun ArticleEntity.toSdkItem(): Item {
        val tagList = buildList {
            if (folderPath.isNotBlank() && folderPath != "Uncategorized") {
                add(Tag.Builder().tag(folderPath).build())
            }
            tags.split(",").map { it.trim() }.filter { it.isNotBlank() }.forEach {
                add(Tag.Builder().tag(it).build())
            }
        }
        val words = plainText.trim().takeIf { it.isNotEmpty() }?.split(Regex("\\s+"))?.size ?: 0
        return pocket.spec().things().item()
            .item_id(id.toString())
            .given_url(UrlString(url))
            .resolved_url(UrlString(url))
            .title(displayTitle)
            .excerpt(excerpt)
            .status(if (isArchived) ItemStatus.ARCHIVED else ItemStatus.UNREAD)
            .favorite(isFavorite)
            .viewed(scrollPercentage > 0f)
            .is_article(true)
            .word_count(words)
            .time_added(Timestamp(savedAt / 1000L))
            .tags(tagList)
            .build()
    }

    private fun refreshCache() {
        collectJob?.cancel()
        val state = sortFilterState.value
        val archived = state.listStatus == ListStatus.ARCHIVE
        isRemoteData = false

        collectJob = scope.launch {
            articleDao.getArticles(archived = archived).collect { entities ->
                var filtered = entities

                if (state.filters.contains(ItemFilterKey.FAVORITE)) {
                    filtered = filtered.filter { it.isFavorite }
                }
                if (state.filters.contains(ItemFilterKey.HIGHLIGHTED)) {
                    val highlightedUrls = highlightRepository.getAllHighlightedUrls()
                    filtered = filtered.filter { it.url in highlightedUrls }
                }
                if (state.filters.contains(ItemFilterKey.NOT_TAGGED)) {
                    filtered = filtered.filter {
                        it.tags.isBlank() && (it.folderPath.isBlank() || it.folderPath == "Uncategorized")
                    }
                }
                if (state.filters.contains(ItemFilterKey.VIEWED)) {
                    filtered = filtered.filter { it.scrollPercentage > 0f }
                }
                if (state.filters.contains(ItemFilterKey.NOT_VIEWED)) {
                    filtered = filtered.filter { it.scrollPercentage <= 0f }
                }
                state.tag?.takeIf { it.isNotBlank() }?.let { targetTag ->
                    filtered = filtered.filter { e ->
                        e.folderPath.equals(targetTag, ignoreCase = true) ||
                            e.tags.split(",").any { it.trim().equals(targetTag, ignoreCase = true) }
                    }
                }
                val q = state.search.trim().lowercase()
                if (q.isNotEmpty()) {
                    filtered = filtered.filter { e ->
                        e.displayTitle.lowercase().contains(q) ||
                            e.url.lowercase().contains(q) ||
                            e.plainText.lowercase().contains(q) ||
                            e.tags.lowercase().contains(q) ||
                            e.folderPath.lowercase().contains(q)
                    }
                }

                filtered = when (state.sort) {
                    ItemSortKey.OLDEST -> filtered.sortedBy { it.savedAt }
                    ItemSortKey.SHORTEST -> filtered.sortedBy { it.plainText.length }
                    ItemSortKey.LONGEST -> filtered.sortedByDescending { it.plainText.length }
                    else -> filtered.sortedByDescending { it.savedAt }
                }

                val mappedItems: List<Any> = filtered.map { it.toSdkItem() }
                _list.update { mappedItems }
                _loadState.update { DataSourceCache.LoadState.LOADED }
            }
        }
    }

    fun loadNextPage() {
        // All local Room items load reactively
    }

    fun setTag(tag: String?) {
        _sortFilterState.update { it.copy(
            tag = tag,
            filters = listOf(ItemFilterKey.TAG)
        ) }
        refreshCache()
    }

    fun updateCurrentSort(itemSortKey: ItemSortKey) {
        sortPreference.set((itemSortKey).value)
        _sortFilterState.update { it.copy(
            sort = itemSortKey
        ) }
        refreshCache()
    }

    fun onFilterToggled(filterKey: ItemFilterKey) {
        _sortFilterState.update { it.copy(
            tag = null,
            filters = if (sortFilterState.value.filters.contains(filterKey)) {
                listOf()
            } else {
                listOf(filterKey)
            }
        ) }
        refreshCache()
    }

    fun addFilter(filterKey: ItemFilterKey) {
        _sortFilterState.update { it.copy(
            tag = null,
            filters = listOf(filterKey)
        ) }
        refreshCache()
    }

    fun clearFilters() {
        _sortFilterState.update { it.copy(
            tag = null,
            filters = listOf()
        ) }
        refreshCache()
    }

    fun setStatusFilter(statusFilter: ListStatus) {
        _sortFilterState.update { it.copy(
            tag = null,
            filters = listOf(),
            listStatus = statusFilter
        ) }
        refreshCache()
    }

    fun setSearchText(text: String) {
        _sortFilterState.update { it.copy(
            search = text
        ) }
        refreshCache()
    }
}

data class SortFilterState(
    val sort: ItemSortKey = ItemSortKey.NEWEST,
    val filters: List<ItemFilterKey> = mutableListOf(),
    val listStatus: ListStatus = ListStatus.SAVES,
    val tag: String? = null,
    val search: String = "",
)

enum class ListStatus {
    SAVES,
    ARCHIVE
}
