package com.proscreenrecorder.ui

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.Window
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.hypot
import kotlin.math.max
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * The new colours spread in a circle from the toggle: a picture of the old screen is laid on top
 * and a growing hole is cut in it.
 */
class Reveal {
    private var old by mutableStateOf<ImageBitmap?>(null)
    private var from = Offset.Zero
    private var share by mutableFloatStateOf(0f)
    private var busy = false

    fun run(window: Window, scope: CoroutineScope, at: Offset, animated: Boolean, change: () -> Unit) {
        if (busy) return
        val view = window.decorView
        if (!animated || view.width == 0) {
            change()
            return
        }
        busy = true
        val picture = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        PixelCopy.request(window, picture, { result ->
            if (result != PixelCopy.SUCCESS) {
                busy = false
                change()
                return@request
            }
            from = at
            share = 0f
            old = picture.asImageBitmap()
            change()
            scope.launch {
                try {
                    // Drawing every card in the new colours takes a moment; start the circle after it,
                    // or a slow phone skips most of the animation.
                    withFrameNanos { }
                    withFrameNanos { }
                    animate(0f, 1f, animationSpec = tween(650, easing = FastOutSlowInEasing)) { v, _ -> share = v }
                } finally {
                    old = null
                    busy = false
                }
            }
        }, Handler(Looper.getMainLooper()))
    }

    @androidx.compose.runtime.Composable
    fun Overlay() {
        val picture = old ?: return
        Canvas(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } }) {
            val far = hypot(max(from.x, size.width - from.x), max(from.y, size.height - from.y))
            val hole = Path().apply { addOval(Rect(from, far * share)) }
            clipPath(hole, ClipOp.Difference) { drawImage(picture) }
        }
    }
}
