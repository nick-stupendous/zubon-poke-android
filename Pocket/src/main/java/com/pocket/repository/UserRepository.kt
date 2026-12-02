package com.pocket.repository

import com.pocket.sdk.Pocket
import com.pocket.sdk.api.generated.thing.Account
import com.pocket.sdk.api.generated.thing.LoginInfo
import com.pocket.sdk.api.value.AccessToken
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import javax.inject.Inject
import javax.inject.Singleton

interface UserRepository {
    fun isLoggedIn(): Flow<Boolean>
    fun isPremiumUpgradeAvailable(): Flow<Boolean>
    fun hasPremiumDisplaySettings(): Flow<Boolean>
    fun getLoginInfoAsFlow(): Flow<LoginInfo>
}

@Singleton
class LocalUserRepository @Inject constructor(
    private val pocket: Pocket
) : UserRepository {
    override fun isLoggedIn(): Flow<Boolean> = flowOf(true)
    override fun isPremiumUpgradeAvailable(): Flow<Boolean> = flowOf(false)
    override fun hasPremiumDisplaySettings(): Flow<Boolean> = flowOf(true)

    override fun getLoginInfoAsFlow(): Flow<LoginInfo> = flowOf(
        pocket.spec().things().loginInfo()
            .access_token(AccessToken("zubonpoke-local-token"))
            .account(
                Account.Builder()
                    .username("Zubon-Poke")
                    .premium_status(true)
                    .build()
            )
            .build()
    )
}

fun LoginInfo.isLoggedIn() = access_token != null
fun LoginInfo.hasPremium() = account?.premium_status ?: false
fun LoginInfo.hasPremiumDisplaySettings(): Boolean = hasPremium()
fun LoginInfo.isFree() = !hasPremium()
fun LoginInfo.isPremiumUpgradeAvailable() = isLoggedIn() && isFree()
