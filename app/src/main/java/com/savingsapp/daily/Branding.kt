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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

val EmeraldPrimary = Color(0xFF0B6E4F)
val EmeraldDark = Color(0xFF073B2B)
val GoldAccent = Color(0xFFD4A017)
val MintSurface = Color(0xFFF3FAF7)
val MintContainer = Color(0xFFDDF3EA)

private val WealthColorScheme = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = Color.White,
    primaryContainer = MintContainer,
    onPrimaryContainer = EmeraldDark,
    secondary = GoldAccent,
    onSecondary = Color.White,
    background = MintSurface,
    surface = Color.White,
    onSurface = Color(0xFF102A22),
    onSurfaceVariant = Color(0xFF4A665D)
)

@Composable
fun DailySavingsTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = WealthColorScheme, content = content)
}

@Composable
fun AnimatedVaultLogo(size: Dp = 68.dp) {
    val infiniteTransition = rememberInfiniteTransition(label = "logoAnim")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val lift = pulse * (h * 0.045f)

        // Outer Emerald Badge
        drawCircle(color = EmeraldDark, radius = w * 0.48f, center = Offset(w / 2f, h / 2f))
        drawCircle(
            color = EmeraldPrimary.copy(alpha = 0.45f + pulse * 0.25f),
            radius = w * 0.42f,
            center = Offset(w / 2f, h / 2f)
        )

        // Bottom Keystone (Mint)
        val bottom = Path().apply {
            moveTo(w * 0.30f, h * 0.66f)
            lineTo(w * 0.50f, h * 0.75f)
            lineTo(w * 0.70f, h * 0.66f)
            lineTo(w * 0.70f, h * 0.74f)
            lineTo(w * 0.50f, h * 0.83f)
            lineTo(w * 0.30f, h * 0.74f)
            close()
        }
        drawPath(bottom, color = Color(0xFFA7F3D0))

        // Middle Keystone (White)
        val mid = Path().apply {
            moveTo(w * 0.26f, h * 0.49f - lift * 0.5f)
            lineTo(w * 0.50f, h * 0.60f - lift * 0.5f)
            lineTo(w * 0.74f, h * 0.49f - lift * 0.5f)
            lineTo(w * 0.74f, h * 0.58f - lift * 0.5f)
            lineTo(w * 0.50f, h * 0.69f - lift * 0.5f)
            lineTo(w * 0.26f, h * 0.58f - lift * 0.5f)
            close()
        }
        drawPath(mid, color = Color.White)

        // Top Crown Diamond (Warm Gold - subtly floating)
        val top = Path().apply {
            moveTo(w * 0.50f, h * 0.20f - lift)
            lineTo(w * 0.73f, h * 0.38f - lift)
            lineTo(w * 0.50f, h * 0.48f - lift)
            lineTo(w * 0.27f, h * 0.38f - lift)
            close()
        }
        drawPath(top, color = Color(0xFFF4C430))
    }
}
