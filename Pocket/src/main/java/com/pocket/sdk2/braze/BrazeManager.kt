package com.pocket.sdk2.braze

import android.content.Context
import com.pocket.app.AppLifecycle
import com.pocket.app.AppLifecycleEventDispatcher
import com.pocket.app.settings.Theme
import com.pocket.sdk2.api.legacy.PocketCache
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BrazeManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val appLifecycleEventDispatcher: AppLifecycleEventDispatcher,
    private val pocketCache: PocketCache,
    private val theme: Theme,
) : AppLifecycle {
    fun setup() {}
}
