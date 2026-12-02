package com.pocket.sdk.http

import com.pocket.app.AppLifecycle
import com.pocket.app.AppLifecycle.LogoutPolicy
import com.pocket.app.AppLifecycleEventDispatcher
import com.pocket.app.AppMode
import com.pocket.sdk.api.PocketServer
import com.pocket.sdk.network.eclectic.EclecticHttp
import com.pocket.sdk.network.toEclecticOkHttpClient
import com.pocket.util.prefs.Preferences
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class HttpClientDelegate @Inject constructor(
    private val mode: AppMode,
    private val server: PocketServer,
    private val status: NetworkStatus,
    prefs: Preferences,
    dispatcher: AppLifecycleEventDispatcher,
) : AppLifecycle {
    private var client: EclecticHttp? = null

    init {
        dispatcher.registerAppLifecycleObserver(this)
    }

    fun getClient(): EclecticHttp? {
        if (client == null) {
            client = OkHttpClient.Builder()
                .connectTimeout(5, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .build()
                .toEclecticOkHttpClient()
        }
        return client
    }

    fun getLoggingLevel(): EclecticHttp.Logging = EclecticHttp.Logging.NONE
    fun setLoggingLevel(value: EclecticHttp.Logging) {}
    fun status(): NetworkStatus = status

    override fun onLogoutStarted(): LogoutPolicy = object : LogoutPolicy {
        override fun stopModifyingUserData() {
            try { client?.release() } catch (_: Throwable) {}
        }
        override fun deleteUserData() {}
        override fun restart() { client = null }
        override fun onLoggedOut() {}
    }
}
