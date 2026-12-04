package com.hencalo.ui.theme

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape

@Composable
fun NeuCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    elevation: Dp = 6.dp,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val baseMod = modifier
        .neuRaised(cornerRadius = cornerRadius, elevation = elevation)
        .clip(RoundedCornerShape(cornerRadius))
        .let { m ->
            if (onClick != null) m.clickable(onClick = onClick) else m
        }
        .padding(contentPadding)
    Box(modifier = baseMod, content = content)
}

@Composable
fun NeuButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    accent: Boolean = false,
    enabled: Boolean = true,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val surfaceColor = when {
        !enabled -> NeuColors.SurfaceInset
        accent -> NeuColors.Emerald
        else -> NeuColors.Surface
    }
    val contentColor = when {
        !enabled -> NeuColors.TextMuted
        accent -> Color.White
        else -> NeuColors.TextPrimary
    }

    val shapeMod = if (isPressed || !enabled) {
        Modifier.neuInset(
            cornerRadius = 18.dp,
            depth = 3.dp,
            surfaceColor = if (accent && enabled) NeuColors.EmeraldDark else surfaceColor,
        )
    } else {
        Modifier.neuRaised(
            cornerRadius = 18.dp,
            elevation = 5.dp,
            blurRadius = 10.dp,
            surfaceColor = surfaceColor,
            lightShadowColor = if (accent) Color(0x886EE7B7) else NeuColors.ShadowLight,
            darkShadowColor = if (accent) Color(0x66047857) else NeuColors.ShadowDark,
        )
    }

    Row(
        modifier = modifier
            .then(shapeMod)
            .clip(RoundedCornerShape(18.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            )
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(19.dp),
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            color = contentColor,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
        )
    }
}

@Composable
fun NeuIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 46.dp,
    tint: Color = NeuColors.TextPrimary,
    accent: Boolean = false,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val corner = size / 2

    val bgMod = if (isPressed) {
        Modifier.neuInset(
            cornerRadius = corner,
            depth = 3.dp,
            surfaceColor = if (accent) NeuColors.EmeraldDark else NeuColors.SurfaceInset,
        )
    } else {
        Modifier.neuRaised(
            cornerRadius = corner,
            elevation = 5.dp,
            blurRadius = 10.dp,
            surfaceColor = if (accent) NeuColors.Emerald else NeuColors.Surface,
            lightShadowColor = if (accent) Color(0x886EE7B7) else NeuColors.ShadowLight,
            darkShadowColor = if (accent) Color(0x66047857) else NeuColors.ShadowDark,
        )
    }

    Box(
        modifier = modifier
            .size(size)
            .then(bgMod)
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (accent) Color.White else tint,
            modifier = Modifier.size(size * 0.48f),
        )
    }
}

@Composable
fun NeuChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = NeuColors.Emerald,
) {
    val shapeMod = if (selected) {
        Modifier.neuInset(cornerRadius = 14.dp, depth = 3.dp, blurRadius = 6.dp)
    } else {
        Modifier.neuRaised(cornerRadius = 14.dp, elevation = 4.dp, blurRadius = 8.dp)
    }

    Box(
        modifier = modifier
            .then(shapeMod)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) accentColor else NeuColors.TextSecondary,
            ),
        )
    }
}

@Composable
fun NeuTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    suffix: String? = null,
    singleLine: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .neuInset(cornerRadius = 16.dp, depth = 4.dp, blurRadius = 7.dp)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = NeuColors.TextMuted,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(10.dp))
        }
        Box(modifier = Modifier.weight(1f)) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodyMedium.copy(color = NeuColors.TextMuted),
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = singleLine,
                keyboardOptions = keyboardOptions,
                visualTransformation = visualTransformation,
                cursorBrush = SolidColor(NeuColors.Emerald),
                textStyle = TextStyle(
                    color = NeuColors.TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (suffix != null) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = suffix,
                style = MaterialTheme.typography.labelMedium.copy(color = NeuColors.TextMuted),
            )
        }
    }
}

@Composable
fun NeuMacroBar(
    label: String,
    currentGrams: Double,
    targetGrams: Int,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val rawProgress = if (targetGrams > 0) (currentGrams / targetGrams).toFloat().coerceIn(0f, 1f) else 0f
    val animatedProgress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = tween(durationMillis = 550),
        label = "macroProgress",
    )

    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    color = NeuColors.TextPrimary,
                    fontWeight = FontWeight.Bold,
                ),
            )
            Text(
                text = "${currentGrams.toInt()} / ${targetGrams}g",
                style = MaterialTheme.typography.bodySmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    color = NeuColors.TextSecondary,
                ),
            )
        }
        Spacer(Modifier.height(7.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .neuInset(cornerRadius = 8.dp, depth = 2.dp, blurRadius = 4.dp),
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .padding(1.5.dp),
            ) {
                val fillWidth = size.width * animatedProgress
                if (fillWidth > 0f) {
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(accentColor.copy(alpha = 0.78f), accentColor),
                        ),
                        size = Size(fillWidth.coerceAtLeast(size.height), size.height),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2, size.height / 2),
                    )
                }
            }
        }
    }
}

/**
 * Sculpted Neumorphic Calorie Progress Ring with soft outer disc, inset track,
 * animated gradient arc, and center Remaining Calories readout.
 */
@Composable
fun NeuCalorieRing(
    consumedKcal: Int,
    targetKcal: Int,
    burnedKcal: Int,
    modifier: Modifier = Modifier,
    ringSize: Dp = 196.dp,
) {
    val effectiveGoal = (targetKcal + burnedKcal).coerceAtLeast(1)
    val remaining = effectiveGoal - consumedKcal
    val isOver = remaining < 0
    val rawProgress = (consumedKcal.toFloat() / effectiveGoal.toFloat()).coerceIn(0f, 1f)
    val sweepAngle by animateFloatAsState(
        targetValue = rawProgress * 360f,
        animationSpec = tween(durationMillis = 700),
        label = "calorieSweep",
    )

    val arcColors = if (isOver) {
        listOf(NeuColors.Warning, NeuColors.Danger)
    } else {
        listOf(Color(0xFF34D399), NeuColors.Emerald, NeuColors.EmeraldDark)
    }

    Box(
        modifier = modifier
            .size(ringSize)
            .neuRaised(cornerRadius = ringSize / 2, elevation = 8.dp, blurRadius = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(ringSize - 26.dp)) {
            val strokePx = 14.dp.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(size.width - strokePx, size.height - strokePx)

            // Recessed track groove
            drawArc(
                color = NeuColors.ShadowDark.copy(alpha = 0.48f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )

            if (sweepAngle > 0.5f) {
                drawArc(
                    brush = Brush.sweepGradient(arcColors),
                    startAngle = -90f,
                    sweepAngle = sweepAngle,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
            }
        }

        // Inner sculpted floating disc
        Column(
            modifier = Modifier
                .size(ringSize - 68.dp)
                .neuRaised(cornerRadius = (ringSize - 68.dp) / 2, elevation = 4.dp, blurRadius = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = if (isOver) "Vượt mức" else "Còn lại",
                style = MaterialTheme.typography.labelMedium.copy(
                    color = if (isOver) NeuColors.Danger else NeuColors.TextMuted,
                ),
            )
            Text(
                text = "${kotlin.math.abs(remaining)}",
                style = MaterialTheme.typography.displaySmall.copy(
                    color = if (isOver) NeuColors.Danger else NeuColors.TextPrimary,
                ),
            )
            Text(
                text = "kcal",
                style = MaterialTheme.typography.bodySmall.copy(
                    color = NeuColors.EmeraldDark,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
        }
    }
}
