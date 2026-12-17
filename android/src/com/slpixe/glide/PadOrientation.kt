package com.slpixe.glide

import android.content.pm.ActivityInfo.*

internal object PadOrientation {
    const val KEY = "padRotation"
    const val SYSTEM = -1

    fun request(degrees: Int): Int = when (degrees) {
        0 -> SCREEN_ORIENTATION_PORTRAIT
        90 -> SCREEN_ORIENTATION_LANDSCAPE
        180 -> SCREEN_ORIENTATION_REVERSE_PORTRAIT
        270 -> SCREEN_ORIENTATION_REVERSE_LANDSCAPE
        else -> SCREEN_ORIENTATION_UNSPECIFIED
    }
}
