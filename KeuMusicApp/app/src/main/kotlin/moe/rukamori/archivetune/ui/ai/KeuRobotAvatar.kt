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

private const val KEU_ROBOT_WEBP = "UklGRmwHAABXRUJQVlA4WAoAAAAQAAAAXwAAXwAAQUxQSBQEAAABoEVtmyFJ+v4/orG2bdu2bdu2bdu2bdu2vTOztrsi4v8uqnsnKyKWVxExAfhXWZx3zmu9FP2rVEqhSx167vkHzwJIlRQzPMX2cOawkAoppvqSMYQQjHf3qFTIPcoW262Pe8BXx2F+Rvaf0vu9IrXx2MvCAMY0PbQ+R3AgGheCq892f8IYpobWRjGjxQFies2L1AaK69jXj7W4MRzqI2O8xAHPgaLCglEv7TNa+nwXiNQICtzKmLgCHCrd3XUNQ+LS3V11EgGualsM0OqIiALTLfYEY+Ih808IURWRKojz3gkAjHpf4IA/n4V+1XmnRalX9Nsz2qRTHUJL1maJXHv6KcceXtAuXktRB2DkuTY/8aZnPvj618hoHNASre+HQa/ec94ui48LwEkJ4oAJtr1lCBs2DvzDgzuND7j8FJjy7B9IWgwxJjMbCppZSjGERPK7k8eDy03RddDPZIzGjluM5OfrQSUrxTgPk8GYqQXyaKhkpBjrNbaMGafI0+HyEe16hC3mbS3uBJeNwz5sMfcUf5tSNBPFON+nlB0DL4XLxGNXRuZv9vP40DwEj1gJjNwQPgvBWD/QSgh2eiYO89BYYuS90ExWZywi8WXk6bFFMW97SB47MRTyQU8uuxfzYW/nxDvX4/Yp5uPhnXdeOtL/LsV8iE6LDLfXpVdcdclLtCKMv1x/5WXnHzQ6pDHFFazh412NKaZnaE/lxBBCH5eCa8hjZwYWbSQZ7GT4hhyuLK3fyMcgzYjgBaYKGAcND2kGIwyhVeH3iaGNKCb8tRI2U2PTxCrQOD9cQzOyDokLNzZT9aaJdTDO29hEv1XBaDNCGxGM/GUlfp+0MfcmUxW+HBnSCBR3MlYg8XlBwx5HWahAsPPhG3JYhJGklcZVG4P6FxhZeuS7w4o05TDHhyz/w/mgaFww4uyzzTb9+YxFJH40+yyzzTICBB1UtO/DUMiraFd0VFS7da9iXlF1Kui4x07FPIc8PbZkLCLycUgWDusUcw80kyWYCrkSLgvF9IlWQuCx8FkIRhjCVELkhplAcbvFAox9U0Dz8NiUJUR7RBR5iow4yFIBXAs+E3hswZBd5BNOkas4vZutzFL6bUa4bKAy1ttsWU6RXA8OGSsmfIYMlkuK/GMjOGStGO7EFhlDTNYRSzEEkk/PDYfMFZjl/K+Ypz2xsYdD9uKAMVc79pbnBnfkx/efvmLHmQAoSlSH9iWYGgvcrQftTlCoON+NRVIH0tbocl5RtMN8DKkh+4NbiEfpIr03kjEmGxqLgXx9bJHiIHB7DCLJGELsP4RoJH87d3QI6jjKJjcO4tD+9MT+UwGCOjoAI8y89sHn3/zwE888+chtFx+z1cLjAnCCWopTDL14RVVFvXdO2tV57xT/mwVWUDggMgMAAHAVAJ0BKmAAYAA/OY66VK8qpaMquqz54CcJQBobv1VQRrbICTptan3k/a5ZRcRpsMHoipPkWw7krt2DChfIycULMjDG6QnXCzLTxrvocvlpNvZioFRmGDI2BZCFqOGfCb5WLnQmuEB0Ql8AISTF93yDsOckgupiuwfrLXxg/q4V6YhfJnNw5LI3ZIOE2gsUyswYFxSxbjOQU6ja4m4ewb5ESb/4CDxKnRD0ApeNI1ZuVpiB4AD+93mXbKq6VK+8f7sWMQFTEg5QZW2GudQQ+88LjvDa0noHHe0+nChVQ6g2eXcgGjcgE7Hp+zeW+GFsOK59qo8ygSEMW/6EW+D6xdHg1OoQu5Ena+h2YhBK35CDbvivvZdCbLyN/z3cAcjpcsunrTbpMcrcyxH/GZfD6ehzxf2zAvMp0mqltyChMq2fk8iDYgr4o/BcyurnRnvxzgJ5xkC0XZre88oiJujiv0OMAW6TlL7vea67UsN8R9//n7lBCD2jkjCkwKqX+2U/UtsrX8K/9WbSsVMkffrT7oMVKqlqrv5uzPhnOR/pWqTQT4RYhGCwzUzx/qYUg7/K+i+WoJSaHMYH96sPqf8fc3MR9VbvuNK4hTcy4RjKbRXyfJ9sGCoNZFY7WQx6+IX0Qv2Vd34w8o2A83rRjOFmwUdfqPRmmkDiTi+0iV8GJ7uJukFxYA1+MQcCrpwIV4o1qHhBjR1XRibOtTSLjm/SnfyrWuVX/z79GM/VuOkA0qtb/EefC3nTLAbAd2HLFwDkEvXYWSU0kVtcWNs+v6wjgtCTBzsma02NEGOg+/k50QDTF4GE0BFcobAUTTEnOoE0BF7I/d1irjBhcz/B+kKsiE2ywUDfuixeWp2e58BaiMMa05JRCLCyxaSE5h/xURfnb9iPNwQrDfFghY/yH9TKcFpDezMNDO1WCjdJFwZKfQ5PQ5hjJl5ouYZg+Se4uQKSWKkFV/qq38s4y8MBoIzZZ3T5jTIYUBoiHujgiqm9TzgaiOs3iWBCcoruO7BQCmxU2F1FpY+blyglRz3/CwVU+2p6FuJWhbTu76deDGFfnv92MH//6AtcwBOlTgZWh1EHAAAA"

@Composable
internal fun KeuRobotAvatar(size: Dp, speaking: Boolean, muted: Boolean, listening: Boolean, emotion: Int, pulse: Float) {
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
            // Keep the supplied robot artwork intact. A mouth strap appears only
            // when the user explicitly silences Keu with a double tap.
            if (muted) {
                val strapTop = h * 0.695f
                val strapHeight = h * 0.075f
                drawRoundRect(
                    Color(0xFF111C27),
                    Offset(w * 0.275f, strapTop),
                    Size(w * 0.45f, strapHeight),
                    androidx.compose.ui.geometry.CornerRadius(strapHeight * 0.30f),
                )
                drawRoundRect(
                    Color(0xFF00D9FF).copy(alpha = 0.9f),
                    Offset(w * 0.275f, strapTop),
                    Size(w * 0.45f, strapHeight),
                    androidx.compose.ui.geometry.CornerRadius(strapHeight * 0.30f),
                    style = Stroke(width = w * 0.012f),
                )
                drawLine(
                    Color(0xFF00D9FF),
                    Offset(w * 0.43f, strapTop + strapHeight * 0.5f),
                    Offset(w * 0.57f, strapTop + strapHeight * 0.5f),
                    strokeWidth = w * 0.018f,
                )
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
            drawCircle(eyeTint.copy(alpha = (if (speaking) 0.28f else 0.16f) * pulse), w * 0.10f, Offset(w * 0.34f, h * 0.50f))
            drawCircle(eyeTint.copy(alpha = (if (speaking) 0.28f else 0.16f) * pulse), w * 0.10f, Offset(w * 0.66f, h * 0.50f))
        }
    }
}
