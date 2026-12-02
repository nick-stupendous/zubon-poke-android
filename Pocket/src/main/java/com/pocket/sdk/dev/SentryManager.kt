package com.pocket.sdk.dev

import android.content.Context
import com.pocket.app.AppScope
import com.pocket.repository.UserRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SentryManager @Inject constructor(
    @ApplicationContext context: Context,
    private val userRepository: UserRepository,
    appScope: AppScope,
)
