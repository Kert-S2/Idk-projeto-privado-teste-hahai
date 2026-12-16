package com.vault.app

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.sin

val AERO_COLORS: List<Pair<Color, Color>> = listOf(
    Pair(Color(0xFF7FDBFF), Color(0xFF1E9AE0)),
    Pair(Color(0xFF9BE89E), Color(0xFF2E9E3E)),
    Pair(Color(0xFF8FF0E6), Color(0xFF0FA3A3)),
    Pair(Color(0xFFFFD08A), Color(0xFFF08A1C)),
    Pair(Color(0xFFFFB3D1), Color(0xFFE0408A)),
    Pair(Color(0xFFD2B0FF), Color(0xFF7B3FD6)),
    Pair(Color(0xFFFF9E9E), Color(0xFFD32F2F)),
    Pair(Color(0xFFD0DCE6), Color(0xFF6F8798))
)

object V {
    val Navy = Color(0xFF0B3A5B)
    val NavySoft = Color(0xFF3F6C8C)
    val Blue = Color(0xFF0277BD)
    val Aqua = Color(0xFF29B6F6)
    val GreenA = Color(0xFF7BE07F)
    val GreenB = Color(0xFF2E9E3E)
    val Danger = Color(0xFFC62828)
}

@Composable
fun VaultTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = V.Blue,
            onPrimary = Color.White,
            secondary = V.GreenB,
            background = Color(0xFFD6F1FF),
            onBackground = V.Navy,
            surface = Color(0xFFF2FAFF),
            onSurface = V.Navy,
            surfaceVariant = Color(0xFFE3F4FF),
            onSurfaceVariant = V.NavySoft,
            secondaryContainer = Color(0xFFBFE9FF),
            onSecondaryContainer = V.Navy,
            outline = Color(0x8829B6F6),
            surfaceContainerLowest = Color(0xFFFFFFFF),
            surfaceContainerLow = Color(0xFFF2FAFF),
            surfaceContainer = Color(0xFFEAF7FF),
            surfaceContainerHigh = Color(0xFFF2FAFF),
            surfaceContainerHighest = Color(0xFFE3F4FF)
        ),
        content = content
    )
}

fun Modifier.glass(radius: Dp = 18.dp): Modifier {
    val shape = RoundedCornerShape(radius)
    return this
        .shadow(6.dp, shape, ambientColor = Color(0x3329B6F6), spotColor = Color(0x660277BD))
        .background(Brush.verticalGradient(listOf(Color(0xF5FFFFFF), Color(0xC2E4F6FF))), shape)
        .border(1.dp, Brush.verticalGradient(listOf(Color.White, Color(0x7729B6F6))), shape)
}

@Composable
fun BubbleIcon(icon: ImageVector, dia: Dp = 40.dp, colorIdx: Int = 0) {
    val pal = AERO_COLORS[((colorIdx % AERO_COLORS.size) + AERO_COLORS.size) % AERO_COLORS.size]
    Box(
        Modifier
            .size(dia)
            .shadow(3.dp, CircleShape)
            .clip(CircleShape)
            .background(Brush.verticalGradient(listOf(pal.first, pal.second)))
            .border(1.dp, Color(0xCCFFFFFF), CircleShape)
            .drawWithContent {
                drawContent()
                drawOval(
                    brush = Brush.verticalGradient(
                        listOf(Color(0xAAFFFFFF), Color(0x00FFFFFF)),
                        endY = size.height / 2f
                    ),
                    topLeft = Offset(size.width * 0.12f, size.height * 0.05f),
                    size = Size(size.width * 0.76f, size.height * 0.45f)
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(dia * 0.55f))
    }
}

@Composable
fun GlossButton(
    text: String,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier
            .shadow(5.dp, shape)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(V.GreenA, V.GreenB)))
            .border(1.dp, Color(0xCCFFFFFF), shape)
            .clickable(onClick = onClick)
            .drawWithContent {
                drawContent()
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        listOf(Color(0x99FFFFFF), Color(0x08FFFFFF)),
                        endY = size.height / 2f
                    ),
                    size = Size(size.width, size.height / 2f),
                    cornerRadius = CornerRadius(size.height / 2f)
                )
            }
            .padding(horizontal = 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text(text, color = Color.White, fontWeight = FontWeight.Bold)
        }
    }
}

private val BUB = listOf(
    floatArrayOf(0.12f, 0.10f, 0.10f, 1.0f),
    floatArrayOf(0.85f, 0.18f, 0.14f, 0.7f),
    floatArrayOf(0.30f, 0.42f, 0.07f, 1.3f),
    floatArrayOf(0.90f, 0.55f, 0.09f, 0.9f),
    floatArrayOf(0.15f, 0.72f, 0.13f, 0.8f),
    floatArrayOf(0.70f, 0.88f, 0.11f, 1.1f)
)

@Composable
fun AeroBackground(content: @Composable BoxScope.() -> Unit) {
    val t = rememberInfiniteTransition(label = "bolhas")
    val p by t.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(16000, easing = LinearEasing), RepeatMode.Reverse),
        label = "p"
    )
    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF4FB8F0), Color(0xFFBDE8FB), Color(0xFFD9F7DE))
                )
            )
    ) {
        Canvas(Modifier.fillMaxSize()) {
            for (b in BUB) {
                val cx = size.width * b[0]
                val cy = size.height * (b[1] + 0.03f * sin(p * 6.28f * b[3] + b[0] * 10f))
                val r = size.width * b[2]
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(Color(0x00FFFFFF), Color(0x40FFFFFF)),
                        center = Offset(cx, cy),
                        radius = r
                    ),
                    radius = r,
                    center = Offset(cx, cy)
                )
                drawCircle(Color(0x66FFFFFF), radius = r, center = Offset(cx, cy), style = Stroke(2f))
                drawCircle(Color(0x66FFFFFF), radius = r * 0.18f, center = Offset(cx - r * 0.4f, cy - r * 0.45f))
            }
        }
        content()
    }
}
