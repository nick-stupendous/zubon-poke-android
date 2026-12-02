package com.pocket.sdk.dev

import com.pocket.app.AppMode
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ErrorHandler @Inject constructor(
    private val mode: AppMode,
) {
    fun reportError(throwable: Throwable) {
        throwable.printStackTrace()
    }

    fun reportOnProductionOrThrow(throwable: Throwable) {
        if (mode.isForInternalCompanyOnly) {
            throw throwable
        } else {
            reportError(throwable)
        }
    }
}
