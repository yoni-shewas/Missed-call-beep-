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

private val GoldAccentLight = Color(0xFFD29528) // Warm brass-gold echoing the Resonance beacon dot
private val GoldAccentDark = Color(0xFFFFD166)  // Luminous honey-gold on dark canvases

/**
 * Wraps screen content over a calm, mathematically pure, GPU-cached canvas artwork.
 * Layers ambient radial glow, harmonic/geometric curves, and delicate brass-gold accents
 * matching [BackgroundPatternStyle] and [PatternIntensity] from [LocalPingBackBackdrop],
 * with zero idle CPU usage and crisp legibility underneath cards.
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
    val accentInk = if (isDark) GoldAccentDark else GoldAccentLight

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
                        val baseAlpha = (if (isDark) 0.145f else 0.115f) * mult
                        val dotAlpha = (if (isDark) 0.130f else 0.105f) * mult
                        val accentAlpha = (if (isDark) 0.165f else 0.135f) * mult
                        val strokeThin = 1.05.dp.toPx()
                        val strokeUltra = 0.70.dp.toPx()
                        val dashEffect = PathEffect.dashPathEffect(
                            floatArrayOf(5.dp.toPx(), 6.dp.toPx()),
                            0f,
                        )
                        val gridStep = 28.dp.toPx()
                        val focal = focalPointFor(size.width, size.height, variant, isSwatch = false)
                        val counterFocal = Offset(size.width * 0.12f, size.height * 0.70f)
                        val cache = buildBackdropGeometry(
                            w = size.width,
                            h = size.height,
                            style = config.style,
                            variant = variant,
                            gridStep = gridStep,
                            isSwatch = false,
                        )
                        val primaryGlow = Brush.radialGradient(
                            colors = listOf(
                                ink.copy(alpha = ((if (isDark) 0.15f else 0.085f) * mult).coerceAtMost(0.24f)),
                                Color.Transparent,
                            ),
                            center = focal,
                            radius = (min(size.width, size.height) * 0.85f).coerceAtLeast(1f),
                        )
                        val warmGlow = Brush.radialGradient(
                            colors = listOf(
                                accentInk.copy(alpha = ((if (isDark) 0.06f else 0.065f) * mult).coerceAtMost(0.11f)),
                                Color.Transparent,
                            ),
                            center = counterFocal,
                            radius = (min(size.width, size.height) * 0.72f).coerceAtLeast(1f),
                        )
                        val fadeBrush = Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Transparent,
                                0.58f to bg.copy(alpha = 0.22f),
                                0.88f to bg.copy(alpha = 0.56f),
                                1.0f to bg.copy(alpha = 0.72f),
                            ),
                            startY = 0f,
                            endY = size.height,
                        )
                        onDrawBehind {
                            drawRect(brush = primaryGlow)
                            drawRect(brush = warmGlow)
                            renderBackdrop(
                                cache = cache,
                                ink = ink,
                                subtleInk = subtleInk,
                                accentInk = accentInk,
                                baseAlpha = baseAlpha,
                                dotAlpha = dotAlpha,
                                accentAlpha = accentAlpha,
                                strokeThin = strokeThin,
                                strokeUltra = strokeUltra,
                                dashEffect = dashEffect,
                            )
                            // Gentle edge easing so bottom actions and navigation remain serene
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
 * so users can visually compare mathematical artwork before choosing.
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
    val accentInk = if (isDark) GoldAccentDark else GoldAccentLight

    Canvas(modifier = modifier.background(bg)) {
        if (style == BackgroundPatternStyle.MINIMAL) return@Canvas
        val mult = (intensity.alphaMultiplier * 1.18f).coerceAtMost(1.85f)
        val baseAlpha = (if (isDark) 0.19f else 0.155f) * mult
        val dotAlpha = (if (isDark) 0.17f else 0.14f) * mult
        val accentAlpha = (if (isDark) 0.22f else 0.18f) * mult
        val focal = focalPointFor(size.width, size.height, PingBackBackdropVariant.HERO, isSwatch = true)
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(ink.copy(alpha = if (isDark) 0.20f else 0.12f), Color.Transparent),
                center = focal,
                radius = (min(size.width, size.height) * 0.95f).coerceAtLeast(1f),
            ),
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(accentInk.copy(alpha = if (isDark) 0.10f else 0.09f), Color.Transparent),
                center = Offset(size.width * 0.18f, size.height * 0.80f),
                radius = (min(size.width, size.height) * 0.72f).coerceAtLeast(1f),
            ),
        )
        val cache = buildBackdropGeometry(
            w = size.width,
            h = size.height,
            style = style,
            variant = PingBackBackdropVariant.HERO,
            gridStep = 13.dp.toPx(),
            isSwatch = true,
        )
        renderBackdrop(
            cache = cache,
            ink = ink,
            subtleInk = subtleInk,
            accentInk = accentInk,
            baseAlpha = baseAlpha,
            dotAlpha = dotAlpha,
            accentAlpha = accentAlpha,
            strokeThin = 1.05.dp.toPx(),
            strokeUltra = 0.75.dp.toPx(),
            dashEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx()), 0f),
        )
    }
}

private enum class InkTone {
    PRIMARY,
    SUBTLE,
    ACCENT,
}

private class BackdropGeometry(
    val ribbons: List<StyledRibbon>,
    val paths: List<StyledPath>,
    val circles: List<StyledCircle>,
    val dots: List<StyledDot>,
    val ticks: List<StyledTick>,
)

private class StyledRibbon(
    val path: Path,
    val alphaFactor: Float,
    val tone: InkTone = InkTone.PRIMARY,
)

private class StyledPath(
    val path: Path,
    val alphaFactor: Float,
    val dashed: Boolean = false,
    val tone: InkTone = InkTone.PRIMARY,
    val ultraThin: Boolean = false,
)

private class StyledCircle(
    val center: Offset,
    val radius: Float,
    val alphaFactor: Float,
    val dashed: Boolean = false,
    val tone: InkTone = InkTone.PRIMARY,
)

private class StyledDot(
    val center: Offset,
    val radius: Float,
    val alphaFactor: Float,
    val tone: InkTone = InkTone.PRIMARY,
)

private class StyledTick(
    val start: Offset,
    val end: Offset,
    val alphaFactor: Float,
    val tone: InkTone = InkTone.SUBTLE,
)

private fun focalPointFor(
    w: Float,
    h: Float,
    variant: PingBackBackdropVariant,
    isSwatch: Boolean,
): Offset = when (variant) {
    PingBackBackdropVariant.HERO -> Offset(w * (if (isSwatch) 0.70f else 0.84f), h * (if (isSwatch) 0.34f else 0.16f))
    PingBackBackdropVariant.CATALOG -> Offset(w * 0.90f, h * 0.08f)
    PingBackBackdropVariant.TIMELINE -> Offset(w * 0.88f, h * 0.13f)
    PingBackBackdropVariant.ORBIT -> Offset(w * 0.50f, h * 0.18f)
    PingBackBackdropVariant.WAVE -> Offset(w * 0.78f, h * 0.14f)
    PingBackBackdropVariant.SUBTLE -> Offset(w * 0.90f, h * 0.11f)
}

private fun DrawScope.renderBackdrop(
    cache: BackdropGeometry,
    ink: Color,
    subtleInk: Color,
    accentInk: Color,
    baseAlpha: Float,
    dotAlpha: Float,
    accentAlpha: Float,
    strokeThin: Float,
    strokeUltra: Float,
    dashEffect: PathEffect,
) {
    fun colorFor(tone: InkTone, factor: Float, maxAlpha: Float): Color {
        val base = when (tone) {
            InkTone.PRIMARY -> ink
            InkTone.SUBTLE -> subtleInk
            InkTone.ACCENT -> accentInk
        }
        val alphaSource = if (tone == InkTone.ACCENT) accentAlpha else baseAlpha
        return base.copy(alpha = (alphaSource * factor).coerceIn(0f, maxAlpha))
    }

    for (rib in cache.ribbons) {
        drawPath(
            path = rib.path,
            color = colorFor(rib.tone, rib.alphaFactor, maxAlpha = 0.16f),
        )
    }
    for (c in cache.circles) {
        drawCircle(
            color = colorFor(c.tone, c.alphaFactor, maxAlpha = 0.55f),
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
            color = colorFor(t.tone, t.alphaFactor, maxAlpha = 0.50f),
            start = t.start,
            end = t.end,
            strokeWidth = strokeUltra,
            cap = StrokeCap.Round,
        )
    }
    for (p in cache.paths) {
        drawPath(
            path = p.path,
            color = colorFor(p.tone, p.alphaFactor, maxAlpha = 0.62f),
            style = Stroke(
                width = if (p.ultraThin) strokeUltra else strokeThin,
                pathEffect = if (p.dashed) dashEffect else null,
                cap = StrokeCap.Round,
            ),
        )
    }
    for (d in cache.dots) {
        val src = when (d.tone) {
            InkTone.PRIMARY -> ink.copy(alpha = (dotAlpha * d.alphaFactor).coerceIn(0f, 0.58f))
            InkTone.SUBTLE -> subtleInk.copy(alpha = (dotAlpha * d.alphaFactor).coerceIn(0f, 0.50f))
            InkTone.ACCENT -> accentInk.copy(alpha = (accentAlpha * 1.15f * d.alphaFactor).coerceIn(0f, 0.68f))
        }
        drawCircle(
            color = src,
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
    if (w <= 0f || h <= 0f) {
        return BackdropGeometry(emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
    }

    val ribbons = ArrayList<StyledRibbon>(2)
    val paths = ArrayList<StyledPath>(14)
    val circles = ArrayList<StyledCircle>(16)
    val dots = ArrayList<StyledDot>(320)
    val ticks = ArrayList<StyledTick>(110)

    val focal = focalPointFor(w, h, variant, isSwatch)
    val refDim = min(w, h)

    when (style) {
        BackgroundPatternStyle.HARMONIC -> {
            // 1. Golden-ratio drafting dot lattice fading softly across the canvas
            val cols = (w / gridStep).toInt() + 1
            val rows = ((h * (if (isSwatch) 1.0f else 0.72f)) / gridStep).toInt() + 1
            val dotR = if (isSwatch) 0.95f else 1.6f
            for (r in 0..rows) {
                val y = r * gridStep + gridStep * 0.5f
                val vFade = (1f - (y / (h * if (isSwatch) 1.18f else 0.76f))).coerceIn(0f, 1f)
                if (vFade <= 0.03f) continue
                for (c in 0..cols) {
                    val x = c * gridStep + gridStep * 0.5f
                    dots += StyledDot(
                        center = Offset(x, y),
                        radius = dotR,
                        alphaFactor = 0.52f * vFade,
                        tone = InkTone.SUBTLE,
                    )
                }
            }

            // 2. Primary golden-ratio resonance rings radiating from focal point
            val baseR = if (isSwatch) refDim * 0.21f else refDim * 0.145f
            for (k in 0..5) {
                val radius = (baseR * PHI.pow(k * 0.62)).toFloat()
                circles += StyledCircle(
                    center = focal,
                    radius = radius,
                    alphaFactor = (1.05f - k * 0.14f).coerceAtLeast(0.26f),
                    dashed = k % 2 == 1,
                    tone = when {
                        k == 2 -> InkTone.ACCENT
                        k >= 4 -> InkTone.SUBTLE
                        else -> InkTone.PRIMARY
                    },
                )
            }

            // 3. Secondary acoustic counter-echo rings in lower-left for wave-interference art
            if (!isSwatch) {
                val echoCenter = Offset(w * 0.08f, h * 0.68f)
                val echoBase = refDim * 0.16f
                for (k in 0..3) {
                    circles += StyledCircle(
                        center = echoCenter,
                        radius = (echoBase * PHI.pow(k * 0.65)).toFloat(),
                        alphaFactor = (0.58f - k * 0.10f).coerceAtLeast(0.20f),
                        dashed = k % 2 == 0,
                        tone = if (k == 1) InkTone.ACCENT else InkTone.SUBTLE,
                    )
                }
            }

            // 4. Precision astrolabe compass ticks around ring 2
            if (!isSwatch) {
                val tickR = (baseR * PHI.pow(1.24)).toFloat()
                val tickCount = if (variant == PingBackBackdropVariant.ORBIT || variant == PingBackBackdropVariant.HERO) 36 else 24
                for (i in 0 until tickCount) {
                    val angle = i * (2.0 * PI / tickCount)
                    val major = i % 3 == 0
                    val len = if (major) 11f else 5.5f
                    val s = Offset(focal.x + (tickR * cos(angle)).toFloat(), focal.y + (tickR * sin(angle)).toFloat())
                    val e = Offset(focal.x + ((tickR + len) * cos(angle)).toFloat(), focal.y + ((tickR + len) * sin(angle)).toFloat())
                    ticks += StyledTick(
                        start = s,
                        end = e,
                        alphaFactor = if (major) 0.92f else 0.48f,
                        tone = if (major && i % 9 == 0) InkTone.ACCENT else InkTone.SUBTLE,
                    )
                }
            }

            // 5. Layered damped harmonic silk waves + translucent ribbon fill + equilibrium nodes
            val waveBaseY = when (variant) {
                PingBackBackdropVariant.WAVE -> h * 0.24f
                PingBackBackdropVariant.TIMELINE -> h * 0.34f
                PingBackBackdropVariant.ORBIT -> h * 0.36f
                else -> h * (if (isSwatch) 0.68f else 0.28f)
            }
            val waveCount = if (variant == PingBackBackdropVariant.WAVE) 5 else 4
            val ampBase = if (isSwatch) h * 0.18f else refDim * 0.105f
            val steps = 120
            val wave0Points = ArrayList<Offset>(steps + 1)
            val wave1Points = ArrayList<Offset>(steps + 1)
            for (k in 0 until waveCount) {
                val path = Path()
                val freq = 2.6 + k * 0.62
                val phase = k * 0.72
                val decay = 0.95 + k * 0.22
                val amp = ampBase * (1f - k * 0.16f)
                val yOffset = (k - 1) * (if (isSwatch) 5.5f else 22f)
                for (i in 0..steps) {
                    val u = i.toFloat() / steps
                    val x = u * w
                    val envelope = exp(-decay * u * 0.68) * (0.48 + 0.52 * sin(PI * u))
                    val sinVal = sin(freq * PI * u + phase)
                    val y = waveBaseY + yOffset + (amp * envelope * sinVal).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    if (k == 0) wave0Points += Offset(x, y)
                    if (k == 1) wave1Points += Offset(x, y)
                    // Place delicate brass-gold harmonic dots near crests on the lead wave
                    if (k == 0 && !isSwatch && i in 12..steps - 12 && i % 24 == 0) {
                        dots += StyledDot(Offset(x, y), radius = 3.2f, alphaFactor = 1.0f, tone = InkTone.ACCENT)
                    }
                }
                paths += StyledPath(
                    path = path,
                    alphaFactor = 1.18f - k * 0.20f,
                    dashed = k == 2,
                    tone = when (k) {
                        0 -> InkTone.PRIMARY
                        3 -> InkTone.ACCENT
                        else -> InkTone.SUBTLE
                    },
                    ultraThin = k > 1,
                )
            }
            if (wave0Points.size == wave1Points.size && wave0Points.isNotEmpty()) {
                val ribbonPath = Path().apply {
                    moveTo(wave0Points[0].x, wave0Points[0].y)
                    for (i in 1 until wave0Points.size) lineTo(wave0Points[i].x, wave0Points[i].y)
                    for (i in wave1Points.indices.reversed()) lineTo(wave1Points[i].x, wave1Points[i].y)
                    close()
                }
                ribbons += StyledRibbon(ribbonPath, alphaFactor = 0.26f, tone = InkTone.PRIMARY)
            }

            // 6. Subtle sweeping vertical-side Lissajous/sine filament on lower-right edge for balance
            if (!isSwatch) {
                val sidePath = Path()
                for (i in 0..90) {
                    val u = i.toFloat() / 90f
                    val y = h * (0.42f + u * 0.50f)
                    val x = w * 0.90f - (refDim * 0.08f * sin(u * 2.5 * PI)).toFloat()
                    if (i == 0) sidePath.moveTo(x, y) else sidePath.lineTo(x, y)
                }
                paths += StyledPath(sidePath, alphaFactor = 0.48f, dashed = true, tone = InkTone.SUBTLE, ultraThin = true)
            }
        }

        BackgroundPatternStyle.LISSAJOUS -> {
            // 1. Harmonograph family: 6 layered phase-evolving Lissajous silk curves (3:4 harmony)
            val rx = if (isSwatch) w * 0.37f else refDim * 0.48f
            val ry = if (isSwatch) h * 0.37f else refDim * 0.34f
            val cx = if (isSwatch) w * 0.52f else focal.x - refDim * 0.14f
            val cy = if (isSwatch) h * 0.50f else focal.y + refDim * 0.12f
            val samples = 240
            for (k in 0..5) {
                val path = Path()
                val delta = PI / 2.0 + k * 0.14
                val scale = 1f - k * 0.075f
                for (i in 0..samples) {
                    val t = i * (2.0 * PI / samples)
                    val x = cx + (rx * scale * sin(3.0 * t + delta)).toFloat()
                    val y = cy + (ry * scale * sin(4.0 * t)).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
                paths += StyledPath(
                    path = path,
                    alphaFactor = (1.22f - k * 0.16f).coerceAtLeast(0.32f),
                    dashed = k == 4,
                    tone = when (k) {
                        2 -> InkTone.ACCENT
                        4, 5 -> InkTone.SUBTLE
                        else -> InkTone.PRIMARY
                    },
                    ultraThin = k > 1,
                )
            }

            // 2. Dual counter-balanced polar roses: r = R cos(5θ) & companion r = r₂ cos(3θ)
            if (!isSwatch) {
                val roseR = refDim * 0.24f
                val roseCenter = Offset(w * 0.14f, h * 0.42f)
                val rosePath = Path()
                val roseSamples = 220
                for (i in 0..roseSamples) {
                    val theta = i * (PI / roseSamples)
                    val r = roseR * cos(5.0 * theta)
                    val x = roseCenter.x + (r * cos(theta)).toFloat()
                    val y = roseCenter.y + (r * sin(theta)).toFloat()
                    if (i == 0) rosePath.moveTo(x, y) else rosePath.lineTo(x, y)
                }
                paths += StyledPath(rosePath, alphaFactor = 0.78f, tone = InkTone.SUBTLE, ultraThin = true)
                dots += StyledDot(roseCenter, radius = 3.0f, alphaFactor = 0.95f, tone = InkTone.ACCENT)

                val miniR = refDim * 0.085f
                val miniCenter = Offset(w * 0.88f, h * 0.08f)
                val miniPath = Path()
                for (i in 0..150) {
                    val theta = i * (PI / 150.0)
                    val r = miniR * cos(3.0 * theta)
                    val x = miniCenter.x + (r * cos(theta)).toFloat()
                    val y = miniCenter.y + (r * sin(theta)).toFloat()
                    if (i == 0) miniPath.moveTo(x, y) else miniPath.lineTo(x, y)
                }
                paths += StyledPath(miniPath, alphaFactor = 0.72f, tone = InkTone.ACCENT, ultraThin = true)

                // 3. Parabolic string-art curve stitching envelope anchored in the lower-right corner
                val fanCount = 14
                val fanSpan = refDim * 0.56f
                val ox = w * 0.98f
                val oy = h * 0.88f
                for (i in 0..fanCount) {
                    val frac = i.toFloat() / fanCount
                    ticks += StyledTick(
                        start = Offset(ox - fanSpan * frac, oy),
                        end = Offset(ox, oy - fanSpan * (1f - frac)),
                        alphaFactor = 0.44f,
                        tone = if (i % 4 == 0) InkTone.ACCENT else InkTone.SUBTLE,
                    )
                }

                // 4. Precision drafting crosshairs through harmonograph origin
                ticks += StyledTick(Offset(cx - rx * 1.15f, cy), Offset(cx + rx * 1.15f, cy), alphaFactor = 0.36f)
                ticks += StyledTick(Offset(cx, cy - ry * 1.15f), Offset(cx, cy + ry * 1.15f), alphaFactor = 0.36f)
                dots += StyledDot(Offset(cx, cy), radius = 3.2f, alphaFactor = 1.0f, tone = InkTone.ACCENT)
            }
        }

        BackgroundPatternStyle.FIBONACCI -> {
            // 1. Authentic golden-angle phyllotaxis dot constellation (137.508°) with gold Fibonacci arms
            val spiralCenter = if (isSwatch) Offset(w * 0.56f, h * 0.50f) else focal
            val count = if (isSwatch) 128 else 240
            val maxRadius = if (isSwatch) refDim * 0.96f else refDim * 0.76f
            val cScale = maxRadius / sqrt(count.toFloat())
            for (n in 1..count) {
                val theta = n * GOLDEN_ANGLE
                val r = cScale * sqrt(n.toFloat())
                val x = spiralCenter.x + (r * cos(theta)).toFloat()
                val y = spiralCenter.y + (r * sin(theta)).toFloat()
                if (x < -16f || x > w + 16f || y < -16f || y > h + 16f) continue
                val norm = (n.toFloat() / count).coerceIn(0f, 1f)
                val isGoldSeed = n % 13 == 0 || n % 21 == 0
                val dotR = (if (isSwatch) 1.25f else 1.45f) + (1f - norm) * (if (isSwatch) 1.35f else 1.85f) + (if (isGoldSeed && !isSwatch) 0.7f else 0f)
                val fade = (1f - norm * 0.65f).coerceIn(0.24f, 1f)
                dots += StyledDot(
                    center = Offset(x, y),
                    radius = dotR,
                    alphaFactor = (if (isGoldSeed) 1.32f else 1.12f) * fade,
                    tone = when {
                        isGoldSeed -> InkTone.ACCENT
                        n % 3 == 0 -> InkTone.SUBTLE
                        else -> InkTone.PRIMARY
                    },
                )
            }

            // 2. Three counter-rotating logarithmic golden spirals
            val b = 0.175
            val a = if (isSwatch) 4.2f else 8.5f
            for (arm in 0..2) {
                val path = Path()
                val phaseOffset = arm * (2.0 * PI / 3.0)
                val steps = 165
                for (i in 0..steps) {
                    val theta = i * (3.9 * PI / steps)
                    val r = (a * exp(b * theta)).toFloat()
                    if (r > maxRadius * 1.22f) break
                    val x = spiralCenter.x + (r * cos(theta + phaseOffset)).toFloat()
                    val y = spiralCenter.y + (r * sin(theta + phaseOffset)).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                paths += StyledPath(
                    path = path,
                    alphaFactor = when (arm) {
                        0 -> 1.05f
                        1 -> 0.72f
                        else -> 0.64f
                    },
                    dashed = arm == 1,
                    tone = when (arm) {
                        0 -> InkTone.PRIMARY
                        1 -> InkTone.SUBTLE
                        else -> InkTone.ACCENT
                    },
                    ultraThin = arm > 0,
                )
            }

            // 3. Architectural golden framing rings & delicate vertex rectangle
            circles += StyledCircle(
                center = spiralCenter,
                radius = maxRadius * 0.618f,
                alphaFactor = 0.48f,
                dashed = true,
                tone = InkTone.SUBTLE,
            )
            circles += StyledCircle(
                center = spiralCenter,
                radius = maxRadius * 0.382f,
                alphaFactor = 0.42f,
                tone = InkTone.ACCENT,
            )

            // 4. Secondary counter-balance phyllotaxis mini-bloom near lower-left edge
            if (!isSwatch) {
                val echoCenter = Offset(w * 0.08f, h * 0.72f)
                val echoCount = 55
                val echoMaxR = refDim * 0.34f
                val echoScale = echoMaxR / sqrt(echoCount.toFloat())
                for (n in 1..echoCount) {
                    val theta = n * GOLDEN_ANGLE
                    val r = echoScale * sqrt(n.toFloat())
                    val x = echoCenter.x + (r * cos(theta)).toFloat()
                    val y = echoCenter.y + (r * sin(theta)).toFloat()
                    if (x < -12f || x > w + 12f || y < -12f || y > h + 12f) continue
                    val norm = n.toFloat() / echoCount
                    dots += StyledDot(
                        center = Offset(x, y),
                        radius = 1.2f + (1f - norm) * 1.1f,
                        alphaFactor = 0.78f * (1f - norm * 0.6f),
                        tone = if (n % 8 == 0) InkTone.ACCENT else InkTone.SUBTLE,
                    )
                }
            }
        }

        BackgroundPatternStyle.MINIMAL -> Unit
    }

    return BackdropGeometry(ribbons, paths, circles, dots, ticks)
}
