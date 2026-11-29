package moe.rukamori.archivetune.ui.ai

import android.graphics.BitmapFactory
import android.util.Base64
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import kotlin.math.abs
import kotlin.math.sin

private const val KEU_ROBOT_WEBP = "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"

@Composable
internal fun KeuRobotAvatar(size: Dp, speaking: Boolean, listening: Boolean, emotion: Int, pulse: Float) {
    val context = LocalContext.current
    val image = remember(context) {
        val bytes = Base64.decode(KEU_ROBOT_WEBP, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    }
    val transition = rememberInfiniteTransition(label = "keuRobotFace")
    val blink by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(animation = tween(95, delayMillis = 3_100)),
        label = "keuRobotBlink",
    )
    val mouth by transition.animateFloat(
        initialValue = 0.15f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(animation = tween(180)),
        label = "keuRobotMouth",
    )
    Box(Modifier.size(size)) {
        if (image != null) {
            Image(bitmap = image, contentDescription = "Avatar robô KeuMusic IA", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        }
        Canvas(Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val beaconCenter = Offset(w * 0.5f, h * 0.105f)
            if (listening) {
                drawCircle(Color(0xFFFFA43A).copy(alpha = 0.20f + 0.28f * pulse), radius = w * 0.105f, center = beaconCenter)
                drawCircle(Color(0xFFFFB34D).copy(alpha = pulse), radius = w * 0.105f, center = beaconCenter, style = Stroke(width = w * 0.018f))
            } else {
                // Dim the orange beacon while idle; it lights up only while listening.
                drawCircle(Color(0xFF281A10).copy(alpha = 0.72f), radius = w * 0.075f, center = beaconCenter)
            }
            // Cover the static smile in the supplied artwork with a programmable LED mouth.
            // Each mood has a distinct mouth shape; speech uses a lively equalizer animation.
            val mouthWidth = w * 0.31f
            val mouthHeight = h * if (speaking) (0.078f + 0.045f * mouth) else 0.075f
            val center = Offset(w * 0.5f, h * 0.724f)
            drawRoundRect(
                Color(0xFF06121A).copy(alpha = 0.96f),
                Offset(center.x - mouthWidth / 2f, center.y - mouthHeight / 2f),
                Size(mouthWidth, mouthHeight),
                androidx.compose.ui.geometry.CornerRadius(mouthHeight / 2f),
            )
            val mouthColor = when (emotion) {
                5 -> Color(0xFF74BFFF)
                6 -> Color(0xFFFF765F)
                1 -> Color(0xFF53FFD4)
                else -> Color(0xFF00D9FF)
            }
            if (speaking) {
                for (i in 0..6) {
                    val barHeight = mouthHeight * (0.22f + 0.65f * abs(sin((i + 1) * 1.2f + mouth * 5f)))
                    val x = center.x - mouthWidth * 0.38f + i * mouthWidth * 0.126f
                    drawRoundRect(mouthColor.copy(alpha = 0.85f + 0.15f * pulse), Offset(x, center.y - barHeight / 2f), Size(w * 0.018f, barHeight), androidx.compose.ui.geometry.CornerRadius(w * 0.009f))
                }
            } else {
                val expression = Path().apply {
                    when (emotion) {
                        1 -> { moveTo(center.x - mouthWidth * 0.34f, center.y); quadraticTo(center.x, center.y + mouthHeight * 0.38f, center.x + mouthWidth * 0.34f, center.y) }
                        5 -> { moveTo(center.x - mouthWidth * 0.34f, center.y + mouthHeight * 0.16f); quadraticTo(center.x, center.y - mouthHeight * 0.34f, center.x + mouthWidth * 0.34f, center.y + mouthHeight * 0.16f) }
                        6 -> { moveTo(center.x - mouthWidth * 0.34f, center.y + mouthHeight * 0.05f); lineTo(center.x + mouthWidth * 0.34f, center.y + mouthHeight * 0.05f) }
                        2 -> { moveTo(center.x - mouthWidth * 0.30f, center.y + mouthHeight * 0.02f); lineTo(center.x + mouthWidth * 0.30f, center.y - mouthHeight * 0.08f) }
                        3 -> { moveTo(center.x, center.y - mouthHeight * 0.25f); quadraticTo(center.x + mouthWidth * 0.28f, center.y, center.x, center.y + mouthHeight * 0.25f); quadraticTo(center.x - mouthWidth * 0.28f, center.y, center.x, center.y - mouthHeight * 0.25f) }
                        else -> { moveTo(center.x - mouthWidth * 0.30f, center.y); lineTo(center.x + mouthWidth * 0.30f, center.y) }
                    }
                }
                drawPath(expression, mouthColor, style = Stroke(width = w * 0.018f))
            }
            if (emotion == 6 || emotion == 5) {
                val browColor = if (emotion == 6) Color(0xFFFF765F) else Color(0xFF74BFFF)
                for (side in 0..1) {
                    val eyeCenterX = if (side == 0) w * 0.34f else w * 0.66f
                    val brow = Path().apply {
                        if (emotion == 6) {
                            if (side == 0) { moveTo(eyeCenterX - w * 0.105f, h * 0.405f); lineTo(eyeCenterX + w * 0.085f, h * 0.435f) }
                            else { moveTo(eyeCenterX - w * 0.085f, h * 0.435f); lineTo(eyeCenterX + w * 0.105f, h * 0.405f) }
                        } else {
                            moveTo(eyeCenterX - w * 0.09f, h * 0.405f); quadraticTo(eyeCenterX, h * 0.375f, eyeCenterX + w * 0.09f, h * 0.405f)
                        }
                    }
                    drawPath(brow, browColor, style = Stroke(width = w * 0.018f))
                }
            }
            // Brief eyelid sweep creates a natural blink without replacing the supplied artwork.
            for (side in 0..1) {
                val eyeLeft = if (side == 0) w * 0.245f else w * 0.565f
                drawRoundRect(
                    Color(0xFF030A11).copy(alpha = blink),
                    Offset(eyeLeft, h * 0.445f),
                    Size(w * 0.19f, h * 0.105f),
                    androidx.compose.ui.geometry.CornerRadius(w * 0.055f),
                )
            }
            val eyeTint = when (emotion) {
                1 -> Color(0xFF53FFD4)
                2 -> Color(0xFFB58BFF)
                3 -> Color(0xFFFFC15C)
                5 -> Color(0xFF74BFFF)
                6 -> Color(0xFFFF765F)
                else -> Color(0xFF00D9FF)
            }
            drawCircle(eyeTint.copy(alpha = 0.16f * pulse), w * 0.10f, Offset(w * 0.34f, h * 0.50f))
            drawCircle(eyeTint.copy(alpha = 0.16f * pulse), w * 0.10f, Offset(w * 0.66f, h * 0.50f))
        }
    }
}
