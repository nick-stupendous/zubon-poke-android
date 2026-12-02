package com.pocket.repository

import com.pocket.app.App
import com.pocket.data.models.DomainItem
import com.pocket.data.models.toDomainItem
import com.pocket.local.db.AppDatabase
import com.pocket.local.db.ArticleEntity
import com.pocket.local.parser.LocalArticleParser
import com.pocket.sdk.Pocket
import com.pocket.sdk.api.generated.enums.ItemStatus
import com.pocket.sdk.api.generated.thing.Item
import com.pocket.sdk.api.generated.thing.PocketShare
import com.pocket.sdk.api.value.IdString
import com.pocket.sdk.api.value.Timestamp
import com.pocket.sdk.api.value.UrlString
import com.pocket.sdk.get
import com.pocket.sdk.getLocal
import com.pocket.sync.source.bindLocalAsFlow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

interface ItemRepository {
    suspend fun getDomainItem(url: String): DomainItem

    suspend fun getItemOrThrow(
        url: String,
        lookupStrategy: LookupStrategy = LookupStrategy.LocalCache,
    ): Item

    suspend fun getItem(
        url: String,
        lookupStrategy: LookupStrategy = LookupStrategy.LocalCache,
    ): Item?

    suspend fun getItemByShareSlug(slug: String): Item?

    fun getDomainItemFlow(url: String): Flow<DomainItem>
    fun toggleFavorite(item: Item)
    fun favorite(url: String)
    fun unfavorite(url: String)
    fun favorite(vararg items: Item)
    fun unFavorite(vararg items: Item)
    fun archive(item: Item)
    fun archive(url: String)
    fun archive(items: List<Item>)
    fun unArchive(item: Item)
    fun unArchive(url: String)
    fun unArchive(items: List<Item>)
    fun unArchive(vararg items: Item)
    fun toggleViewed(item: Item)
    fun markAsViewed(vararg items: Item)
    fun markAsNotViewed(vararg items: Item)
    fun markAsViewed(url: String)
    fun markAsNotViewed(url: String)
    fun delete(item: DomainItem)
    fun delete(item: Item)
    fun delete(url: String)
    fun delete(items: List<Item>)
    suspend fun save(url: String)
    fun setScrollPosition(
        url: String,
        position: Int,
        timeSpentViewing: Int,
    )

    enum class LookupStrategy {
        LocalCache,
        RemoteIfNotCached,
        ForceRemote,
    }
}

@Singleton
class SyncEngineItemRepository @Inject constructor(
    private val pocket: Pocket,
) : ItemRepository {

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private fun dao() = AppDatabase.getInstance(App.getApp()).articleDao()

    private fun Item.bestUrl(): String =
        given_url?.url ?: resolved_url?.url ?: id_url?.url ?: ""

    private fun Item.longId(): Long =
        item_id?.toLongOrNull() ?: -1L

    private fun ArticleEntity.toPocketItem(): Item {
        val words = plainText.trim().let { if (it.isEmpty()) 0 else it.split(Regex("\\s+")).size }
        return pocket.spec().things().item()
            .item_id(id.toString())
            .given_url(UrlString(url))
            .resolved_url(UrlString(url))
            .title(displayTitle)
            .excerpt(excerpt)
            .status(if (isArchived) ItemStatus.ARCHIVED else ItemStatus.UNREAD)
            .favorite(isFavorite)
            .is_article(true)
            .word_count(words)
            .time_added(Timestamp(savedAt / 1000L))
            .build()
    }

    override suspend fun getDomainItem(url: String): DomainItem =
        getItemOrThrow(url).toDomainItem()

    override suspend fun getItemOrThrow(
        url: String,
        lookupStrategy: ItemRepository.LookupStrategy,
    ): Item {
        val localEntity = dao().getByUrl(url)
            ?: dao().getAllSync().firstOrNull {
                it.url.equals(url, ignoreCase = true) ||
                    it.url.trimEnd('/').equals(url.trimEnd('/'), ignoreCase = true)
            }
        if (localEntity != null) {
            return localEntity.toPocketItem()
        }

        val item = pocket.getLocal(
            pocket.spec().things().item().given_url(UrlString(url)).build()
        )
        if (item != null) return item

        throw NoSuchElementException()
    }

    override suspend fun getItem(
        url: String,
        lookupStrategy: ItemRepository.LookupStrategy
    ): Item? {
        return try {
            getItemOrThrow(url, lookupStrategy)
        } catch (e: Exception) {
            null
        }
    }

    override suspend fun getItemByShareSlug(slug: String): Item? {
        val query = pocket.spec()
            .things()
            .getItemByShareSlug()
            .slug(IdString(slug))
            .build()
        return when (val result = pocket.get(query).result) {
            is PocketShare -> result.preview?._item()
            else -> null
        }
    }

    override fun getDomainItemFlow(
        url: String,
    ): Flow<DomainItem> = pocket.bindLocalAsFlow(
        pocket.spec()
            .things()
            .item()
            .given_url(UrlString(url))
            .build()
    ).map { it.toDomainItem() }

    override fun toggleFavorite(item: Item) {
        val nextFav = item.favorite != true
        ioScope.launch {
            dao().setFavoriteByUrlOrId(item.bestUrl(), item.longId(), nextFav)
        }
    }

    override fun favorite(url: String) {
        ioScope.launch { dao().setFavoriteByUrlOrId(url, -1L, true) }
    }

    override fun unfavorite(url: String) {
        ioScope.launch { dao().setFavoriteByUrlOrId(url, -1L, false) }
    }

    override fun favorite(vararg items: Item) {
        ioScope.launch {
            items.forEach { dao().setFavoriteByUrlOrId(it.bestUrl(), it.longId(), true) }
        }
    }

    override fun unFavorite(vararg items: Item) {
        ioScope.launch {
            items.forEach { dao().setFavoriteByUrlOrId(it.bestUrl(), it.longId(), false) }
        }
    }

    override fun archive(item: Item) {
        ioScope.launch { dao().setArchivedByUrlOrId(item.bestUrl(), item.longId(), true) }
    }

    override fun archive(url: String) {
        ioScope.launch { dao().setArchivedByUrlOrId(url, -1L, true) }
    }

    override fun archive(items: List<Item>) {
        ioScope.launch {
            items.forEach { dao().setArchivedByUrlOrId(it.bestUrl(), it.longId(), true) }
        }
    }

    override fun unArchive(item: Item) {
        ioScope.launch { dao().setArchivedByUrlOrId(item.bestUrl(), item.longId(), false) }
    }

    override fun unArchive(url: String) {
        ioScope.launch { dao().setArchivedByUrlOrId(url, -1L, false) }
    }

    override fun unArchive(items: List<Item>) {
        unArchive(*items.toTypedArray())
    }

    override fun unArchive(vararg items: Item) {
        ioScope.launch {
            items.forEach { dao().setArchivedByUrlOrId(it.bestUrl(), it.longId(), false) }
        }
    }

    override fun toggleViewed(item: Item) {}
    override fun markAsViewed(vararg items: Item) {}
    override fun markAsNotViewed(vararg items: Item) {}
    override fun markAsViewed(url: String) {}
    override fun markAsNotViewed(url: String) {}

    override fun delete(item: DomainItem) {
        ioScope.launch { dao().deleteByUrlOrId(item.idUrl, item.id?.toLongOrNull() ?: -1L) }
    }

    override fun delete(item: Item) {
        ioScope.launch { dao().deleteByUrlOrId(item.bestUrl(), item.longId()) }
    }

    override fun delete(url: String) {
        ioScope.launch { dao().deleteByUrlOrId(url, -1L) }
    }

    override fun delete(items: List<Item>) {
        ioScope.launch {
            items.forEach { dao().deleteByUrlOrId(it.bestUrl(), it.longId()) }
        }
    }

    override suspend fun save(url: String) {
        val entity = LocalArticleParser().fetchAndParse(url).getOrThrow()
        dao().insert(entity)
    }

    override fun setScrollPosition(
        url: String,
        position: Int,
        timeSpentViewing: Int,
    ) {}
}
