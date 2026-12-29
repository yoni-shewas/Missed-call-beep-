package com.pingback.core.designsystem.components

import android.content.pm.PackageManager
import android.text.format.DateFormat
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pingback.core.designsystem.icons.PingBackIcons
import com.pingback.core.designsystem.theme.PingBackTheme
import com.pingback.core.model.NotificationCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun PingBackCard(
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(20.dp),
    containerColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = PingBackTheme.colors.border,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val surfaceMod = if (onClick != null) {
        modifier.clip(shape).clickable(onClick = onClick)
    } else {
        modifier
    }
    Surface(
        modifier = surfaceMod,
        shape = shape,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column(content = content)
    }
}

@Composable
fun PingBackHighlightCard(
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(20.dp),
    containerColor: Color = PingBackTheme.colors.highlightCardBackground,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val surfaceMod = if (onClick != null) {
        modifier.clip(shape).clickable(onClick = onClick)
    } else {
        modifier
    }
    Surface(
        modifier = surfaceMod,
        shape = shape,
        color = containerColor,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column(content = content)
    }
}

@Composable
fun PingBackDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier,
        thickness = 1.dp,
        color = PingBackTheme.colors.border,
    )
}

@Composable
fun PingBackSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailingText: String? = null,
    onTrailingClick: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (trailingText != null) {
            val textMod = if (onTrailingClick != null) {
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onTrailingClick)
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            } else {
                Modifier
            }
            Text(
                text = trailingText,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = textMod,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun PingBackIconTile(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    size: Dp = 38.dp,
    iconSize: Dp = 19.dp,
    cornerRadius: Dp = 11.dp,
    containerColor: Color = PingBackTheme.colors.iconTileBackground,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    contentDescription: String? = null,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(containerColor),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
fun PingBackSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentDesc: String? = null,
) {
    val colors = PingBackTheme.colors
    val trackColor by animateColorAsState(
        targetValue = if (checked) colors.switchCheckedTrack else colors.switchUncheckedTrack,
        animationSpec = tween(160),
        label = "switchTrack",
    )
    val thumbColor by animateColorAsState(
        targetValue = if (checked) colors.switchCheckedThumb else colors.switchUncheckedThumb,
        animationSpec = tween(160),
        label = "switchThumb",
    )
    val borderColor by animateColorAsState(
        targetValue = if (checked) colors.switchCheckedTrack else colors.border,
        animationSpec = tween(160),
        label = "switchBorder",
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 22.dp else 4.dp,
        animationSpec = tween(160),
        label = "switchOffset",
    )

    Box(
        modifier = modifier
            .width(48.dp)
            .height(28.dp)
            .clip(CircleShape)
            .background(trackColor)
            .border(1.dp, borderColor, CircleShape)
            .semantics {
                if (contentDesc != null) contentDescription = contentDesc
                stateDescription = if (checked) "On" else "Off"
            }
            .clickable(
                enabled = enabled,
                role = Role.Switch,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { onCheckedChange(!checked) },
            ),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(21.dp)
                .clip(CircleShape)
                .background(thumbColor),
        )
    }
}

@Composable
fun PingBackListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingIcon: ImageVector? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    leadingTileColor: Color = PingBackTheme.colors.iconTileBackground,
    trailingText: String? = null,
    showChevron: Boolean = false,
    trailingContent: (@Composable () -> Unit)? = null,
    useBareLeadingIcon: Boolean = false,
    subtitleMaxLines: Int = 2,
    rowVerticalPadding: Dp = 12.dp,
    minHeight: Dp = 56.dp,
    onClick: (() -> Unit)? = null,
) {
    val rowMod = if (onClick != null) {
        modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .defaultMinSize(minHeight = minHeight)
            .padding(horizontal = 16.dp, vertical = rowVerticalPadding)
    } else {
        modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = minHeight)
            .padding(horizontal = 16.dp, vertical = rowVerticalPadding)
    }

    Row(
        modifier = rowMod,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            leadingContent != null -> {
                leadingContent()
                Spacer(Modifier.width(12.dp))
            }
            leadingIcon != null && useBareLeadingIcon -> {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(14.dp))
            }
            leadingIcon != null -> {
                PingBackIconTile(
                    icon = leadingIcon,
                    containerColor = leadingTileColor,
                )
                Spacer(Modifier.width(12.dp))
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = subtitleMaxLines,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (trailingContent != null) {
            Spacer(Modifier.width(8.dp))
            trailingContent()
        } else if (trailingText != null || showChevron) {
            Spacer(Modifier.width(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (trailingText != null) {
                    Text(
                        text = trailingText,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                    )
                }
                if (showChevron) {
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun PingBackPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    enabled: Boolean = true,
) {
    Button(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp),
        enabled = enabled,
        shape = CircleShape,
        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            disabledContainerColor = PingBackTheme.colors.surfaceSubtle,
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
        contentPadding = PaddingValues(horizontal = 20.dp),
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                modifier = Modifier.size(19.dp),
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun PingBackTonalPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    height: Dp = 46.dp,
) {
    Surface(
        modifier = modifier
            .height(height)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        shape = CircleShape,
        color = PingBackTheme.colors.highlightCardBackground,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(17.dp),
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun PingBackOutlinedPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    height: Dp = 46.dp,
) {
    Surface(
        modifier = modifier
            .height(height)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, PingBackTheme.colors.border),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(17.dp),
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun PingBackInfoBanner(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Outlined.Lock,
    onClick: (() -> Unit)? = null,
) {
    val mod = if (onClick != null) {
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    } else {
        modifier.fillMaxWidth()
    }
    Surface(
        modifier = mod,
        shape = RoundedCornerShape(14.dp),
        color = PingBackTheme.colors.surfaceSubtle,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun PingBackRootHeader(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun PingBackDetailHeader(
    parentLabel: String,
    title: String? = null,
    subtitle: String? = null,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable(role = Role.Button, onClick = onBack)
                .padding(vertical = 6.dp, horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = "Back to $parentLabel",
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = parentLabel,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (title != null) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun PingBackBrandMark(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
) {
    val isDark = PingBackTheme.colors.isDark
    val borderColor = if (isDark) Color(0x4D8094FF) else Color.Transparent
    val shape = RoundedCornerShape(size * 0.28f)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = if (isDark) {
                        listOf(Color(0xFF536CEB), Color(0xFF394AAB), Color(0xFF273482))
                    } else {
                        listOf(Color(0xFF536CEB), Color(0xFF3D50B2), Color(0xFF283585))
                    },
                ),
            )
            .then(
                if (isDark) Modifier.border(0.75.dp, borderColor, shape) else Modifier,
            )
            .semantics { contentDescription = "PingBack logo" },
        contentAlignment = Alignment.Center,
    ) {
        ComposeCanvas(modifier = Modifier.size(size)) {
            val s = this.size.minDimension / 108f

            // Faint golden-ratio echo ring etched into the badge
            drawCircle(
                color = Color.White.copy(alpha = 0.14f),
                radius = 40f * s,
                center = Offset(54f * s, 54f * s),
                style = Stroke(width = 1.6f * s),
            )

            // Outer sonar echo wave arc
            drawArc(
                color = Color(0xFFDCE4FF).copy(alpha = 0.92f),
                startAngle = -52f,
                sweepAngle = 76f,
                useCenter = false,
                topLeft = Offset(28f * s, 20.5f * s),
                size = Size(53f * s, 53f * s),
                style = Stroke(width = 6.2f * s, cap = StrokeCap.Round),
            )

            // Crisp rounded PingBack 'P' monogram (scaled boldly for small sizes)
            val pPath = Path().apply {
                moveTo(31f * s, 81f * s)
                lineTo(31f * s, 28f * s)
                lineTo(46f * s, 28f * s)
                arcTo(
                    rect = androidx.compose.ui.geometry.Rect(
                        left = 26f * s,
                        top = 28f * s,
                        right = 66f * s,
                        bottom = 66f * s,
                    ),
                    startAngleDegrees = -90f,
                    sweepAngleDegrees = 180f,
                    forceMoveTo = false,
                )
                lineTo(31f * s, 66f * s)
            }
            drawPath(
                path = pPath,
                color = Color.White,
                style = Stroke(
                    width = 11.0f * s,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )

            // Warm honey-gold beacon dot inside the P counter (the returning ping spark)
            val beaconCenter = Offset(48.5f * s, 47f * s)
            drawCircle(
                color = Color(0x45FFD166),
                radius = 10.5f * s,
                center = beaconCenter,
            )
            drawCircle(
                color = Color(0xFFFFD166),
                radius = 7.4f * s,
                center = beaconCenter,
            )
        }
    }
}

@Composable
fun PingBackPulseRing(
    isActive: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 84.dp,
) {
    val primary = MaterialTheme.colorScheme.primary
    val subtle = PingBackTheme.colors.surfaceSubtle
    val border = PingBackTheme.colors.border
    val muted = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        ComposeCanvas(modifier = Modifier.size(size)) {
            val strokeOuter = 1.dp.toPx()
            drawCircle(
                color = border,
                radius = this.size.minDimension / 2f - strokeOuter,
                style = Stroke(
                    width = strokeOuter,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 6f), 0f),
                ),
            )
            val arcInset = 9.dp.toPx()
            val arcSize = this.size.minDimension - arcInset * 2f
            drawCircle(
                color = border.copy(alpha = 0.6f),
                radius = arcSize / 2f,
                style = Stroke(width = 1.5.dp.toPx()),
            )
            drawArc(
                color = if (isActive) primary else muted,
                startAngle = -90f,
                sweepAngle = if (isActive) 105f else 55f,
                useCenter = false,
                topLeft = Offset(arcInset, arcInset),
                size = Size(arcSize, arcSize),
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
            )
            drawCircle(
                color = subtle,
                radius = arcSize / 2f - 5.dp.toPx(),
            )
        }
        Icon(
            imageVector = PingBackIcons.PulseWave,
            contentDescription = null,
            tint = if (isActive) primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(size * 0.4f),
        )
    }
}

@Composable
fun WaveformVisualizer(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 44.dp,
) {
    val activeColor = MaterialTheme.colorScheme.primary
    val inactiveColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
    val bars = remember {
        listOf(
            0.22f, 0.34f, 0.48f, 0.68f, 0.56f, 0.85f, 0.98f, 0.82f, 0.64f, 0.78f,
            0.55f, 0.42f, 0.66f, 0.88f, 0.72f, 0.48f, 0.36f, 0.58f, 0.44f, 0.32f,
            0.28f, 0.38f, 0.26f, 0.22f, 0.18f, 0.24f, 0.20f, 0.16f, 0.18f, 0.15f,
            0.14f, 0.14f, 0.12f, 0.12f, 0.10f, 0.10f, 0.10f, 0.08f, 0.08f, 0.08f,
        )
    }

    ComposeCanvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height),
    ) {
        val count = bars.size
        val step = size.width / count
        val barWidth = (step * 0.52f).coerceAtLeast(2.dp.toPx())
        val centerY = size.height / 2f
        val activeCutoff = (count * progress.coerceIn(0f, 1f)).toInt()

        bars.forEachIndexed { idx, amp ->
            val h = (size.height * amp).coerceAtLeast(3.dp.toPx())
            val x = idx * step + (step - barWidth) / 2f
            drawRoundRect(
                color = if (idx < activeCutoff) activeColor else inactiveColor,
                topLeft = Offset(x, centerY - h / 2f),
                size = Size(barWidth, h),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
            )
        }
    }
}

@Composable
fun PingBackFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = if (selected) PingBackTheme.colors.highlightCardBackground else PingBackTheme.colors.surfaceSubtle
    val fg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        modifier = modifier
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        shape = CircleShape,
        color = bg,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = fg,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            maxLines = 1,
        )
    }
}

enum class PingBackNavTab(val label: String, val route: String) {
    HOME("Home", "home"),
    APPS("Apps", "apps"),
    ACTIVITY("Activity", "activity"),
    SETTINGS("Settings", "settings"),
}

@Composable
fun PingBackBottomBar(
    currentRoute: String,
    onTabSelected: (PingBackNavTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PingBackTheme.colors
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = colors.navBarBackground,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column {
            HorizontalDivider(thickness = 1.dp, color = colors.border.copy(alpha = 0.6f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .height(68.dp)
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PingBackNavTab.entries.forEach { tab ->
                    val selected = currentRoute == tab.route
                    val icon = when (tab) {
                        PingBackNavTab.HOME -> PingBackIcons.HomeOutline
                        PingBackNavTab.APPS -> PingBackIcons.AppsGrid
                        PingBackNavTab.ACTIVITY -> PingBackIcons.PulseWave
                        PingBackNavTab.SETTINGS -> Icons.Outlined.Settings
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Tab,
                                onClick = { onTabSelected(tab) },
                            )
                            .padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(56.dp)
                                .height(30.dp)
                                .clip(CircleShape)
                                .background(
                                    if (selected) colors.navPillBackground else Color.Transparent,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = tab.label,
                                tint = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(21.dp),
                            )
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                            color = if (selected) {
                                MaterialTheme.colorScheme.onBackground
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Displays the real launcher icon for [packageName] when installed and visible
 * via PackageManager, falling back gracefully to a crisp category vector tile.
 */
@Composable
fun AppIconTile(
    packageName: String,
    category: NotificationCategory,
    modifier: Modifier = Modifier,
    size: Dp = 38.dp,
    containerColor: Color = PingBackTheme.colors.iconTileBackground,
    useRealIcon: Boolean = true,
) {
    val context = LocalContext.current
    var bitmap by remember(packageName, useRealIcon) { mutableStateOf<ImageBitmap?>(null) }

    if (useRealIcon && packageName.isNotBlank()) {
        LaunchedEffect(packageName) {
            bitmap = withContext(Dispatchers.IO) {
                try {
                    val drawable: Drawable = context.packageManager.getApplicationIcon(packageName)
                    val px = 96
                    val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(bmp)
                    drawable.setBounds(0, 0, canvas.width, canvas.height)
                    drawable.draw(canvas)
                    bmp.asImageBitmap()
                } catch (_: PackageManager.NameNotFoundException) {
                    null
                } catch (_: Throwable) {
                    null
                }
            }
        }
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(11.dp))
            .background(containerColor),
        contentAlignment = Alignment.Center,
    ) {
        val loaded = bitmap
        if (loaded != null) {
            Image(
                bitmap = loaded,
                contentDescription = null,
                modifier = Modifier
                    .size(size * 0.68f)
                    .clip(RoundedCornerShape(7.dp)),
            )
        } else {
            Icon(
                imageVector = PingBackIcons.categoryIcon(category, packageName),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(size * 0.50f),
            )
        }
    }
}

/**
 * Returns whether the user's device is configured for 24-hour time (true) or
 * 12-hour AM/PM time (false). Re-evaluates automatically whenever configuration changes.
 */
@Composable
fun rememberIs24HourFormat(): Boolean {
    val context = LocalContext.current
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    return remember(context, configuration) {
        DateFormat.is24HourFormat(context)
    }
}
