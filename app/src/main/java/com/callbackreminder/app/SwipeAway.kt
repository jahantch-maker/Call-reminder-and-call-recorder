package com.callbackreminder.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

/**
 * 11 Dec (PHONE11) A bottom bar (Saved, Undo) the finger can swipe away left or right: it follows the finger, fades,
 * and past a third of its width slides off and [onGone] runs; a short drag springs back.
 */
fun Modifier.swipeAway(onGone: () -> Unit): Modifier = composed {
    val x = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val gone = rememberUpdatedState(onGone)
    pointerInput(Unit) {
        val w = size.width.toFloat().coerceAtLeast(1f)
        detectHorizontalDragGestures(
            onDragEnd = {
                scope.launch {
                    if (abs(x.value) > w / 3) {
                        x.animateTo(sign(x.value) * w, tween(160))
                        gone.value()
                    } else x.animateTo(0f, tween(180))
                }
            },
            onDragCancel = { scope.launch { x.animateTo(0f, tween(180)) } },
        ) { change, dx ->
            change.consume()
            scope.launch { x.snapTo(x.value + dx) }
        }
    }.graphicsLayer {
        translationX = x.value
        alpha = 1f - (abs(x.value) / size.width.coerceAtLeast(1f)).coerceIn(0f, 1f) * 0.8f
    }
}

/** The app's Undo bar host: the same bar as before, now swipeable. Swiped away = no Undo, the change goes ahead. */
@Composable
fun SwipeSnackbarHost(state: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(state, modifier) { data -> Snackbar(data, modifier = Modifier.swipeAway { data.dismiss() }) }
}
