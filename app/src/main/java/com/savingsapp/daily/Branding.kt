package com.savingsapp.daily

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

val EmeraldPrimary = Color(0xFF0A6B4D)
val EmeraldDark = Color(0xFF052E22)
val GoldAccent = Color(0xFFE5B324)
val MintSurface = Color(0xFFF2F8F5)
val MintContainer = Color(0xFFD9EFE5)

private val WealthColorScheme = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = Color.White,
    primaryContainer = MintContainer,
    onPrimaryContainer = EmeraldDark,
    secondary = GoldAccent,
    onSecondary = Color.White,
    background = MintSurface,
    surface = Color.White,
    onSurface = Color(0xFF0E241D),
    onSurfaceVariant = Color(0xFF4F6B62)
)

@Composable
fun DailySavingsTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = WealthColorScheme, content = content)
}

@Composable
fun AnimatedVaultLogo(size: Dp = 68.dp) {
    val infinite = rememberInfiniteTransition(label = "kineticLogo")

    val orbitAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(5500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orbit"
    )
    val counterOrbit by infinite.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(8000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "counterOrbit"
    )
    val pulse by infinite.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val c = Offset(w / 2f, h / 2f)

        // Deep Emerald Radial Core
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF0E7C5B), Color(0xFF04241B)),
                center = c,
                radius = w * 0.50f
            ),
            radius = w * 0.48f,
            center = c
        )

        // Rotating Golden Orbital Arc
        rotate(degrees = orbitAngle, pivot = c) {
            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(Color.Transparent, Color(0xFFF4C430), Color(0xFFFFF3B0), Color.Transparent)
                ),
                startAngle = 0f,
                sweepAngle = 210f,
                useCenter = false,
                topLeft = Offset(w * 0.08f, h * 0.08f),
                size = Size(w * 0.84f, h * 0.84f),
                style = Stroke(width = w * 0.055f, cap = StrokeCap.Round)
            )
        }

        // Counter-rotating Mint Halo Arc
        rotate(degrees = counterOrbit, pivot = c) {
            drawArc(
                color = Color(0xFF6EE7B7).copy(alpha = 0.65f),
                startAngle = 40f,
                sweepAngle = 110f,
                useCenter = false,
                topLeft = Offset(w * 0.16f, h * 0.16f),
                size = Size(w * 0.68f, h * 0.68f),
                style = Stroke(width = w * 0.03f, cap = StrokeCap.Round)
            )
        }

        // Breathing Geometric Prism Crest (Outer Mint Diamond)
        val rOut = w * 0.25f * pulse
        val outerPrism = Path().apply {
            moveTo(c.x, c.y - rOut * 1.15f)
            lineTo(c.x + rOut * 0.92f, c.y)
            lineTo(c.x, c.y + rOut * 1.15f)
            lineTo(c.x - rOut * 0.92f, c.y)
            close()
        }
        drawPath(
            outerPrism,
            brush = Brush.linearGradient(listOf(Color(0xFF34D399), Color(0xFF059669)))
        )

        // Inner Gold Facet
        val rMid = w * 0.16f * pulse
        val goldFacet = Path().apply {
            moveTo(c.x, c.y - rMid * 1.15f)
            lineTo(c.x + rMid * 0.88f, c.y)
            lineTo(c.x, c.y + rMid * 1.15f)
            lineTo(c.x - rMid * 0.88f, c.y)
            close()
        }
        drawPath(
            goldFacet,
            brush = Brush.linearGradient(listOf(Color(0xFFFFE066), Color(0xFFD99B00)))
        )

        // Glowing White Center Spark
        val rCore = w * 0.075f * pulse
        val coreSpark = Path().apply {
            moveTo(c.x, c.y - rCore * 1.2f)
            lineTo(c.x + rCore * 0.85f, c.y)
            lineTo(c.x, c.y + rCore * 1.2f)
            lineTo(c.x - rCore * 0.85f, c.y)
            close()
        }
        drawPath(coreSpark, color = Color.White)
    }
}
