package moe.rukamori.archivetune.ui.ai

import android.graphics.BitmapFactory
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp

@Composable
internal fun KeuRobotAvatar(size: Dp, speaking: Boolean, muted: Boolean, listening: Boolean, emotion: Int, pulse: Float) {
    val context = LocalContext.current
    // A missing or damaged optional artwork must never crash the whole app.
    val image = remember(context) {
        runCatching {
            context.assets.open("keu_robot_approved.webp").use { stream ->
                BitmapFactory.decodeStream(stream)?.asImageBitmap()
            }
        }.getOrNull()
    }
    val transition = rememberInfiniteTransition(label = "keuRobotMotion")
    val bob by transition.animateFloat(
        initialValue = -13f,
        targetValue = 13f,
        animationSpec = infiniteRepeatable(animation = tween(1_450), repeatMode = RepeatMode.Reverse),
        label = "keuRobotBob",
    )
    val tilt by transition.animateFloat(
        initialValue = -3.8f,
        targetValue = 3.8f,
        animationSpec = infiniteRepeatable(animation = tween(1_900), repeatMode = RepeatMode.Reverse),
        label = "keuRobotTilt",
    )
    val breathing by transition.animateFloat(
        initialValue = 0.975f,
        targetValue = 1.025f,
        animationSpec = infiniteRepeatable(animation = tween(1_600), repeatMode = RepeatMode.Reverse),
        label = "keuRobotBreathing",
    )
    Box(
        Modifier.size(size).graphicsLayer {
            translationY = bob
            rotationZ = tilt
            scaleX = breathing
            scaleY = breathing
        },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val radius = minOf(this.size.width, this.size.height) * 0.49f
            val glowAlpha = 0.12f + pulse.coerceIn(0f, 1f) * 0.24f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF00D9FF).copy(alpha = glowAlpha), Color.Transparent),
                    center = center,
                    radius = radius,
                ),
                radius = radius,
                center = center,
            )
            drawCircle(
                color = Color(0xFF55E9FF).copy(alpha = 0.20f + pulse.coerceIn(0f, 1f) * 0.30f),
                radius = radius * 0.95f,
                center = center,
                style = Stroke(width = 1.2f),
            )
        }
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = "Robô original KeuMusic IA",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
            )
        }
    }
}
