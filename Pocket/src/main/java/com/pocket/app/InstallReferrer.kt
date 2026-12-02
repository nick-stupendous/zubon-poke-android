package com.pocket.app

import android.content.Context
import com.pocket.sdk.Pocket
import com.pocket.sdk.dev.ErrorHandler
import com.pocket.util.prefs.Preferences
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class InstallReferrer @Inject constructor(
    @ApplicationContext context: Context,
    pocket: Pocket,
    errorHandler: ErrorHandler,
    prefs: Preferences
) {
    fun getGooglePlayReferrer(): String? = null
}
