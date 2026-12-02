package com.pocket.repository

import com.pocket.data.models.DomainItem
import com.pocket.data.models.ItemType
import com.pocket.data.models.toDomainItem
import com.pocket.local.db.ArticleDao
import com.pocket.local.db.ArticleEntity
import com.pocket.local.parser.LocalArticleParser
import com.pocket.sdk.Pocket
import com.pocket.sdk.api.generated.enums.ItemStatus
import com.pocket.sdk.api.generated.thing.Item
import com.pocket.sdk.api.value.UrlString
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LocalItemRepository @Inject constructor(
    private val pocket: Pocket,
    private val articleDao: ArticleDao,
    private val parser: LocalArticleParser,
) : ItemRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private fun ArticleEntity.toSdkItem(): Item =
        pocket.spec().things().item()
            .item_id(id.toString())
            .given_url(UrlString(url))
            .resolved_url(UrlString(url))
            .title(displayTitle)
            .excerpt(excerpt)
            .status(if (isArchived) ItemStatus.ARCHIVED else ItemStatus.UNREAD)
            .favorite(isFavorite)
            .is_article(true)
            .build()

    private fun ArticleEntity.toLocalDomainItem(): DomainItem =
        DomainItem(
            id = id.toString(),
            idUrl = url,
            displayTitle = displayTitle,
            type = ItemType.ARTICLE,
            isSaved = true,
            isArchived = isArchived,
            isFavorited = isFavorite,
            highlights = emptyList(),
            positions = emptyList(),
            isViewed = scrollPercentage > 0f,
            resolvedUrl = url,
            wordCount = plainText.split(Regex("\\s+")).size,
            videos = emptyList()
        )

    override suspend fun getDomainItem(url: String): DomainItem =
        articleDao.getByUrl(url)?.toLocalDomainItem()
            ?: getItemOrThrow(url).toDomainItem()

    override suspend fun getItemOrThrow(
        url: String,
        lookupStrategy: ItemRepository.LookupStrategy,
    ): Item {
        val local = articleDao.getByUrl(url)
        if (local != null) return local.toSdkItem()

        val parsed = parser.fetchAndParse(url).getOrThrow()
        val id = articleDao.insert(parsed)
        return parsed.copy(id = id).toSdkItem()
    }

    override suspend fun getItem(
        url: String,
        lookupStrategy: ItemRepository.LookupStrategy
    ): Item? = try {
        getItemOrThrow(url, lookupStrategy)
    } catch (_: Exception) {
        null
    }

    override suspend fun getItemByShareSlug(slug: String): Item? = null

    override fun getDomainItemFlow(url: String): Flow<DomainItem> =
        articleDao.getArticles(archived = false).map { list ->
            list.firstOrNull { it.url == url }?.toLocalDomainItem()
                ?: DomainItem(
                    id = null,
                    idUrl = url,
                    displayTitle = url,
                    type = ItemType.ARTICLE,
                    isSaved = false,
                    isArchived = false,
                    isFavorited = false,
                    highlights = emptyList(),
                    positions = emptyList(),
                    isViewed = false,
                    resolvedUrl = url,
                    wordCount = null,
                    videos = emptyList()
                )
        }

    override fun toggleFavorite(item: Item) {
        val url = item.id_url?.url ?: item.given_url?.url ?: return
        scope.launch {
            val existing = articleDao.getByUrl(url) ?: return@launch
            articleDao.setFavorite(existing.id, !existing.isFavorite)
        }
    }

    override fun favorite(url: String) {
        scope.launch { articleDao.getByUrl(url)?.let { articleDao.setFavorite(it.id, true) } }
    }

    override fun unfavorite(url: String) {
        scope.launch { articleDao.getByUrl(url)?.let { articleDao.setFavorite(it.id, false) } }
    }

    override fun favorite(vararg items: Item) {
        items.forEach { it.id_url?.url?.let(::favorite) }
    }

    override fun unFavorite(vararg items: Item) {
        items.forEach { it.id_url?.url?.let(::unfavorite) }
    }

    override fun archive(item: Item) {
        ((item.id_url?.url ?: item.given_url?.url))?.let(::archive)
    }

    override fun archive(url: String) {
        scope.launch { articleDao.getByUrl(url)?.let { articleDao.setArchived(it.id, true) } }
    }

    override fun archive(items: List<Item>) {
        items.forEach(::archive)
    }

    override fun unArchive(item: Item) {
        ((item.id_url?.url ?: item.given_url?.url))?.let(::unArchive)
    }

    override fun unArchive(url: String) {
        scope.launch { articleDao.getByUrl(url)?.let { articleDao.setArchived(it.id, false) } }
    }

    override fun unArchive(items: List<Item>) {
        items.forEach(::unArchive)
    }

    override fun unArchive(vararg items: Item) {
        items.forEach(::unArchive)
    }

    override fun toggleViewed(item: Item) {}
    override fun markAsViewed(vararg items: Item) {}
    override fun markAsNotViewed(vararg items: Item) {}
    override fun markAsViewed(url: String) {}
    override fun markAsNotViewed(url: String) {}

    override fun delete(item: DomainItem) = delete(item.idUrl)
    override fun delete(item: Item) {
        ((item.id_url?.url ?: item.given_url?.url))?.let(::delete)
    }

    override fun delete(url: String) {
        scope.launch { articleDao.deleteByUrl(url) }
    }

    override fun delete(items: List<Item>) {
        items.forEach(::delete)
    }

    override suspend fun save(url: String) {
        val existing = articleDao.getByUrl(url)
        if (existing != null) {
            articleDao.setArchived(existing.id, false)
            return
        }
        val parsed = parser.fetchAndParse(url).getOrElse {
            ArticleEntity(
                url = url,
                originalTitle = url,
                cleanHtml = "",
                plainText = url
            )
        }
        articleDao.insert(parsed)
    }

    override fun setScrollPosition(
        url: String,
        position: Int,
        timeSpentViewing: Int,
    ) {
        scope.launch {
            // Store normalized scroll progress reliably
            articleDao.updateScrollProgressByUrl(url, position.toFloat())
        }
    }
}
