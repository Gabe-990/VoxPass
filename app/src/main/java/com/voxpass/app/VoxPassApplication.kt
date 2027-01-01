package com.voxpass.app

import android.app.Application
import com.voxpass.app.service.ServiceNotificationHelper
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class VoxPassApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        ServiceNotificationHelper.ensureChannel(this)
    }
}
