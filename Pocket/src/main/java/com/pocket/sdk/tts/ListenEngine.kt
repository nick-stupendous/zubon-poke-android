package com.pocket.sdk.tts

import android.content.Context
import com.pocket.app.AppThreads
import com.pocket.sdk.Pocket
import com.pocket.util.prefs.FloatPreference

internal interface ListenEngine {
    fun isValid(player: ListenPlayer?): Boolean

    fun createPlayer(
        context: Context,
        pocket: Pocket,
        threads: AppThreads,
        android: ListenMediaSession,
        initialSpeed: Float,
        lowestReportedFailingSpeed: FloatPreference
    ): ListenPlayer

    fun supportedFeatures(): Array<ListenState.Feature>

    object Streaming : ListenEngine {
        private val features = ListenState.Feature.values()

        override fun isValid(player: ListenPlayer?) = player is TTSPlayer

        override fun createPlayer(
            context: Context,
            pocket: Pocket,
            threads: AppThreads,
            android: ListenMediaSession,
            initialSpeed: Float,
            lowestReportedFailingSpeed: FloatPreference
        ): ListenPlayer {
            return TTSPlayer(context)
        }

        override fun supportedFeatures() = features
    }

    object Tts : ListenEngine {
        private val features = ListenState.Feature.values()

        override fun isValid(player: ListenPlayer?) = player is TTSPlayer

        override fun createPlayer(
            context: Context,
            pocket: Pocket,
            threads: AppThreads,
            android: ListenMediaSession,
            initialSpeed: Float,
            lowestReportedFailingSpeed: FloatPreference
        ): ListenPlayer {
            return TTSPlayer(context)
        }

        override fun supportedFeatures() = features
    }
}
