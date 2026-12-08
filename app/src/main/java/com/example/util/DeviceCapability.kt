package com.example.util

import android.app.ActivityManager
import android.content.Context

object DeviceCapability {
    private const val LOW_MEMORY_CLASS_MB = 128

    /**
     * Identifies low-end / memory-constrained devices via [ActivityManager.isLowRamDevice]
     * or a standard heap memory class below 128 MB.
     */
    fun isLowEndDevice(context: Context): Boolean {
        val activityManager =
            context.applicationContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                ?: return false
        return activityManager.isLowRamDevice || activityManager.memoryClass < LOW_MEMORY_CLASS_MB
    }
}
