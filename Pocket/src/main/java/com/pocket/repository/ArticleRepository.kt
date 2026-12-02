package com.pocket.repository

import com.fasterxml.jackson.databind.node.ObjectNode
import com.pocket.data.models.ArticleImage
import com.pocket.local.db.ArticleDao
import com.pocket.local.parser.LocalArticleParser
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ArticleRepository @Inject constructor(
    private val articleDao: ArticleDao,
    private val parser: LocalArticleParser,
) {

    suspend fun getArticleHtml(
        url: String,
        forceRefresh: Boolean = false
    ): String {
        val existing = articleDao.getByUrl(url)
        if (existing != null && !forceRefresh && existing.cleanHtml.isNotBlank()) {
            return existing.cleanHtml
        }

        val parsed = parser.fetchAndParse(url).getOrNull()
        if (parsed != null) {
            val toSave = existing?.copy(
                cleanHtml = parsed.cleanHtml,
                plainText = parsed.plainText,
                originalTitle = parsed.originalTitle
            ) ?: parsed
            articleDao.insert(toSave)
            return toSave.cleanHtml
        }

        return existing?.cleanHtml ?: "<p>Unable to load article offline. <a href=\"$url\">Open in browser</a></p>"
    }

    fun getImages(url: String, imageWidth: Int): Flow<ArticleImage> = emptyFlow()

    suspend fun getVideoJson(url: String): List<ObjectNode> = emptyList()

    fun reportArticle(url: String) {
        // No-op: Mozilla backend shut down
    }
}
