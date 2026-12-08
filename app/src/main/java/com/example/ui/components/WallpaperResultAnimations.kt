package com.example.ui.components

import android.os.Build
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.ui.theme.HaiWallBlue
import com.example.ui.theme.HaiWallInk
import com.example.ui.theme.HaiWallPink
import com.example.ui.theme.HaiWallYellow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val CONFETTI_COUNT = 24

private enum class ConfettiShape { RECT, CIRCLE, DIAMOND }

private data class ConfettiParticle(
    val angleRad: Float,
    val distanceFactor: Float,
    val sizeDp: Float,
    val colorIndex: Int,
    val shape: ConfettiShape,
    val spinDegrees: Float,
    val gravityFactor: Float,
)

/**
 * Reads Android's system "Remove animations" accessibility preference
 * (Settings.Global.ANIMATOR_DURATION_SCALE == 0f).
 */
@Composable
fun rememberAnimationsDisabled(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        }.getOrDefault(false)
    }
}

fun performConfirmHaptic(view: View) {
    val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        HapticFeedbackConstants.CONFIRM
    } else {
        HapticFeedbackConstants.CONTEXT_CLICK
    }
    view.performHapticFeedback(constant)
}

fun performRejectHaptic(view: View) {
    val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        HapticFeedbackConstants.REJECT
    } else {
        HapticFeedbackConstants.LONG_PRESS
    }
    view.performHapticFeedback(constant)
}

/**
 * Neo-brutalist brand yellow circle (#FEF08A) with #121212 outline,
 * spring-bounce scale-in, self-drawing checkmark path trim, and a 24-particle
 * Canvas confetti burst in #FBCFE8, #FEF08A, and #BFDBFE fading out over ~1 s.
 */
@Composable
fun AnimatedSuccessBadge(
    reduceMotion: Boolean,
    iconContentDescription: String,
    modifier: Modifier = Modifier,
) {
    val circleScale = remember(reduceMotion) { Animatable(if (reduceMotion) 1f else 0f) }
    val checkProgress = remember(reduceMotion) { Animatable(if (reduceMotion) 1f else 0f) }
    val confettiProgress = remember(reduceMotion) { Animatable(if (reduceMotion) 1f else 0f) }

    val particles = remember {
        List(CONFETTI_COUNT) { index ->
            val baseAngle = (index.toFloat() / CONFETTI_COUNT) * (2f * PI.toFloat())
            val jitter = ((index * 37) % 13 - 6) * 0.025f
            ConfettiParticle(
                angleRad = baseAngle + jitter,
                distanceFactor = 0.62f + ((index * 19) % 10) * 0.038f,
                sizeDp = 6f + (index % 3) * 2.5f,
                colorIndex = index % 3,
                shape = ConfettiShape.entries[index % ConfettiShape.entries.size],
                spinDegrees = if (index % 2 == 0) 220f + (index % 5) * 40f else -(200f + (index % 4) * 45f),
                gravityFactor = 0.14f + (index % 4) * 0.05f,
            )
        }
    }

    val confettiColors = remember { listOf(HaiWallPink, HaiWallYellow, HaiWallBlue) }
    val outlineColor = MaterialTheme.colorScheme.outline

    LaunchedEffect(reduceMotion) {
        if (reduceMotion) {
            circleScale.snapTo(1f)
            checkProgress.snapTo(1f)
            confettiProgress.snapTo(1f)
            return@LaunchedEffect
        }
        launch {
            circleScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            )
        }
        launch {
            delay(130L)
            checkProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
            )
        }
        launch {
            delay(100L)
            confettiProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 1_000, easing = LinearOutSlowInEasing),
            )
        }
    }

    val fullCheckPath = remember { Path() }
    val trimmedCheckPath = remember { Path() }
    val pathMeasure = remember { PathMeasure() }

    Box(
        modifier = modifier
            .size(212.dp)
            .semantics {
                contentDescription = iconContentDescription
                role = Role.Image
            },
        contentAlignment = Alignment.Center,
    ) {
        // Confetti burst layer (hidden when reduceMotion is active)
        if (!reduceMotion) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val t = confettiProgress.value
                if (t <= 0f || t >= 1f) return@Canvas

                val center = Offset(size.width / 2f, size.height / 2f)
                val maxRadius = size.minDimension * 0.48f
                val alpha = when {
                    t < 0.12f -> t / 0.12f
                    t > 0.65f -> (1f - t) / 0.35f
                    else -> 1f
                }.coerceIn(0f, 1f)

                val easeOut = 1f - (1f - t) * (1f - t) * (1f - t)

                particles.forEach { particle ->
                    val dist = maxRadius * particle.distanceFactor * easeOut
                    val gravityOffset = size.height * particle.gravityFactor * t * t
                    val x = center.x + cos(particle.angleRad) * dist
                    val y = center.y + sin(particle.angleRad) * dist + gravityOffset
                    val particlePx = particle.sizeDp.dp.toPx()
                    val fillColor = confettiColors[particle.colorIndex].copy(alpha = alpha)
                    val strokeColor = HaiWallInk.copy(alpha = alpha * 0.9f)
                    val strokePx = 1.2.dp.toPx()

                    rotate(degrees = particle.spinDegrees * t, pivot = Offset(x, y)) {
                        when (particle.shape) {
                            ConfettiShape.RECT -> {
                                val topLeft = Offset(x - particlePx * 0.65f, y - particlePx * 0.4f)
                                val rectSize = Size(particlePx * 1.3f, particlePx * 0.8f)
                                val radius = CornerRadius(1.5.dp.toPx())
                                drawRoundRect(fillColor, topLeft, rectSize, radius)
                                drawRoundRect(strokeColor, topLeft, rectSize, radius, style = Stroke(strokePx))
                            }

                            ConfettiShape.CIRCLE -> {
                                val r = particlePx * 0.45f
                                drawCircle(fillColor, radius = r, center = Offset(x, y))
                                drawCircle(strokeColor, radius = r, center = Offset(x, y), style = Stroke(strokePx))
                            }

                            ConfettiShape.DIAMOND -> {
                                val half = particlePx * 0.55f
                                val diamond = Path().apply {
                                    moveTo(x, y - half)
                                    lineTo(x + half * 0.8f, y)
                                    lineTo(x, y + half)
                                    lineTo(x - half * 0.8f, y)
                                    close()
                                }
                                drawPath(diamond, fillColor)
                                drawPath(diamond, strokeColor, style = Stroke(strokePx))
                            }
                        }
                    }
                }
            }
        }

        // Yellow neo-brutalist badge + self-drawing checkmark
        Canvas(
            modifier = Modifier
                .size(104.dp)
                .graphicsLayer {
                    val s = circleScale.value
                    scaleX = s
                    scaleY = s
                },
        ) {
            val strokePx = 3.dp.toPx()
            val shadowOffset = 4.dp.toPx()
            val radius = (size.minDimension - strokePx * 2 - shadowOffset) / 2f
            val badgeCenter = Offset(size.width / 2f - shadowOffset * 0.35f, size.height / 2f - shadowOffset * 0.35f)

            // Hard offset shadow
            drawCircle(
                color = outlineColor,
                radius = radius,
                center = Offset(badgeCenter.x + shadowOffset, badgeCenter.y + shadowOffset),
            )
            // Brand yellow fill (#FEF08A)
            drawCircle(
                color = HaiWallYellow,
                radius = radius,
                center = badgeCenter,
            )
            // Crisp #121212 outline
            drawCircle(
                color = HaiWallInk,
                radius = radius,
                center = badgeCenter,
                style = Stroke(width = strokePx),
            )

            // Checkmark path trim
            val trim = checkProgress.value
            if (trim > 0f) {
                fullCheckPath.reset()
                fullCheckPath.moveTo(badgeCenter.x - radius * 0.38f, badgeCenter.y + radius * 0.03f)
                fullCheckPath.lineTo(badgeCenter.x - radius * 0.10f, badgeCenter.y + radius * 0.31f)
                fullCheckPath.lineTo(badgeCenter.x + radius * 0.40f, badgeCenter.y - radius * 0.25f)

                trimmedCheckPath.reset()
                pathMeasure.setPath(fullCheckPath, false)
                pathMeasure.getSegment(
                    startDistance = 0f,
                    stopDistance = pathMeasure.length * trim,
                    destination = trimmedCheckPath,
                    startWithMoveTo = true,
                )

                drawPath(
                    path = trimmedCheckPath,
                    color = HaiWallInk,
                    style = Stroke(
                        width = 6.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
                )
            }
        }
    }
}

/**
 * Neo-brutalist brand pink circle (#FBCFE8) with #121212 outline,
 * scale-in followed by a damped horizontal spring shake, and a
 * self-drawing X (path trim animation).
 */
@Composable
fun AnimatedFailureBadge(
    reduceMotion: Boolean,
    iconContentDescription: String,
    modifier: Modifier = Modifier,
) {
    val circleScale = remember(reduceMotion) { Animatable(if (reduceMotion) 1f else 0f) }
    val shakeOffsetDp = remember(reduceMotion) { Animatable(0f) }
    val stroke1Progress = remember(reduceMotion) { Animatable(if (reduceMotion) 1f else 0f) }
    val stroke2Progress = remember(reduceMotion) { Animatable(if (reduceMotion) 1f else 0f) }

    val outlineColor = MaterialTheme.colorScheme.outline

    LaunchedEffect(reduceMotion) {
        if (reduceMotion) {
            circleScale.snapTo(1f)
            shakeOffsetDp.snapTo(0f)
            stroke1Progress.snapTo(1f)
            stroke2Progress.snapTo(1f)
            return@LaunchedEffect
        }

        // Scale in first
        circleScale.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioLowBouncy,
                stiffness = Spring.StiffnessMedium,
            ),
        )

        // Draw X strokes & perform horizontal damped spring shake
        launch {
            stroke1Progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 170, easing = FastOutSlowInEasing),
            )
            stroke2Progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 170, easing = FastOutSlowInEasing),
            )
        }
        launch {
            shakeOffsetDp.snapTo(16f)
            shakeOffsetDp.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = 0.24f,
                    stiffness = Spring.StiffnessHigh,
                ),
            )
        }
    }

    val linePath = remember { Path() }
    val trimmedPath = remember { Path() }
    val pathMeasure = remember { PathMeasure() }

    Box(
        modifier = modifier
            .size(212.dp)
            .semantics {
                contentDescription = iconContentDescription
                role = Role.Image
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .size(104.dp)
                .graphicsLayer {
                    val s = circleScale.value
                    scaleX = s
                    scaleY = s
                    translationX = shakeOffsetDp.value.dp.toPx()
                },
        ) {
            val strokePx = 3.dp.toPx()
            val shadowOffset = 4.dp.toPx()
            val radius = (size.minDimension - strokePx * 2 - shadowOffset) / 2f
            val badgeCenter = Offset(size.width / 2f - shadowOffset * 0.35f, size.height / 2f - shadowOffset * 0.35f)
            val crossHalf = radius * 0.31f
            val crossStroke = Stroke(
                width = 6.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            )

            // Hard offset shadow
            drawCircle(
                color = outlineColor,
                radius = radius,
                center = Offset(badgeCenter.x + shadowOffset, badgeCenter.y + shadowOffset),
            )
            // Brand pink fill (#FBCFE8)
            drawCircle(
                color = HaiWallPink,
                radius = radius,
                center = badgeCenter,
            )
            // Crisp #121212 outline
            drawCircle(
                color = HaiWallInk,
                radius = radius,
                center = badgeCenter,
                style = Stroke(width = strokePx),
            )

            // First diagonal of X (top-left -> bottom-right)
            val p1 = stroke1Progress.value
            if (p1 > 0f) {
                linePath.reset()
                linePath.moveTo(badgeCenter.x - crossHalf, badgeCenter.y - crossHalf)
                linePath.lineTo(badgeCenter.x + crossHalf, badgeCenter.y + crossHalf)

                trimmedPath.reset()
                pathMeasure.setPath(linePath, false)
                pathMeasure.getSegment(0f, pathMeasure.length * p1, trimmedPath, true)
                drawPath(trimmedPath, color = HaiWallInk, style = crossStroke)
            }

            // Second diagonal of X (top-right -> bottom-left)
            val p2 = stroke2Progress.value
            if (p2 > 0f) {
                linePath.reset()
                linePath.moveTo(badgeCenter.x + crossHalf, badgeCenter.y - crossHalf)
                linePath.lineTo(badgeCenter.x - crossHalf, badgeCenter.y + crossHalf)

                trimmedPath.reset()
                pathMeasure.setPath(linePath, false)
                pathMeasure.getSegment(0f, pathMeasure.length * p2, trimmedPath, true)
                drawPath(trimmedPath, color = HaiWallInk, style = crossStroke)
            }
        }
    }
}
