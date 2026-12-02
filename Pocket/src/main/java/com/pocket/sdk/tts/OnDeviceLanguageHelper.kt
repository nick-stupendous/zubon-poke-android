package com.pocket.sdk.tts

import android.content.Context
import android.os.Build
import android.view.textclassifier.TextClassificationManager
import android.view.textclassifier.TextLanguage
import android.view.translation.TranslationCapability
import android.view.translation.TranslationContext
import android.view.translation.TranslationManager
import android.view.translation.TranslationRequest
import android.view.translation.TranslationRequestValue
import android.view.translation.TranslationSpec
import android.icu.util.ULocale
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

object OnDeviceLanguageHelper {

    /**
     * Detects the dominant BCP-47 language tag (e.g., "es", "fr", "de", "en") completely on-device
     * using Android's system TextClassifier (API 29+).
     */
    fun detectLanguage(context: Context, sampleText: String): Locale? {
        val snippet = sampleText.trim().take(600)
        if (snippet.length < 20) return null
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val tcm = context.getSystemService(TextClassificationManager::class.java)
                val request = TextLanguage.Request.Builder(snippet).build()
                val result = tcm?.textClassifier?.detectLanguage(request)
                if (result != null && result.localeHypothesisCount > 0) {
                    val topLocale = result.getLocale(0)
                    val confidence = result.getConfidenceScore(topLocale)
                    if (confidence >= 0.55f) {
                        return topLocale.toLocale()
                    }
                }
            }
            null
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Checks if Android's system on-device TranslationManager (API 31+, using downloaded system
     * language packs—not cloud Google Translate) can translate from [sourceLang] to [targetLang].
     */
    fun canTranslateOnDevice(context: Context, sourceLang: String, targetLang: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
        if (sourceLang.equals(targetLang, ignoreCase = true)) return false
        return try {
            val tm = context.getSystemService(TranslationManager::class.java) ?: return false
            val caps = tm.getOnDeviceTranslationCapabilities(
                TranslationSpec.DATA_FORMAT_TEXT,
                TranslationSpec.DATA_FORMAT_TEXT
            )
            caps.any { cap ->
                cap.sourceSpec.locale.language.equals(sourceLang, ignoreCase = true) &&
                    cap.targetSpec.locale.language.equals(targetLang, ignoreCase = true) &&
                    cap.state == 1
            }
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * Translates [text] on-device using Android's downloaded system language pack (API 31+).
     * Returns original [text] if the system language pack is not installed.
     */
    fun translateOnDeviceSync(context: Context, text: String, sourceLang: String, targetLang: String): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return text
        if (text.isBlank() || sourceLang.equals(targetLang, ignoreCase = true)) return text
        return try {
            val tm = context.getSystemService(TranslationManager::class.java) ?: return text
            val srcSpec = TranslationSpec(ULocale.forLanguageTag(sourceLang), TranslationSpec.DATA_FORMAT_TEXT)
            val dstSpec = TranslationSpec(ULocale.forLanguageTag(targetLang), TranslationSpec.DATA_FORMAT_TEXT)
            val txContext = TranslationContext.Builder(srcSpec, dstSpec).build()

            val latch = CountDownLatch(1)
            var translator: android.view.translation.Translator? = null
            tm.createOnDeviceTranslator(txContext, { it.run() }) {
                translator = it
                latch.countDown()
            }
            latch.await(2, TimeUnit.SECONDS)
            val activeTranslator = translator ?: return text

            val req = TranslationRequest.Builder()
                .setTranslationRequestValues(listOf(TranslationRequestValue.forText(text)))
                .build()
            val respLatch = CountDownLatch(1)
            var translated = text
            activeTranslator.translate(req, null, { it.run() }) { response ->
                val out = response.translationResponseValues.get(0)?.text?.toString()
                if (!out.isNullOrBlank()) {
                    translated = out
                }
                respLatch.countDown()
            }
            respLatch.await(3, TimeUnit.SECONDS)
            activeTranslator.destroy()
            translated
        } catch (_: Throwable) {
            text
        }
    }
}
