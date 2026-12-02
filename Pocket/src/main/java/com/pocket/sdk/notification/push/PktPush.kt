package com.pocket.sdk.notification.push

import android.content.Context
import com.pocket.app.AppMode
import com.pocket.app.AppThreads
import com.pocket.sdk.Pocket
import com.pocket.sdk.api.AppSync
import com.pocket.sdk.api.generated.enums.CxtUi
import com.pocket.sdk2.api.legacy.PocketCache
import com.pocket.util.prefs.Preferences

class PktPush(
    private val context: Context,
    private val pocket: Pocket,
    appSync: AppSync,
    private val appThreads: AppThreads,
    private val pktCache: PocketCache,
    prefs: Preferences,
    private val mode: AppMode
) : Push {
    override fun getToken(): String? = null
    override fun isAvailable(): Boolean = false
    override fun register(cxt_ui: CxtUi?, registrationListener: Push.RegistrationListener?) {
        registrationListener?.onResult(false, null)
    }
    override fun deregister(cxt_ui: CxtUi) {}
    override fun invalidate() {}
}
