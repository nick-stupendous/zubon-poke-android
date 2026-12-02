package com.pocket.app.home.saves

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pocket.analytics.ContentOpenTracker
import com.pocket.analytics.Tracker
import com.pocket.analytics.appevents.HomeEvents
import com.pocket.app.home.Home
import com.pocket.local.db.ArticleDao
import com.pocket.local.db.ArticleEntity
import com.pocket.repository.ItemRepository
import com.pocket.sdk.Pocket
import com.pocket.sdk.api.generated.enums.ItemStatus
import com.pocket.sdk.api.generated.thing.Item
import com.pocket.sdk.api.generated.thing.Tag
import com.pocket.sdk.api.value.Timestamp
import com.pocket.sdk.api.value.UrlString
import com.pocket.sdk2.view.ModelBindingHelper
import com.pocket.util.edit
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class RecentSavesViewModel @Inject constructor(
    private val pocket: Pocket,
    private val articleDao: ArticleDao,
    private val modelBindingHelper: ModelBindingHelper,
    private val itemRepository: ItemRepository,
    private val tracker: Tracker,
    private val contentOpenTracker: ContentOpenTracker,
) : ViewModel(), Home.SavesInteractions {

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState

    private val _recentSavesUiState = MutableStateFlow(listOf<SaveUiState>())
    val recentSavesUiState: StateFlow<List<SaveUiState>> = _recentSavesUiState

    private val _events = MutableSharedFlow<Home.Event>(extraBufferCapacity = 1)
    val events: SharedFlow<Home.Event> = _events

    override fun onInitialized() {
        setupSavesFlow()
    }

    private fun setupSavesFlow() {
        viewModelScope.launch {
            articleDao.getArticles(archived = false).collect { entities ->
                val items = entities.take(5).map { it.toSdkItem() }
                updateSaves(items)
            }
        }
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
private fun updateSaves(saves: List<Item>) {
_recentSavesUiState.edit {
saves.map { item ->
SaveUiState(
item = item,
title = item.display_title ?: "",
domain = item.display_domain ?: "",
timeToRead = modelBindingHelper.timeToReadEstimate(item) ?: "",
imageUrl = item.display_thumbnail?.url,
isCollection = item.collection?.slug != null,
isFavorited = item.favorite ?: false,
titleIsBold = item.viewed != true,
index = saves.indexOf(item)
)
}
}
_uiState.edit {
copy(
screenState = if (saves.isEmpty()) {
ScreenState.Empty
} else {
ScreenState.Saves
}
)
}
}
override fun onFavoriteClicked(item: Item, positionInList: Int) {
tracker.track(HomeEvents.recentSavesFavorite(positionInList))
itemRepository.toggleFavorite(item)
}
override fun onSaveOverflowClicked(item: Item, itemPosition: Int) {
tracker.track(HomeEvents.recentSavesOverflow(itemPosition))
_events.tryEmit(Home.Event.ShowSaveOverflow(item, itemPosition))
}
override fun onSeeAllSavesClicked() {
tracker.track(HomeEvents.recentSavesSeeAllClicked())
_events.tryEmit(Home.Event.GoToMyList)
}
override fun onItemClicked(item: Item, positionInList: Int) {
val targetUrl = item.id_url?.url ?: item.given_url?.url ?: return
contentOpenTracker.track(
HomeEvents.recentSavesCardContentOpen(
itemUrl = targetUrl,
positionInList = positionInList,
)
)
_events.tryEmit(Home.Event.GoToReader(targetUrl))
}
override fun onSaveViewed(positionInList: Int, url: String) {
tracker.track(HomeEvents.recentSavesImpression(positionInList, url))
}
data class UiState(
val screenState: ScreenState = ScreenState.Empty,
)
sealed class ScreenState(
val titleVisible: Boolean = false,
val recentSavesVisible: Boolean = false,
val recentSavesLoadingVisible: Boolean = false,
) {
object Loading : ScreenState(
recentSavesLoadingVisible = true,
titleVisible = true,
)
object Saves : ScreenState(
recentSavesVisible = true,
titleVisible = true,
)
object Empty : ScreenState()
}
data class SaveUiState(
val item: Item,
val title: String,
val domain: String,
val timeToRead: String,
val imageUrl: String?,
val isCollection: Boolean,
val isFavorited: Boolean,
val titleIsBold: Boolean,
val index: Int,
)
}
