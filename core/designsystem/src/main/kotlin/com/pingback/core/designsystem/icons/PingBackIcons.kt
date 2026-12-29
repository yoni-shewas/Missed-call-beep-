package com.pingback.core.designsystem.icons

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.CallMissed
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Publish
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import com.pingback.core.model.NotificationCategory
import com.pingback.core.model.SoundProfile

object PingBackIcons {

    /**
     * Exact PingBack heartbeat/pulse waveform used in the brand logo square,
     * Home hero ring, Activity bottom tab, and Classic beep icon.
     */
    val PulseWave: ImageVector by lazy {
        ImageVector.Builder(
            name = "PingBackPulseWave",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(3f, 12.5f)
                lineTo(7.2f, 12.5f)
                lineTo(9.4f, 6.2f)
                lineTo(13.2f, 18.0f)
                lineTo(15.8f, 10.2f)
                lineTo(17.5f, 12.5f)
                lineTo(21f, 12.5f)
            }
        }.build()
    }

    /**
     * Crosshair / Pro sparkle icon matching Settings & Pro screens in Design_inspo.
     */
    val ProCrosshair: ImageVector by lazy {
        ImageVector.Builder(
            name = "PingBackProCrosshair",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 3.5f)
                lineTo(12f, 8.2f)
                moveTo(12f, 15.8f)
                lineTo(12f, 20.5f)
                moveTo(3.5f, 12f)
                lineTo(8.2f, 12f)
                moveTo(15.8f, 12f)
                lineTo(20.5f, 12f)
                moveTo(12f, 10.2f)
                lineTo(13.8f, 12f)
                lineTo(12f, 13.8f)
                lineTo(10.2f, 12f)
                close()
            }
        }.build()
    }

    /**
     * Horizontal tuning sliders icon matching Apps, Settings & Pro screens.
     */
    val Sliders: ImageVector by lazy {
        ImageVector.Builder(
            name = "PingBackSliders",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4f, 7f)
                lineTo(10f, 7f)
                moveTo(14f, 7f)
                lineTo(20f, 7f)
                moveTo(12f, 4.8f)
                lineTo(12f, 9.2f)

                moveTo(4f, 12f)
                lineTo(6.5f, 12f)
                moveTo(10.5f, 12f)
                lineTo(20f, 12f)
                moveTo(8.5f, 9.8f)
                lineTo(8.5f, 14.2f)

                moveTo(4f, 17f)
                lineTo(13.5f, 17f)
                moveTo(17.5f, 17f)
                lineTo(20f, 17f)
                moveTo(15.5f, 14.8f)
                lineTo(15.5f, 19.2f)
            }
        }.build()
    }

    /**
     * 2x2 outlined grid icon matching Apps tab in bottom navigation.
     */
    val AppsGrid: ImageVector by lazy {
        ImageVector.Builder(
            name = "PingBackAppsGrid",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            val s = 6.2f
            val r = 1.5f
            listOf(4f to 4f, 13.8f to 4f, 4f to 13.8f, 13.8f to 13.8f).forEach { (x, y) ->
                path(
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = 1.8f,
                    strokeLineJoin = StrokeJoin.Round,
                ) {
                    moveTo(x + r, y)
                    lineTo(x + s - r, y)
                    quadTo(x + s, y, x + s, y + r)
                    lineTo(x + s, y + s - r)
                    quadTo(x + s, y + s, x + s - r, y + s)
                    lineTo(x + r, y + s)
                    quadTo(x, y + s, x, y + s - r)
                    lineTo(x, y + r)
                    quadTo(x, y, x + r, y)
                    close()
                }
            }
        }.build()
    }

    /**
     * Half-split circle matching Theme row in Settings.
     */
    val ThemeSplit: ImageVector by lazy {
        ImageVector.Builder(
            name = "PingBackThemeSplit",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(12f, 3.5f)
                arcTo(8.5f, 8.5f, 0f, true, true, 11.99f, 3.5f)
                close()
                moveTo(12f, 3.5f)
                lineTo(12f, 20.5f)
            }
        }.build()
    }

    /**
     * Crisp horizontal outlined battery icon matching Settings in Design_inspo.
     */
    val BatteryOutline: ImageVector by lazy {
        ImageVector.Builder(
            name = "PingBackBatteryOutline",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(3.5f, 8.5f)
                lineTo(17.5f, 8.5f)
                quadTo(19f, 8.5f, 19f, 10f)
                lineTo(19f, 14f)
                quadTo(19f, 15.5f, 17.5f, 15.5f)
                lineTo(3.5f, 15.5f)
                quadTo(2f, 15.5f, 2f, 14f)
                lineTo(2f, 10f)
                quadTo(2f, 8.5f, 3.5f, 8.5f)
                close()
                moveTo(21.2f, 10.6f)
                lineTo(21.2f, 13.4f)
                moveTo(9.8f, 10.2f)
                lineTo(8.3f, 12.2f)
                lineTo(10.8f, 12.2f)
                lineTo(9.3f, 14.0f)
            }
        }.build()
    }

    /**
     * Simple home outline icon matching Design_inspo bottom bar.
     */
    val HomeOutline: ImageVector by lazy {
        ImageVector.Builder(
            name = "PingBackHome",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4f, 10.5f)
                lineTo(12f, 4f)
                lineTo(20f, 10.5f)
                lineTo(20f, 19f)
                quadTo(20f, 20f, 19f, 20f)
                lineTo(14.5f, 20f)
                lineTo(14.5f, 14.5f)
                lineTo(9.5f, 14.5f)
                lineTo(9.5f, 20f)
                lineTo(5f, 20f)
                quadTo(4f, 20f, 4f, 19f)
                close()
            }
        }.build()
    }

    fun categoryIcon(category: NotificationCategory, packageName: String = ""): ImageVector =
        when {
            category == NotificationCategory.MISSED_CALL -> Icons.Outlined.CallMissed
            packageName.contains("dialer", ignoreCase = true) ||
                packageName.contains("phone", ignoreCase = true) ||
                packageName.contains("telecom", ignoreCase = true) -> Icons.Outlined.Phone
            category == NotificationCategory.EMAIL -> Icons.Outlined.Email
            category == NotificationCategory.MESSAGE -> Icons.Outlined.ChatBubbleOutline
            else -> Icons.Outlined.NotificationsNone
        }

    fun soundProfileIcon(profile: SoundProfile): ImageVector = when (profile) {
        SoundProfile.CLASSIC_BEEP -> PulseWave
        SoundProfile.SOFT_CHIME -> Icons.Outlined.Publish
        SoundProfile.STRONG_ALERT -> Icons.Outlined.NotificationsNone
        SoundProfile.VIBRATION_ONLY -> Icons.Outlined.Vibration
        SoundProfile.SILENT -> Icons.AutoMirrored.Outlined.VolumeOff
        SoundProfile.CRYSTAL_PULSE -> ProCrosshair
        SoundProfile.DOUBLE_PING -> Icons.AutoMirrored.Outlined.VolumeUp
        SoundProfile.WARM_BELL -> Icons.Outlined.NotificationsNone
    }
}
