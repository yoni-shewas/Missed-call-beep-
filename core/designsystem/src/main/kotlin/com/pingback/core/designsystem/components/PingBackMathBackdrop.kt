package com.pingback.core.designsystem.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.pingback.core.designsystem.theme.PingBackTheme
import com.pingback.core.model.BackgroundPatternStyle
import com.pingback.core.model.PatternIntensity
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

@Immutable
data class PingBackBackdropConfig(
    val style: BackgroundPatternStyle = BackgroundPatternStyle.HARMONIC,
    val intensity: PatternIntensity = PatternIntensity.BALANCED,
)

val LocalPingBackBackdrop = staticCompositionLocalOf { PingBackBackdropConfig() }

enum class PingBackBackdropVariant {
    HERO,
    CATALOG,
    TIMELINE,
    ORBIT,
    WAVE,
    SUBTLE,
}

private const val PHI = 1.618033988749895
private const val GOLDEN_ANGLE = PI * (3.0 - 2.23606797749979) // ~137.507764°

/**
 * Wraps screen content over a calm, mathematically pure, GPU-cached canvas pattern.
 * Respects user-selected [BackgroundPatternStyle] and [PatternIntensity] from
 * [LocalPingBackBackdrop] with zero idle CPU usage and crisp legibility underneath cards.
 */
@Composable
fun PingBackScreenCanvas(
    variant: PingBackBackdropVariant = PingBackBackdropVariant.SUBTLE,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val config = LocalPingBackBackdrop.current
    val bg = MaterialTheme.colorScheme.background
    val ink = MaterialTheme.colorScheme.primary
    val subtleInk = MaterialTheme.colorScheme.onSurfaceVariant
    val isDark = PingBackTheme.colors.isDark

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bg),
    ) {
        if (config.style != BackgroundPatternStyle.MINIMAL) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val mult = config.intensity.alphaMultiplier
                        val baseAlpha = (if (isDark) 0.088f else 0.068f) * mult
                        val dotAlpha = (if (isDark) 0.072f else 0.056f) * mult
                        val strokeThin = 0.9.dp.toPx()
                        val strokeUltra = 0.65.dp.toPx()
                        val dashEffect = PathEffect.dashPathEffect(
                            floatArrayOf(5.dp.toPx(), 6.dp.toPx()),
                            0f,
                        )
                        val gridStep = 28.dp.toPx()
                        val cache = buildBackdropGeometry(
                            w = size.width,
                            h = size.height,
                            style = config.style,
                            variant = variant,
                            gridStep = gridStep,
                        )
                        val fadeBrush = Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Transparent,
                                0.50f to bg.copy(alpha = 0.55f),
                                0.78f to bg,
                                1.0f to bg,
                            ),
                            startY = 0f,
                            endY = size.height,
                        )
                        onDrawBehind {
                            renderBackdrop(
                                cache = cache,
                                ink = ink,
                                subtleInk = subtleInk,
                                baseAlpha = baseAlpha,
                                dotAlpha = dotAlpha,
                                strokeThin = strokeThin,
                                strokeUltra = strokeUltra,
                                dashEffect = dashEffect,
                            )
                            // Whisper-soft vignette fade toward the bottom so lower controls stay ultra-clean
                            drawRect(brush = fadeBrush)
                        }
                    },
            )
        }
        content()
    }
}

/**
 * Miniature live preview swatch of a [BackgroundPatternStyle] used inside Settings
 * so users can visually compare mathematical textures before choosing.
 */
@Composable
fun PingBackMathPatternSwatch(
    style: BackgroundPatternStyle,
    modifier: Modifier = Modifier,
    intensity: PatternIntensity = PatternIntensity.ARTISTIC,
) {
    val bg = PingBackTheme.colors.surfaceSubtle
    val ink = MaterialTheme.colorScheme.primary
    val subtleInk = MaterialTheme.colorScheme.onSurfaceVariant
    val isDark = PingBackTheme.colors.isDark

    Canvas(modifier = modifier.background(bg)) {
        if (style == BackgroundPatternStyle.MINIMAL) return@Canvas
        val mult = (intensity.alphaMultiplier * 1.45f).coerceAtMost(2.4f)
        val baseAlpha = (if (isDark) 0.16f else 0.13f) * mult
        val dotAlpha = (if (isDark) 0.14f else 0.11f) * mult
        val cache = buildBackdropGeometry(
            w = size.width,
            h = size.height,
            style = style,
            variant = PingBackBackdropVariant.HERO,
            gridStep = 14.dp.toPx(),
            isSwatch = true,
        )
        renderBackdrop(
            cache = cache,
            ink = ink,
            subtleInk = subtleInk,
            baseAlpha = baseAlpha,
            dotAlpha = dotAlpha,
            strokeThin = 1.0.dp.toPx(),
            strokeUltra = 0.75.dp.toPx(),
            dashEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx()), 0f),
        )
    }
}

private class BackdropGeometry(
    val paths: List<StyledPath>,
    val circles: List<StyledCircle>,
    val dots: List<StyledDot>,
    val ticks: List<StyledTick>,
)

private class StyledPath(
    val path: Path,
    val alphaFactor: Float,
    val dashed: Boolean = false,
    val useSubtleInk: Boolean = false,
    val ultraThin: Boolean = false,
)

private class StyledCircle(
    val center: Offset,
    val radius: Float,
    val alphaFactor: Float,
    val dashed: Boolean = false,
    val useSubtleInk: Boolean = false,
)

private class StyledDot(
    val center: Offset,
    val radius: Float,
    val alphaFactor: Float,
    val useSubtleInk: Boolean = false,
)

private class StyledTick(
    val start: Offset,
    val end: Offset,
    val alphaFactor: Float,
    val useSubtleInk: Boolean = true,
)

private fun DrawScope.renderBackdrop(
    cache: BackdropGeometry,
    ink: Color,
    subtleInk: Color,
    baseAlpha: Float,
    dotAlpha: Float,
    strokeThin: Float,
    strokeUltra: Float,
    dashEffect: PathEffect,
) {
    for (c in cache.circles) {
        drawCircle(
            color = (if (c.useSubtleInk) subtleInk else ink).copy(alpha = (baseAlpha * c.alphaFactor).coerceIn(0f, 0.55f)),
            radius = c.radius,
            center = c.center,
            style = Stroke(
                width = if (c.dashed) strokeUltra else strokeThin,
                pathEffect = if (c.dashed) dashEffect else null,
            ),
        )
    }
    for (t in cache.ticks) {
        drawLine(
            color = (if (t.useSubtleInk) subtleInk else ink).copy(alpha = (baseAlpha * t.alphaFactor).coerceIn(0f, 0.5f)),
            start = t.start,
            end = t.end,
            strokeWidth = strokeUltra,
            cap = StrokeCap.Round,
        )
    }
    for (p in cache.paths) {
        drawPath(
            path = p.path,
            color = (if (p.useSubtleInk) subtleInk else ink).copy(alpha = (baseAlpha * p.alphaFactor).coerceIn(0f, 0.6f)),
            style = Stroke(
                width = if (p.ultraThin) strokeUltra else strokeThin,
                pathEffect = if (p.dashed) dashEffect else null,
                cap = StrokeCap.Round,
            ),
        )
    }
    for (d in cache.dots) {
        drawCircle(
            color = (if (d.useSubtleInk) subtleInk else ink).copy(alpha = (dotAlpha * d.alphaFactor).coerceIn(0f, 0.55f)),
            radius = d.radius,
            center = d.center,
        )
    }
}

private fun buildBackdropGeometry(
    w: Float,
    h: Float,
    style: BackgroundPatternStyle,
    variant: PingBackBackdropVariant,
    gridStep: Float,
    isSwatch: Boolean = false,
): BackdropGeometry {
    if (w <= 0f || h <= 0f) return BackdropGeometry(emptyList(), emptyList(), emptyList(), emptyList())

    val paths = ArrayList<StyledPath>(8)
    val circles = ArrayList<StyledCircle>(10)
    val dots = ArrayList<StyledDot>(260)
    val ticks = ArrayList<StyledTick>(72)

    val focal = when (variant) {
        PingBackBackdropVariant.HERO -> Offset(w * (if (isSwatch) 0.72f else 0.84f), h * (if (isSwatch) 0.36f else 0.16f))
        PingBackBackdropVariant.CATALOG -> Offset(w * 0.90f, h * 0.08f)
        PingBackBackdropVariant.TIMELINE -> Offset(w * 0.88f, h * 0.13f)
        PingBackBackdropVariant.ORBIT -> Offset(w * 0.50f, h * 0.18f)
        PingBackBackdropVariant.WAVE -> Offset(w * 0.78f, h * 0.14f)
        PingBackBackdropVariant.SUBTLE -> Offset(w * 0.90f, h * 0.11f)
    }
    val refDim = min(w, h)

    when (style) {
        BackgroundPatternStyle.HARMONIC -> {
            // 1. Subtle golden-ratio drafting dot lattice fading downward
            val cols = (w / gridStep).toInt() + 1
            val rows = ((h * (if (isSwatch) 1.0f else 0.52f)) / gridStep).toInt() + 1
            val dotR = if (isSwatch) 0.95f else 1.55f
            for (r in 0..rows) {
                val y = r * gridStep + gridStep * 0.5f
                val vFade = (1f - (y / (h * if (isSwatch) 1.15f else 0.55f))).coerceIn(0f, 1f)
                if (vFade <= 0.02f) continue
                for (c in 0..cols) {
                    val x = c * gridStep + gridStep * 0.5f
                    dots += StyledDot(Offset(x, y), dotR, alphaFactor = 0.55f * vFade, useSubtleInk = true)
                }
            }

            // 2. Golden-ratio concentric resonance rings centered near the focal zone
            val baseR = if (isSwatch) refDim * 0.22f else refDim * 0.16f
            for (k in 0..4) {
                val radius = (baseR * PHI.pow(k * 0.62)).toFloat()
                circles += StyledCircle(
                    center = focal,
                    radius = radius,
                    alphaFactor = (1.0f - k * 0.17f).coerceAtLeast(0.22f),
                    dashed = k % 2 == 1,
                    useSubtleInk = k >= 3,
                )
            }

            // 3. Polar degree ticks around the middle ring (strongest on ORBIT / HERO)
            if (!isSwatch && (variant == PingBackBackdropVariant.ORBIT || variant == PingBackBackdropVariant.HERO)) {
                val tickR = (baseR * PHI.pow(1.24)).toFloat()
                val tickCount = 36
                for (i in 0 until tickCount) {
                    val angle = i * (2.0 * PI / tickCount)
                    val major = i % 3 == 0
                    val len = if (major) 9f else 4.5f
                    val s = Offset(focal.x + (tickR * cos(angle)).toFloat(), focal.y + (tickR * sin(angle)).toFloat())
                    val e = Offset(focal.x + ((tickR + len) * cos(angle)).toFloat(), focal.y + ((tickR + len) * sin(angle)).toFloat())
                    ticks += StyledTick(s, e, alphaFactor = if (major) 0.9f else 0.45f)
                }
            }

            // 4. Layered phase-shifted damped harmonic sine waves
            val waveBaseY = when (variant) {
                PingBackBackdropVariant.WAVE -> h * 0.22f
                PingBackBackdropVariant.TIMELINE -> h * 0.30f
                PingBackBackdropVariant.ORBIT -> h * 0.34f
                else -> h * (if (isSwatch) 0.68f else 0.24f)
            }
            val waveCount = if (variant == PingBackBackdropVariant.WAVE) 4 else 3
            val ampBase = if (isSwatch) h * 0.15f else refDim * 0.095f
            val steps = 110
            for (k in 0 until waveCount) {
                val path = Path()
                val freq = 2.6 + k * 0.65
                val phase = k * 0.78
                val decay = 1.1 + k * 0.22
                val amp = ampBase * (1f - k * 0.18f)
                val yOffset = (k - 1) * (if (isSwatch) 5f else 18f)
                for (i in 0..steps) {
                    val u = i.toFloat() / steps
                    val x = u * w
                    val envelope = exp(-decay * u * 0.75) * (0.45 + 0.55 * sin(PI * u))
                    val y = waveBaseY + yOffset + (amp * envelope * sin(freq * PI * u + phase)).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                paths += StyledPath(
                    path = path,
                    alphaFactor = 1.15f - k * 0.22f,
                    dashed = k == 2,
                    useSubtleInk = k >= 2,
                    ultraThin = k > 0,
                )
            }
        }

        BackgroundPatternStyle.LISSAJOUS -> {
            // Layered harmonic Lissajous figures (harmonograph engraving feel)
            val rx = if (isSwatch) w * 0.36f else refDim * 0.44f
            val ry = if (isSwatch) h * 0.36f else refDim * 0.30f
            val cx = if (isSwatch) w * 0.52f else focal.x - refDim * 0.10f
            val cy = if (isSwatch) h * 0.50f else focal.y + refDim * 0.08f
            val samples = 240
            for (k in 0..3) {
                val path = Path()
                val delta = PI / 2.0 + k * 0.18
                val scale = 1f - k * 0.09f
                for (i in 0..samples) {
                    val t = i * (2.0 * PI / samples)
                    val x = cx + (rx * scale * sin(3.0 * t + delta)).toFloat()
                    val y = cy + (ry * scale * sin(4.0 * t)).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
                paths += StyledPath(
                    path = path,
                    alphaFactor = 1.25f - k * 0.24f,
                    dashed = k == 3,
                    useSubtleInk = k >= 2,
                    ultraThin = k > 0,
                )
            }

            // Secondary subtle polar rose r = R * cos(5θ) in opposite balance corner
            if (!isSwatch) {
                val roseR = refDim * 0.22f
                val roseCenter = Offset(w * 0.16f, h * 0.34f)
                val rosePath = Path()
                val roseSamples = 200
                for (i in 0..roseSamples) {
                    val theta = i * (PI / roseSamples)
                    val r = roseR * cos(5.0 * theta)
                    val x = roseCenter.x + (r * cos(theta)).toFloat()
                    val y = roseCenter.y + (r * sin(theta)).toFloat()
                    if (i == 0) rosePath.moveTo(x, y) else rosePath.lineTo(x, y)
                }
                paths += StyledPath(rosePath, alphaFactor = 0.65f, useSubtleInk = true, ultraThin = true)

                // Hairline Cartesian crosshairs through focal point
                ticks += StyledTick(Offset(cx - rx * 1.15f, cy), Offset(cx + rx * 1.15f, cy), alphaFactor = 0.32f)
                ticks += StyledTick(Offset(cx, cy - ry * 1.15f), Offset(cx, cy + ry * 1.15f), alphaFactor = 0.32f)
            }
        }

        BackgroundPatternStyle.FIBONACCI -> {
            // Authentic golden-angle phyllotaxis dot constellation (137.508°)
            val count = if (isSwatch) 95 else 210
            val maxRadius = if (isSwatch) refDim * 0.56f else refDim * 0.72f
            val cScale = maxRadius / sqrt(count.toFloat())
            for (n in 1..count) {
                val theta = n * GOLDEN_ANGLE
                val r = cScale * sqrt(n.toFloat())
                val x = focal.x + (r * cos(theta)).toFloat()
                val y = focal.y + (r * sin(theta)).toFloat()
                if (x < -16f || x > w + 16f || y < -16f || y > h + 16f) continue
                val norm = (n.toFloat() / count).coerceIn(0f, 1f)
                val dotR = (if (isSwatch) 1.0f else 1.35f) + (1f - norm) * (if (isSwatch) 1.0f else 1.6f)
                val fade = (1f - norm * 0.72f).coerceIn(0.18f, 1f)
                dots += StyledDot(
                    center = Offset(x, y),
                    radius = dotR,
                    alphaFactor = 1.15f * fade,
                    useSubtleInk = n % 3 == 0,
                )
            }

            // Two delicate counter-rotating logarithmic golden spirals
            val b = 0.175
            val a = if (isSwatch) 3.5f else 9f
            for (arm in 0..1) {
                val path = Path()
                val phaseOffset = arm * PI
                val steps = 160
                for (i in 0..steps) {
                    val theta = i * (3.8 * PI / steps)
                    val r = (a * exp(b * theta)).toFloat()
                    if (r > maxRadius * 1.18f) break
                    val x = focal.x + (r * cos(theta + phaseOffset)).toFloat()
                    val y = focal.y + (r * sin(theta + phaseOffset)).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                paths += StyledPath(
                    path = path,
                    alphaFactor = if (arm == 0) 0.95f else 0.55f,
                    dashed = arm == 1,
                    useSubtleInk = arm == 1,
                    ultraThin = arm == 1,
                )
            }

            // Faint golden framing arc
            circles += StyledCircle(
                center = focal,
                radius = maxRadius * 0.618f,
                alphaFactor = 0.42f,
                dashed = true,
                useSubtleInk = true,
            )
        }

        BackgroundPatternStyle.MINIMAL -> Unit
    }

    return BackdropGeometry(paths, circles, dots, ticks)
}
