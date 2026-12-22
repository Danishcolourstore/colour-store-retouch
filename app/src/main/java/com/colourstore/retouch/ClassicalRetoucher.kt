package com.colourstore.retouch

import android.content.Context
import android.graphics.Bitmap

/**
 * Temporary no-op stub.
 * MediaPipe has been removed so the app can launch and import images reliably.
 * Retouching will be re-added only after launch is confirmed stable.
 */
class ClassicalRetoucher(private val context: Context) {

    fun process(src: Bitmap, intensity: Float): Bitmap {
        // Return a copy of the original — no processing yet
        return src.copy(src.config ?: Bitmap.Config.ARGB_8888, true)
    }
}
