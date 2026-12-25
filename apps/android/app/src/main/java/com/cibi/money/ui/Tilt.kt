package com.cibi.money.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.launch

private const val MAX_TILT = 7f

/**
 * A card of [cardShape] that leans toward the finger and catches the light there, then settles flat
 * when let go. It only watches the touch, so scrolling and buttons on the card work as before.
 */
@Composable
fun Modifier.tilt(cardShape: Shape): Modifier {
    val scope = rememberCoroutineScope()
    // Where the finger is, from -1 to 1 on each axis, and how strongly the card reacts.
    val lean = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val held = remember { Animatable(0f) }
    return this
        .pointerInput(Unit) {
            fun follow(at: Offset) {
                val x = (at.x / size.width * 2 - 1).coerceIn(-1f, 1f)
                val y = (at.y / size.height * 2 - 1).coerceIn(-1f, 1f)
                scope.launch { lean.animateTo(Offset(x, y), spring(0.8f, 500f)) }
            }
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                scope.launch { held.animateTo(1f, spring(1f, 500f)) }
                follow(down.position)
                try {
                    do {
                        val event = awaitPointerEvent()
                        event.changes.firstOrNull { it.id == down.id }?.let { follow(it.position) }
                    } while (event.changes.any { it.pressed })
                } finally {
                    scope.launch { held.animateTo(0f, spring(0.55f, 180f)) }
                }
            }
        }.graphicsLayer {
            rotationY = lean.value.x * MAX_TILT * held.value
            rotationX = -lean.value.y * MAX_TILT * held.value
            cameraDistance = 14f * density
            scaleX = 1f - 0.015f * held.value
            scaleY = scaleX
            shape = cardShape
            clip = true
        }.drawWithContent {
            drawContent()
            val light = held.value.coerceIn(0f, 1f)
            if (light > 0f) {
                val at = Offset((lean.value.x + 1) / 2 * size.width, (lean.value.y + 1) / 2 * size.height)
                val colors = listOf(Color.White.copy(alpha = 0.22f * light), Color.Transparent)
                drawRect(Brush.radialGradient(colors, center = at, radius = size.maxDimension * 0.6f))
            }
        }
}
