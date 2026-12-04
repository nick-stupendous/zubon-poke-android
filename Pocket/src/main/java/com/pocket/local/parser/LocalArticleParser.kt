package com.pocket.local.parser

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.webkit.WebView
import android.webkit.WebViewClient
import com.pocket.app.App
import com.pocket.local.db.ArticleEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import net.dankito.readability4j.Readability4J
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.io.File
import java.net.URI
import java.net.URL
import java.security.MessageDigest
import kotlin.coroutines.resume

class LocalArticleParser {

    private val webOnlyDomains = listOf(
        "youtube.com", "youtu.be", "x.com", "twitter.com",
        "facebook.com", "instagram.com", "tiktok.com", "vimeo.com"
    )

    private val directMediaExtensions = listOf(
        ".pdf", ".png", ".jpg", ".jpeg", ".gif", ".webp", ".svg", ".mp4", ".mp3"
    )

    private val readerSelectors = listOf(
        "#chapter-content", ".chapter-content", "#chapter-body", ".chapter-body",
        ".reading-content", ".reader-content", "#reader-content", ".chapter-inner",
        ".text-content", ".entry-content", ".post-content", ".novel-content",
        "[id*=chapter]", "[class*=chapter-text]", "[class*=reader-body]",
        "article", "main"
    )

    suspend fun fetchAndParse(url: String, folder: String = "Uncategorized"): Result<ArticleEntity> =
        withContext(Dispatchers.IO) {
            try {
                val cleanUrl = url.trim()
                val uri = URI(cleanUrl)
                val host = uri.host?.lowercase() ?: return@withContext Result.failure(IllegalArgumentException("Invalid URL"))
                val pathLower = uri.path?.lowercase() ?: ""

                if (directMediaExtensions.any { pathLower.endsWith(it) }) {
                    val fileName = uri.path?.substringAfterLast('/')?.ifBlank { cleanUrl } ?: cleanUrl
                    val embedHtml = when {
                        pathLower.endsWith(".pdf") ->
                            "<p><strong>PDF Document:</strong> $fileName</p><p><a href=\"$cleanUrl\">Open PDF in Web View</a></p>"
                        listOf(".png", ".jpg", ".jpeg", ".gif", ".webp", ".svg").any { pathLower.endsWith(it) } -> {
                            val localImg = downloadImageToLocal(cleanUrl) ?: cleanUrl
                            "<img src=\"$localImg\" style=\"max-width:100%;height:auto;\" /><p><a href=\"$cleanUrl\">Open original image</a></p>"
                        }
                        else ->
                            "<p><strong>Media Link:</strong> $fileName</p><p><a href=\"$cleanUrl\">Open media in Web View</a></p>"
                    }
                    return@withContext Result.success(
                        ArticleEntity(
                            url = cleanUrl,
                            originalTitle = fileName,
                            cleanHtml = embedHtml,
                            plainText = fileName,
                            excerpt = "Saved media ($host)",
                            folderPath = folder
                        )
                    )
                }

                if (webOnlyDomains.any { host == it || host.endsWith(".$it") }) {
                    val pageTitle = try {
                        Jsoup.connect(cleanUrl)
                            .userAgent("Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36")
                            .timeout(8_000)
                            .get()
                            .title()
                            .takeIf { it.isNotBlank() } ?: "$host link"
                    } catch (_: Exception) {
                        "$host link"
                    }
                    val webNoticeHtml = "<p><strong>Saved from $host</strong></p><p>Social posts and videos open best in Web View.</p><p><a href=\"$cleanUrl\">Switch to Web View</a></p>"
                    return@withContext Result.success(
                        ArticleEntity(
                            url = cleanUrl,
                            originalTitle = pageTitle,
                            cleanHtml = webNoticeHtml,
                            plainText = pageTitle,
                            excerpt = cleanUrl,
                            folderPath = folder
                        )
                    )
                }
                var rawHtml = ""
                var fallbackDocTitle = ""
                try {
                    val doc = Jsoup.connect(cleanUrl)
                        .userAgent("Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36")
                        .timeout(15_000)
                        .ignoreHttpErrors(true)
                        .followRedirects(true)
                        .get()
                    rawHtml = doc.html()
                    fallbackDocTitle = doc.title()
                } catch (_: Exception) {}

                var (bestHtml, bestText, bestTitle) = extractBestContent(cleanUrl, rawHtml, fallbackDocTitle)

                if (bestText.length < 350 || rawHtml.count { it == '<' } > 0 && Jsoup.parse(rawHtml).select("img").size >= 2) {
                    val renderedHtml = renderDomWithWebView(cleanUrl)
                    if (!renderedHtml.isNullOrBlank()) {
                        val (jsHtml, jsText, jsTitle) = extractBestContent(cleanUrl, renderedHtml, fallbackDocTitle)
                        if (jsText.length > bestText.length) {
                            bestHtml = jsHtml
                            bestText = jsText
                            if (jsTitle.isNotBlank()) bestTitle = jsTitle
                        }
                    }
                }

                val finalTitle = bestTitle.ifBlank { cleanUrl }
                val finalHtml = if (bestHtml.isNotBlank()) {
                    cacheImagesInHtml(bestHtml, cleanUrl)
                } else {
                    "<p>Full article text could not be extracted (the site may require a login or subscription).</p><p><a href=\"$cleanUrl\">Switch to Web View to read on site</a></p>"
                }
                val finalPlain = bestText.ifBlank { finalTitle }

                Result.success(
                    ArticleEntity(
                        url = cleanUrl,
                        originalTitle = finalTitle,
                        cleanHtml = finalHtml,
                        plainText = finalPlain,
                        excerpt = finalPlain.take(180),
                        folderPath = folder
                    )
                )
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private fun extractBestContent(url: String, html: String, fallbackTitle: String): Triple<String, String, String> {
        if (html.isBlank()) return Triple("", "", fallbackTitle)
        val doc: Document = Jsoup.parse(html, url)
        val title = doc.selectFirst("h1, .chapter-title, .entry-title, title")?.text()?.trim()
            ?.takeIf { it.isNotBlank() } ?: fallbackTitle

        val readability = Readability4J(url, html).parse()
        val rHtml = readability.content?.trim().orEmpty()
        val rText = readability.textContent?.trim().orEmpty()
        val rTitle = readability.title?.trim()?.takeIf { it.isNotBlank() } ?: title

        doc.select("script, style, nav, header, footer, aside, .ads, .advertisement, .comments, #comments").remove()
        var readerHtml = ""
        var readerText = ""
        for (selector in readerSelectors) {
            val el = doc.selectFirst(selector) ?: continue
            val text = el.text().trim()
            if (text.length > readerText.length) {
                readerText = text
                val inner = el.html()
                readerHtml = if (el.select("p").size >= 2) {
                    inner
                } else {
                    inner.split(Regex("(?i)<br\\s*/?>\\s*<br\\s*/?>|\\n\\s*\\n"))
                        .map { it.trim() }
                        .filter { it.isNotBlank() }
                        .joinToString("\n") { "<p>$it</p>" }
                }
            }
        }

        val cleanRText = if (rText.equals("image (text)", ignoreCase = true)) "" else rText
        return if (readerText.length > cleanRText.length + 80) {
            Triple(readerHtml, readerText, rTitle)
        } else if (cleanRText.isNotBlank()) {
            Triple(rHtml, cleanRText, rTitle)
        } else {
            Triple(readerHtml, readerText, rTitle)
        }
    }
    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun renderDomWithWebView(targetUrl: String): String? =
        withTimeoutOrNull(18_000L) {
            withContext(Dispatchers.Main) {
                suspendCancellableCoroutine { cont ->
                    val ctx = App.getApp() ?: run {
                        if (cont.isActive) cont.resume(null)
                        return@suspendCancellableCoroutine
                    }
                    val webView = WebView(ctx)
                    val handler = Handler(Looper.getMainLooper())
                    var finished = false
                    var polls = 0

                    fun complete(html: String?) {
                        if (finished) return
                        finished = true
                        try {
                            webView.stopLoading()
                            webView.destroy()
                        } catch (_: Throwable) {}
                        if (cont.isActive) cont.resume(html)
                    }

                    fun pollDom() {
                        if (finished) return
                        polls++
                        val js = "(function(){return JSON.stringify({len:(document.body&&document.body.innerText?document.body.innerText.trim().length:0),html:document.documentElement.outerHTML});})();"
                        webView.evaluateJavascript(js) { raw ->
                            if (finished) return@evaluateJavascript
                            try {
                                val unquoted = raw?.removeSurrounding("\"")
                                    ?.replace("\\\"", "\"")
                                    ?.replace("\\\\", "\\")
                                    .orEmpty()
                                val json = JSONObject(unquoted)
                                val len = json.optInt("len", 0)
                                val html = json.optString("html", "")
                                if (len >= 400 || polls >= 8) complete(html)
                                else handler.postDelayed({ pollDom() }, 900L)
                            } catch (_: Throwable) {
                                if (polls >= 8) complete(null)
                                else handler.postDelayed({ pollDom() }, 900L)
                            }
                        }
                    }

                    webView.settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        loadsImagesAutomatically = false
                        blockNetworkImage = true
                        userAgentString = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36"
                    }

                    webView.webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, url: String?) {
                            handler.postDelayed({ pollDom() }, 1_200L)
                        }
                    }

                    cont.invokeOnCancellation { handler.post { complete(null) } }
                    webView.loadUrl(targetUrl)
                }
            }
        }

    private fun cacheImagesInHtml(html: String, baseUrl: String): String {
        return try {
            val doc = Jsoup.parseBodyFragment(html, baseUrl)
            for (img in doc.select("img")) {
                val absSrc = img.absUrl("src")
                    .ifBlank { img.absUrl("data-src") }
                    .ifBlank { img.absUrl("data-lazy-src") }
                    .ifBlank { img.attr("src") }
                if (absSrc.startsWith("http://") || absSrc.startsWith("https://")) {
                    val inlineSrc = downloadImageToLocal(absSrc, baseUrl) ?: absSrc
                    img.attr("src", inlineSrc)
                    img.removeAttr("srcset")
                    img.removeAttr("data-src")
                    img.removeAttr("loading")
                }
            }
            doc.body().html()
        } catch (_: Throwable) {
            html
        }
    }

    private fun downloadImageToLocal(imageUrl: String, refererUrl: String = ""): String? {
        return try {
            val conn = (URL(imageUrl).openConnection() as java.net.HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 8_000
                readTimeout = 8_000
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36")
                setRequestProperty("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
                if (refererUrl.isNotBlank()) setRequestProperty("Referer", refererUrl)
            }
            val bytes = conn.inputStream.use { it.readBytes() }
            if (bytes.isEmpty() || bytes.size > 4_000_000) return null
            val mime = conn.contentType?.substringBefore(";")?.trim()?.takeIf { it.startsWith("image/") } ?: when {
                imageUrl.contains(".png", true) -> "image/png"
                imageUrl.contains(".webp", true) -> "image/webp"
                imageUrl.contains(".gif", true) -> "image/gif"
                else -> "image/jpeg"
            }
            val b64 = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
            "data:$mime;base64,$b64"
        } catch (_: Throwable) {
            null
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
