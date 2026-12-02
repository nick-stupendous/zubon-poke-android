package com.pocket.sdk.tts

import android.content.Context
import com.pocket.local.db.AppDatabase
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.roundToLong

object ArticleDurationEstimator {
    private val cacheSeconds = ConcurrentHashMap<String, Long>()
    private val ioExecutor = Executors.newSingleThreadExecutor()

    fun estimateSecondsFromText(rawText: String, speed: Float = 1.0f): Long {
        val cleaned = rawText
            .replace(Regex("<[^>]*>"), " ")
            .replace(Regex("\\[[0-9a-zA-Z]+]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (cleaned.isEmpty()) return 0L

        val words = cleaned.split(' ').filter { it.isNotEmpty() }
        val wordCount = words.size
        if (wordCount == 0) return 0L

        val avgWordLen = words.sumOf { it.length }.toDouble() / wordCount
        val symDensity = words.count { w -> w.any { it.isDigit() || it in "=+-*/^%<>" } }.toDouble() / wordCount

        // Calibrated to Google TTS default speaking rate (~180 WPM on clean prose)
        var effectiveWpm = 180.0
        if (avgWordLen > 5.2) {
            effectiveWpm -= (avgWordLen - 5.2) * 10.0
        }
        effectiveWpm -= symDensity * 25.0

        val clampedWpm = effectiveWpm.coerceIn(135.0, 200.0)
        val spd = if (speed > 0f) speed.toDouble() else 1.0
        return max(5L, ((wordCount * 60.0) / (clampedWpm * spd)).roundToLong())
    }

    @JvmStatic
    fun putKnownDuration(key: String, seconds: Long) {
        if (key.isNotBlank() && seconds > 0L) {
            cacheSeconds[key] = seconds
        }
    }

    @JvmStatic
    fun getKnownDuration(url: String?, title: String?, speed: Float): Long {
        val spd = if (speed > 0f) speed else 1f
        val base = (url?.let { cacheSeconds[it] } ?: title?.let { cacheSeconds[it] }) ?: 0L
        return if (base > 0L) max(5L, (base / spd).roundToLong()) else 0L
    }

    @JvmStatic
    fun getCachedOrComputeAsync(context: Context, url: String?, title: String?, speed: Float): Long {
        val key = (url?.takeIf { it.isNotBlank() } ?: title?.takeIf { it.isNotBlank() }) ?: return 0L
        val cachedBase = cacheSeconds[key]
        if (cachedBase != null && cachedBase > 0L) {
            val spd = if (speed > 0f) speed else 1f
            return max(5L, (cachedBase / spd).roundToLong())
        }

        val appCtx = context.applicationContext
        ioExecutor.execute {
            try {
                val all = AppDatabase.getInstance(appCtx).articleDao().getAllSync()
                for (ent in all) {
                    val text = if (ent.plainText.isNotBlank()) ent.plainText else ent.cleanHtml
                    val secs = estimateSecondsFromText(text, 1.0f)
                    if (secs > 0L) {
                        cacheSeconds[ent.url] = secs
                        if (ent.displayTitle.isNotBlank()) {
                            cacheSeconds[ent.displayTitle] = secs
                        }
                    }
                }
            } catch (_: Throwable) {
            }
        }
        return 0L
    }
}
