package com.keepsake.gallery.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.keepsake.gallery.ui.theme.KeepsakeThemeTokens
import com.keepsake.gallery.ui.theme.PlusJakartaSans
import kotlin.math.roundToInt
import kotlin.math.tanh
import kotlinx.coroutines.launch

/**
 * Provides tactile spring-damped top pull elasticity and the subtle "Pulling archive"
 * pill indicator for Gallery and Albums (never used on Settings).
 */
@Composable
fun ElasticPullArchiveContainer(
    topOffset: Dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val colors = KeepsakeThemeTokens.colors
    val scope = rememberCoroutineScope()
    val pullOffset = remember { Animatable(0f) }
    val rawPull = remember { mutableListOf(0f) }
    val maxPullPx = 140f

    val nestedScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && rawPull[0] > 0f && available.y < 0f) {
                    val nextRaw = (rawPull[0] + available.y).coerceAtLeast(0f)
                    val consumedY = nextRaw - rawPull[0]
                    rawPull[0] = nextRaw
                    val damped = tanh(nextRaw / 240f) * maxPullPx
                    scope.launch { pullOffset.snapTo(damped) }
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (source == NestedScrollSource.UserInput && available.y > 0f) {
                    rawPull[0] = (rawPull[0] + available.y * 0.65f).coerceAtMost(600f)
                    val damped = tanh(rawPull[0] / 240f) * maxPullPx
                    scope.launch { pullOffset.snapTo(damped) }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (rawPull[0] > 0f || pullOffset.value > 0f) {
                    rawPull[0] = 0f
                    pullOffset.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                    )
                }
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (rawPull[0] > 0f || pullOffset.value > 0f) {
                    rawPull[0] = 0f
                    pullOffset.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                    )
                }
                return Velocity.Zero
            }
        }
    }

    val progress = ((pullOffset.value - 18f) / 60f).coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(nestedScrollConnection),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = pullOffset.value
                },
        ) {
            content()
        }

        if (progress > 0.02f) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = topOffset + 10.dp)
                    .offset { IntOffset(0, (pullOffset.value * 0.25f).roundToInt()) }
                    .alpha(progress)
                    .clip(CircleShape)
                    .background(colors.surfaceLow.copy(alpha = 0.95f))
                    .border(1.dp, colors.hairline, CircleShape)
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .scale(0.85f + progress * 0.35f)
                        .clip(CircleShape)
                        .background(colors.goldAccent),
                )
                Text(
                    text = "PULLING ARCHIVE",
                    fontFamily = PlusJakartaSans,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 9.sp,
                    letterSpacing = 0.1.em,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
}
