package com.hencalo.ui.theme

import android.graphics.BlurMaskFilter
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Draws a raised (convex) Neumorphism surface with dual soft blurred shadows:
 * top-left bright highlight and bottom-right cool slate shadow, plus a crisp rim border.
 */
fun Modifier.neuRaised(
    cornerRadius: Dp = 20.dp,
    elevation: Dp = 5.dp,
    blurRadius: Dp = 11.dp,
    surfaceColor: Color = NeuColors.Surface,
    lightShadowColor: Color = NeuColors.ShadowLight,
    darkShadowColor: Color = NeuColors.ShadowDark,
): Modifier = this.drawBehind {
    val radiusPx = cornerRadius.toPx()
    val offsetPx = elevation.toPx()
    val blurPx = blurRadius.toPx().coerceAtLeast(1f)

    drawIntoCanvas { canvas ->
        val darkPaint = Paint().apply {
            asFrameworkPaint().apply {
                isAntiAlias = true
                color = darkShadowColor.toArgb()
                maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
            }
        }
        val lightPaint = Paint().apply {
            asFrameworkPaint().apply {
                isAntiAlias = true
                color = lightShadowColor.toArgb()
                maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
            }
        }

        // Bottom-right dark soft shadow
        canvas.drawRoundRect(
            left = offsetPx,
            top = offsetPx,
            right = size.width + offsetPx,
            bottom = size.height + offsetPx,
            radiusX = radiusPx,
            radiusY = radiusPx,
            paint = darkPaint,
        )

        // Top-left bright soft highlight
        canvas.drawRoundRect(
            left = -offsetPx,
            top = -offsetPx,
            right = size.width - offsetPx,
            bottom = size.height - offsetPx,
            radiusX = radiusPx,
            radiusY = radiusPx,
            paint = lightPaint,
        )
    }

    // Surface body
    drawRoundRect(
        color = surfaceColor,
        cornerRadius = CornerRadius(radiusPx, radiusPx),
    )

    // Subtle sculpted rim highlight (top-left bright -> bottom-right soft shadow)
    drawRoundRect(
        brush = Brush.linearGradient(
            colors = listOf(NeuColors.BorderHighlight, Color.Transparent, NeuColors.BorderShadow),
            start = Offset.Zero,
            end = Offset(size.width, size.height),
        ),
        cornerRadius = CornerRadius(radiusPx, radiusPx),
        style = Stroke(width = 1.dp.toPx()),
    )
}

/**
 * Draws a recessed (concave / inset) Neumorphism surface for text fields,
 * progress tracks, and active pressed controls.
 */
fun Modifier.neuInset(
    cornerRadius: Dp = 16.dp,
    depth: Dp = 3.dp,
    blurRadius: Dp = 7.dp,
    surfaceColor: Color = NeuColors.SurfaceInset,
    darkShadowColor: Color = NeuColors.ShadowDarkStrong,
    lightShadowColor: Color = NeuColors.ShadowLight,
): Modifier = this.drawWithContent {
    val radiusPx = cornerRadius.toPx()
    val depthPx = depth.toPx()
    val blurPx = blurRadius.toPx().coerceAtLeast(1f)
    val strokePx = (depthPx * 1.4f).coerceAtLeast(4f)

    // Base recessed fill
    drawRoundRect(
        color = surfaceColor,
        cornerRadius = CornerRadius(radiusPx, radiusPx),
    )

    // Clipped inner shadows
    val clipShape = Path().apply {
        addRoundRect(
            RoundRect(
                rect = Rect(0f, 0f, size.width, size.height),
                cornerRadius = CornerRadius(radiusPx, radiusPx),
            )
        )
    }

    clipPath(clipShape) {
        drawIntoCanvas { canvas ->
            val darkInnerPaint = Paint().apply {
                asFrameworkPaint().apply {
                    isAntiAlias = true
                    style = android.graphics.Paint.Style.STROKE
                    strokeWidth = strokePx
                    color = darkShadowColor.toArgb()
                    maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
                }
            }
            val lightInnerPaint = Paint().apply {
                asFrameworkPaint().apply {
                    isAntiAlias = true
                    style = android.graphics.Paint.Style.STROKE
                    strokeWidth = strokePx
                    color = lightShadowColor.toArgb()
                    maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
                }
            }

            // Top-left recessed dark inner shadow
            canvas.drawRoundRect(
                left = -depthPx * 0.5f,
                top = -depthPx * 0.5f,
                right = size.width + depthPx * 1.6f,
                bottom = size.height + depthPx * 1.6f,
                radiusX = radiusPx,
                radiusY = radiusPx,
                paint = darkInnerPaint,
            )

            // Bottom-right bright inner highlight
            canvas.drawRoundRect(
                left = -depthPx * 1.6f,
                top = -depthPx * 1.6f,
                right = size.width + depthPx * 0.5f,
                bottom = size.height + depthPx * 0.5f,
                radiusX = radiusPx,
                radiusY = radiusPx,
                paint = lightInnerPaint,
            )
        }
    }

    drawContent()
}
