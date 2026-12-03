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
            // The approved robot artwork stays untouched and transparent. Only a soft
            // light bloom is drawn behind it; no circular HUD/ring is added around it.
            val activityBoost = when {
                muted -> 0.04f
                speaking -> 0.34f
                listening -> 0.27f
                else -> 0.16f
            }
            val emotionBoost = if (emotion == 1 || emotion == 3) 0.06f else 0f
            val glowAlpha = (0.06f + pulse.coerceIn(0f, 1f) * activityBoost + emotionBoost)
                .coerceIn(0.04f, 0.48f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF00D9FF).copy(alpha = glowAlpha), Color.Transparent),
                    center = center,
                    radius = radius,
                ),
                radius = radius,
                center = center,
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
