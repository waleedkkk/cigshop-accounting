package com.cigshop.accounting.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput

/**
 * Applies a staggered fade+slide animation to a list item.
 * @param index The item's position in the list (used for stagger delay)
 */
@Composable
fun Modifier.animateListItem(index: Int): Modifier {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }

    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(
            durationMillis = 350,
            delayMillis = index.coerceAtMost(8) * 60,
            easing = FastOutSlowInEasing
        ),
        label = "alpha"
    )
    val translationY by animateFloatAsState(
        targetValue = if (visible) 0f else 40f,
        animationSpec = tween(
            durationMillis = 350,
            delayMillis = index.coerceAtMost(8) * 60,
            easing = FastOutSlowInEasing
        ),
        label = "translationY"
    )

    return this.graphicsLayer {
        this.alpha = alpha
        this.translationY = translationY
    }
}

/**
 * Applies a scale-down press effect to a composable.
 */
@Composable
fun Modifier.pressEffect(): Modifier {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "scale"
    )
    return this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .pointerInput(Unit) {
            detectTapGestures(
                onPress = {
                    pressed = true
                    tryAwaitRelease()
                    pressed = false
                }
            )
        }
}


