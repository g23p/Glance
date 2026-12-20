package com.weibotest.app.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/**
 * Feather-soft Edge-to-Edge status bar gradient fade reading [alphaProvider] inside
 * graphicsLayer so scrolling never triggers parent recompositions.
 */
@Composable
fun StatusBarGradientFade(
    modifier: Modifier = Modifier,
    alphaProvider: () -> Float = { 1f },
) {
    val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val surface = MaterialTheme.colorScheme.surface

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(statusBarHeight + 14.dp)
            .graphicsLayer {
                alpha = alphaProvider().coerceIn(0f, 1f)
            }
            .background(
                brush = Brush.verticalGradient(
                    0.0f to surface.copy(alpha = 0.88f),
                    0.48f to surface.copy(alpha = 0.62f),
                    0.78f to surface.copy(alpha = 0.26f),
                    1.0f to Color.Transparent,
                ),
            ),
    )
}
