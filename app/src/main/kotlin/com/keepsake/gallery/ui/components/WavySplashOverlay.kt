package com.keepsake.gallery.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.keepsake.gallery.ui.theme.KeepsakeThemeTokens
import com.keepsake.gallery.ui.theme.PlusJakartaSans
import kotlin.math.PI
import kotlin.math.sin

/**
 * Minimalist opening overlay featuring a slow, gentle sine-wave ripple on the "keepsake" text logo.
 */
@Composable
fun WavySplashOverlay(
    visible: Boolean,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        exit = fadeOut(animationSpec = tween(durationMillis = 380)),
        modifier = modifier.fillMaxSize(),
    ) {
        val colors = KeepsakeThemeTokens.colors
        val density = LocalDensity.current
        val waveAmplitudePx = with(density) { 6.dp.toPx() }
        val transition = rememberInfiniteTransition(label = "keepsake_logo_wave")
        val phase by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2400, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "wave_phase",
        )

        val letters = "keepsake"

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.surface),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(0.5.dp),
            ) {
                letters.forEachIndexed { index, ch ->
                    val offsetAngle = phase - index * 0.55f
                    val wave = sin(offsetAngle)
                    Text(
                        text = ch.toString(),
                        fontFamily = PlusJakartaSans,
                        fontWeight = FontWeight.Medium,
                        fontSize = 38.sp,
                        letterSpacing = (-0.02).em,
                        color = colors.onSurface,
                        modifier = Modifier.graphicsLayer {
                            translationY = -wave * waveAmplitudePx
                            alpha = 0.82f + ((wave + 1f) * 0.09f)
                        },
                    )
                }
            }
        }
    }
}
