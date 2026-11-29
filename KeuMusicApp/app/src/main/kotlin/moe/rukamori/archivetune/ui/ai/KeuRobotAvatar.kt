package moe.rukamori.archivetune.ui.ai

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.sin

private const val KEU_ROBOT_WEBP = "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";
 
@Composable
internal fun KeuRobotAvatar(size: Dp, speaking: Boolean, listening: Boolean, emotion: Int, pulse: Float) {
    val context = LocalContext.current
    val image = remember(context) {
        val bytes = Base64.decode(KEU_ROBOT_WEBP, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    }
    val phase = androidx.compose.runtime.rememberInfiniteTransition(label = "keuRobotFace")
    val mouth by phase.animateFloat(
        initialValue = 0.15f,
        targetValue = 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(180),
        ),
        label = "keuRobotMouth",
    )
    Box(modifier = Modifier.size(size)) {
        if (image != null) {
            Image(bitmap = image, contentDescription = "Avatar robô KeuMusic IA", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        }
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val alpha = if (listening) pulse else 0.35f + 0.25f * pulse
            // Orange antenna beacon pulses only while the microphone is listening.
            drawCircle(Color(0xFFFFA43A).copy(alpha = if (listening) alpha else 0.18f), radius = w * (if (listening) 0.105f else 0.075f), center = Offset(w * 0.5f, h * 0.105f), style = Stroke(width = w * 0.018f))
            if (speaking) {
                // Overlay the printed smile with a small dark aperture and animated cyan LED bars.
                val mouthWidth = w * 0.30f
                val mouthHeight = h * (0.065f + 0.045f * mouth)
                val mouthCenter = Offset(w * 0.5f, h * 0.724f)
                drawRoundRect(Color(0xFF06121A), topLeft = Offset(mouthCenter.x - mouthWidth / 2f, mouthCenter.y - mouthHeight / 2f), size = Size(mouthWidth, mouthHeight), cornerRadius = androidx.compose.ui.geometry.CornerRadius(mouthHeight / 2f))
                for (i in 0..6) {
                    val barHeight = mouthHeight * (0.22f + 0.65f * kotlin.math.abs(sin((i + 1) * 1.2f + mouth * 5f)))
                    val x = mouthCenter.x - mouthWidth * 0.38f + i * mouthWidth * 0.126f
                    drawRoundRect(Color(0xFF00D9FF).copy(alpha = 0.85f + 0.15f * pulse), topLeft = Offset(x, mouthCenter.y - barHeight / 2f), size = Size(w * 0.018f, barHeight), cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.009f))
                }
            }
            // Eye visor glow changes subtly with the selected emotional state.
            val eyeTint = when (emotion) {
                1 -> Color(0xFF53FFD4)
                2 -> Color(0xFFB58BFF)
                3 -> Color(0xFFFFC15C)
                else -> Color(0xFF00D9FF)
            }
            drawCircle(eyeTint.copy(alpha = 0.16f * pulse), radius = w * 0.10f, center = Offset(w * 0.34f, h * 0.50f))
            drawCircle(eyeTint.copy(alpha = 0.16f * pulse), radius = w * 0.10f, center = Offset(w * 0.66f, h * 0.50f))
        }
    }
}
