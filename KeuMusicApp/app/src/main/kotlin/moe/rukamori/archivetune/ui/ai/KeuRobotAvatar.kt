package moe.rukamori.archivetune.ui.ai

import android.graphics.BitmapFactory
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp


@Composable
internal fun KeuRobotAvatar(size: Dp, speaking: Boolean, muted: Boolean, listening: Boolean, emotion: Int, pulse: Float) {
    val context = LocalContext.current
    val image = remember(context) {
        context.assets.open("keu_robot_approved.webp").use { stream ->
            BitmapFactory.decodeStream(stream)?.asImageBitmap()
        }
    }
    val transition = rememberInfiniteTransition(label = "keuRobotMotion")
    val bob by transition.animateFloat(
        initialValue = -3.5f,
        targetValue = 3.5f,
        animationSpec = infiniteRepeatable(animation = tween(1_800), repeatMode = androidx.compose.animation.core.RepeatMode.Reverse),
        label = "keuRobotBob",
    )
    val tilt by transition.animateFloat(
        initialValue = -1.1f,
        targetValue = 1.1f,
        animationSpec = infiniteRepeatable(animation = tween(2_400), repeatMode = androidx.compose.animation.core.RepeatMode.Reverse),
        label = "keuRobotTilt",
    )
    Box(
        Modifier.size(size).graphicsLayer {
            translationY = bob
            rotationZ = tilt
            val breath = 1f + (pulse - 0.5f) * 0.012f
            scaleX = breath
            scaleY = breath
        },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val glowAlpha = 0.12f + pulse * 0.24f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF00D9FF).copy(alpha = glowAlpha), Color.Transparent),
                    center = center,
                    radius = size.minDimension * 0.49f,
                ),
                radius = size.minDimension * 0.49f,
                center = center,
            )
            drawCircle(
                color = Color(0xFF55E9FF).copy(alpha = 0.20f + pulse * 0.30f),
                radius = size.minDimension * 0.465f,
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
