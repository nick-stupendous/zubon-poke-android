package com.pocket.sdk.notification.push.firebase

import android.app.Service
import android.content.Intent
import android.os.IBinder

class FcmMessageService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null
}
