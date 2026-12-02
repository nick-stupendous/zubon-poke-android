package com.pocket.local.parser

import com.pocket.local.db.ArticleEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.dankito.readability4j.Readability4J
import org.jsoup.Jsoup
import java.io.File
import java.net.URI

class LocalArticleParser {

    private val webOnlyDomains = listOf(
        "youtube.com", "youtu.be", "x.com", "twitter.com",
        "facebook.com", "instagram.com", "tiktok.com", "vimeo.com"
    )

    private val directMediaExtensions = listOf(
        ".pdf", ".png", ".jpg", ".jpeg", ".gif", ".webp", ".svg", ".mp4", ".mp3"
    )

    suspend fun fetchAndParse(url: String, folder: String = "Uncategorized"): Result<ArticleEntity> =
        withContext(Dispatchers.IO) {
            try {
                val uri = URI(url.trim())
                val host = uri.host?.lowercase() ?: return@withContext Result.failure(IllegalArgumentException("Invalid URL"))
                val pathLower = uri.path?.lowercase() ?: ""

                // 1. Direct PDFs & Media files
                if (directMediaExtensions.any { pathLower.endsWith(it) }) {
                    val fileName = uri.path?.substringAfterLast('/')?.ifBlank { url } ?: url
                    val embedHtml = when {
                        pathLower.endsWith(".pdf") ->
                            "<p><strong>PDF Document:</strong> $fileName</p><p><a href=\"$url\">Open PDF in Web View</a></p>"
                        listOf(".png", ".jpg", ".jpeg", ".gif", ".webp", ".svg").any { pathLower.endsWith(it) } ->
                            "<img src=\"$url\" style=\"max-width:100%;height:auto;\" /><p><a href=\"$url\">Open original image</a></p>"
                        else ->
                            "<p><strong>Media Link:</strong> $fileName</p><p><a href=\"$url\">Open media in Web View</a></p>"
                    }
                    return@withContext Result.success(
                        ArticleEntity(
                            url = url,
                            originalTitle = fileName,
                            cleanHtml = embedHtml,
                            plainText = fileName,
                            excerpt = "Saved media ($host)",
                            folderPath = folder
                        )
                    )
                }

                // 2. Social Media & Video platforms (X, Facebook, YouTube, etc.)
                if (webOnlyDomains.any { host == it || host.endsWith(".$it") }) {
                    val pageTitle = try {
                        Jsoup.connect(url)
                            .userAgent("Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120.0.0.0 Mobile Safari/537.36")
                            .timeout(8_000)
                            .get()
                            .title()
                            .takeIf { it.isNotBlank() } ?: "$host link"
                    } catch (_: Exception) {
                        "$host link"
                    }

                    val webNoticeHtml = """
                        <p><strong>Saved from $host</strong></p>
                        <p>Social posts and videos open best in Web View.</p>
                        <p><a href="$url">Switch to Web View</a></p>
                    """.trimIndent()

                    return@withContext Result.success(
                        ArticleEntity(
                            url = url,
                            originalTitle = pageTitle,
                            cleanHtml = webNoticeHtml,
                            plainText = pageTitle,
                            excerpt = url,
                            folderPath = folder
                        )
                    )
                }

                // 3. Open Web Articles, Blogs, and Paywalled Previews
                val doc = Jsoup.connect(url)
                    .userAgent("Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120.0.0.0 Mobile Safari/537.36")
                    .timeout(15_000)
                    .ignoreHttpErrors(true)
                    .get()

                val readability = Readability4J(url, doc.html())
                val article = readability.parse()

                val title = article.title?.takeIf { it.isNotBlank() } ?: doc.title().ifBlank { url }
                val extractedContent = article.content?.takeIf { it.isNotBlank() }
                val cleanHtml = extractedContent ?: """
                    <p>Full article text could not be extracted (the site may require a login or subscription).</p>
                    <p><a href="$url">Switch to Web View to read on site</a></p>
                """.trimIndent()
                val plainText = article.textContent?.takeIf { it.isNotBlank() } ?: doc.body()?.text().orEmpty().ifBlank { title }

                Result.success(
                    ArticleEntity(
                        url = url,
                        originalTitle = title,
                        cleanHtml = cleanHtml,
                        plainText = plainText,
                        excerpt = article.excerpt ?: plainText.take(180),
                        folderPath = folder
                    )
                )
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    fun parsePocketExportHtml(htmlFile: File): List<ArticleEntity> {
        val doc = Jsoup.parse(htmlFile, "UTF-8")
        return doc.select("a").mapNotNull { link ->
            val href = link.attr("href").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val title = link.text().ifBlank { href }
            val tags = link.attr("tags")
            val timeAdded = link.attr("time_added").toLongOrNull()?.times(1000L) ?: System.currentTimeMillis()
            ArticleEntity(
                url = href,
                originalTitle = title,
                cleanHtml = "",
                plainText = title,
                tags = tags,
                savedAt = timeAdded
            )
        }
    }
}
