package com.pocket.sdk.build

import android.app.Application
import com.pocket.app.AppMode
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AlphaBuild @Inject constructor(
    private val app: Application,
    private val appMode: AppMode,
) : Nightly {
    fun setup() {}
}

interface Nightly
