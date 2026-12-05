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
                val cleanUrl = url.trim().substringBefore("#")
                val uri = URI(cleanUrl)
                val host = uri.host?.lowercase() ?: return@withContext Result.failure(IllegalArgumentException("Invalid URL"))
                val pathLower = uri.path?.lowercase() ?: ""

                if (directMediaExtensions.any { pathLower.endsWith(it) } && !pathLower.contains("/wiki/file:") && !pathLower.contains("/file:")) {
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
                            .userAgent("ZubonPoke/1.0 (https://github.com) Mozilla/5.0")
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
                        .userAgent("ZubonPoke/1.0 (https://github.com) Mozilla/5.0")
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
                        val js = """
                            (function(){
                                window.scrollBy(0, 1400); var lazy = document.querySelectorAll("div[data-page] img"); for (var k = 0; k < lazy.length; k++) { lazy[k].scrollIntoView(); } var imgs = Array.from(document.querySelectorAll("img")).map(function(i){ return i.currentSrc || i.src || i.getAttribute("data-src") || ""; }).filter(function(s){ return s.indexOf("http") === 0; });
                                var canvases = Array.from(document.querySelectorAll("canvas")).map(function(c){ try { return c.width > 200 ? c.toDataURL("image/jpeg", 0.9) : null; } catch(e) { return null; } }).filter(Boolean);
                                var all = Array.from(new Set(imgs.concat(canvases)));
                                var inject = all.map(function(u){ return "<img src=\"" + u + "\" width=\"800\" height=\"1200\"/>"; }).join("");
                                var len = (document.body && document.body.innerText ? document.body.innerText.trim().length : 0) + (all.length * 500);
                                return JSON.stringify({ len: len, html: document.documentElement.outerHTML + "<div id=\"zubon-extracted-pages\">" + inject + "</div>" });
                            })();
                        """.trimIndent()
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
                                if (len >= 400 || polls >= 14) complete(html)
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
                        userAgentString = "ZubonPoke/1.0 (https://github.com) Mozilla/5.0"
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
                var absSrc = img.absUrl("src")
                    .ifBlank { img.absUrl("data-src") }
                    .ifBlank { img.absUrl("data-lazy-src") }
                    .ifBlank { img.attr("src").trim() }
                if (absSrc.startsWith("//")) absSrc = "https:$absSrc"
                if (absSrc.startsWith("http://") || absSrc.startsWith("https://") || absSrc.startsWith("data:image/")) {
                    img.attr("src", absSrc)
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
            val ctx = App.getApp() ?: return null
            val dir = File(ctx.filesDir, "offline_images").apply { mkdirs() }
            val hash = MessageDigest.getInstance("SHA-256")
                .digest(imageUrl.toByteArray())
                .joinToString("") { "%02x".format(it) }
                .take(24)
            val ext = imageUrl.substringBefore("?").substringAfterLast(".", "jpg")
                .lowercase().filter { it.isLetterOrDigit() }.ifBlank { "jpg" }.take(5)
            val outFile = File(dir, "$hash.$ext")
            if (!outFile.exists() || outFile.length() == 0L) {
                val conn = (URL(imageUrl).openConnection() as java.net.HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    connectTimeout = 8_000
                    readTimeout = 8_000
                    setRequestProperty("User-Agent", "ZubonPoke/1.0 (https://github.com) Mozilla/5.0")
                    setRequestProperty("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
                    if (refererUrl.isNotBlank()) setRequestProperty("Referer", refererUrl)
                    val cookie = try { android.webkit.CookieManager.getInstance().getCookie(imageUrl) ?: android.webkit.CookieManager.getInstance().getCookie(refererUrl) } catch (_: Throwable) { null }
                    if (!cookie.isNullOrBlank()) setRequestProperty("Cookie", cookie)
                }
                conn.inputStream.use { input ->
                    outFile.outputStream().use { output -> input.copyTo(output) }
                }
            }
            if (outFile.exists() && outFile.length() > 0L) "https://zubon.local{outFile.name}" else null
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
