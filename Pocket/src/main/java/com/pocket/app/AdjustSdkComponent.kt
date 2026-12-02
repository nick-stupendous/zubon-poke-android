package com.pocket.app

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AdjustSdkComponent @Inject constructor(
    private val mode: AppMode,
    @ApplicationContext context: Context,
) {
    fun trackSignUp() {}
    fun getAdId(): String? = null
}
