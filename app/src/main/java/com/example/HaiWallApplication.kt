package com.example

import android.app.Application

/**
 * Custom Application class with an intentionally empty [onCreate]
 * to keep cold startup latency minimal across low-end devices.
 * Heavy objects (OkHttp, Coil ImageLoader) are initialized lazily on demand.
 */
class HaiWallApplication : Application() {
    override fun onCreate() {
        super.onCreate()
    }
}
