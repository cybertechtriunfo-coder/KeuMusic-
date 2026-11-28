/*
 * KeuMusic (2026) | Modified work by MuwMix
 * KeuMusic IA | Floating holographic companion
 * GPL-3.0 License
 */
package moe.rukamori.archivetune.ui.ai

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import moe.rukamori.archivetune.ui.PlayerViewModel
import kotlin.math.roundToInt

private val AiCyan = Color(0xFF55E9FF)
private val AiBlue = Color(0xFF438BFF)
private val AiPurple = Color(0xFF9B72FF)
private val AiPanel = Color(0xF20A1428)

@Composable
fun KeuMusicAiOverlay(playerViewModel: PlayerViewModel) {
    val context = LocalContext.current
    var expanded by rememberSaveable { mutableStateOf(false) }
    var dismissed by rememberSaveable { mutableStateOf(false) }
    var showIntro by rememberSaveable { mutableStateOf(false) }
    var aiSpeaking by rememberSaveable { mutableStateOf(false) }
    var voiceStatus by rememberSaveable { mutableStateOf("Preparando a voz e o reconhecimento do Keu...") }
    var lastTranscript by rememberSaveable { mutableStateOf("") }
    var assistantMessage by rememberSaveable { mutableStateOf("") }
    var bubbleMessage by rememberSaveable { mutableStateOf("") }
    var avatarX by rememberSaveable { mutableFloatStateOf(Float.NaN) }
    var avatarY by rememberSaveable { mutableFloatStateOf(Float.NaN) }
    var avatarScale by rememberSaveable { mutableFloatStateOf(1f) }
    var videoPlaybackActive by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val preferences = context.getSharedPreferences("keumusic_ai_runtime", android.content.Context.MODE_PRIVATE)
        if (!preferences.getBoolean("welcome_presented", false)) {
            preferences.edit().putBoolean("welcome_presented", true).apply()
            showIntro = true
        }
    }

    // The video player is hosted separately from navigation. Poll its actual active
    // instance so the avatar, emotion glyph and speech bubble disappear even when
    // the player has been minimized into its compact mode.
    LaunchedEffect(playerViewModel) {
        while (true) {
            videoPlaybackActive = playerViewModel.hasActiveVideoPlayback()
            delay(250)
        }
    }

    LaunchedEffect(assistantMessage) {
        if (assistantMessage.isNotBlank()) {
            bubbleMessage = assistantMessage
            delay(6_500)
            if (bubbleMessage == assistantMessage) bubbleMessage = ""
        }
    }

    val transition = rememberInfiniteTransition(label = "keuHologramPulse")
    val pulse by transition.animateFloat(
        initialValue = 0.48f,
        targetValue = 0.96f,
        animationSpec = infiniteRepeatable(animation = tween(1_650)),
        label = "keuHologramPulseAlpha",
    )
    val mouthMotion by animateFloatAsState(
        targetValue = if (aiSpeaking) 1f else 0f,
        animationSpec = tween(if (aiSpeaking) 110 else 240),
        label = "keuMouthMotion",
    )

    // Keep the voice engine mounted while suppressing every visual element during video.
    Box(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.size(1.dp)) {
            KeuMusicAiConversation(
                onSpeakingChanged = { aiSpeaking = it },
                onStatusChanged = { voiceStatus = it },
                onTranscriptChanged = { lastTranscript = it },
                onAssistantMessageChanged = { assistantMessage = it },
                onPlayNext = playerViewModel::playNext,
                onPlayPrevious = playerViewModel::playPrevious,
                onPausePlayback = playerViewModel::pausePlayback,
                onResumePlayback = playerViewModel::resumePlayback,
                onVoiceSearch = playerViewModel::playFromVoiceSearch,
                onToggleShuffle = playerViewModel::toggleShuffle,
                onToggleRepeat = playerViewModel::toggleRepeat,
                startWithWelcome = showIntro,
            )
        }

        if (!dismissed && !videoPlaybackActive) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val avatarSize = (76f * avatarScale).dp
                val density = androidx.compose.ui.platform.LocalDensity.current
                val maxWidthPx = with(density) { maxWidth.toPx() }
                val maxHeightPx = with(density) { maxHeight.toPx() }
                val avatarSizePx = with(density) { avatarSize.toPx() }
                val marginPx = with(density) { 14.dp.toPx() }
                val startX = if (avatarX.isNaN()) (maxWidthPx - avatarSizePx - marginPx).coerceAtLeast(0f) else avatarX
                val startY = if (avatarY.isNaN()) (maxHeightPx - avatarSizePx - marginPx).coerceAtLeast(0f) else avatarY
                val emotion = remember(aiSpeaking, voiceStatus, lastTranscript) {
                    when {
                        aiSpeaking -> KeuEmotion.SPEAKING
                        voiceStatus.contains("pens", true) || voiceStatus.contains("analis", true) -> KeuEmotion.THINKING
                        voiceStatus.contains("escut", true) || voiceStatus.contains("microfone", true) -> KeuEmotion.LISTENING
                        lastTranscript.contains("obrigad", true) || lastTranscript.contains("legal", true) -> KeuEmotion.HAPPY
                        else -> KeuEmotion.CALM
                    }
                }

                if (expanded) {
                    Column(
                        modifier = Modifier
                            .offset { IntOffset(startX.roundToInt(), (startY - with(density) { 310.dp.toPx() }).coerceAtLeast(8.dp.toPx(density)).roundToInt()) }
                            .widthIn(min = 224.dp, max = 260.dp)
                            .shadow(22.dp, RoundedCornerShape(24.dp))
                            .clip(RoundedCornerShape(24.dp))
                            .background(Brush.linearGradient(listOf(AiPanel, Color(0xF20D2038), Color(0xF20A1228))))
                            .border(1.dp, AiCyan.copy(alpha = 0.58f), RoundedCornerShape(24.dp))
                            .padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "KEU",
                                modifier = Modifier.weight(1f),
                                color = AiCyan,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                            )
                            MiniControl("−") { avatarScale = (avatarScale - 0.1f).coerceIn(0.7f, 1.5f) }
                            MiniControl("+") { avatarScale = (avatarScale + 0.1f).coerceIn(0.7f, 1.5f) }
                            MiniControl("⌄") { expanded = false }
                            MiniControl("×") { dismissed = true; expanded = false }
                        }
                        HologramFace(size = 132.dp, pulse = pulse, mouthMotion = mouthMotion, emotion = emotion)
                        Text(
                            text = voiceStatus,
                            color = AiCyan.copy(alpha = 0.95f),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (lastTranscript.isBlank()) "Fale naturalmente com o Keu." else "Você: $lastTranscript",
                            color = Color.White.copy(alpha = 0.9f),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (bubbleMessage.isNotBlank()) {
                            Text(
                                text = bubbleMessage,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(0xB51A4260))
                                    .padding(10.dp),
                                color = Color.White,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .offset { IntOffset(startX.roundToInt(), startY.roundToInt()) }
                            .size(avatarSize)
                            .pointerInput(maxWidth, maxHeight, avatarSize) {
                                detectDragGestures(
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        avatarX = ((if (avatarX.isNaN()) startX else avatarX) + dragAmount.x)
                                            .coerceIn(0f, (maxWidthPx - avatarSizePx).coerceAtLeast(0f))
                                        avatarY = ((if (avatarY.isNaN()) startY else avatarY) + dragAmount.y)
                                            .coerceIn(0f, (maxHeightPx - avatarSizePx).coerceAtLeast(0f))
                                    },
                                )
                            }
                            .clickable { expanded = true },
                        contentAlignment = Alignment.Center,
                    ) {
                        HologramFace(size = avatarSize, pulse = pulse, mouthMotion = mouthMotion, emotion = emotion)
                    }

                    if (bubbleMessage.isNotBlank()) {
                        Column(
                            modifier = Modifier
                                .offset {
                                    IntOffset(
                                        (startX - with(density) { 110.dp.toPx() }).coerceAtLeast(4.dp.toPx(density)).roundToInt(),
                                        (startY - with(density) { 86.dp.toPx() }).coerceAtLeast(4.dp.toPx(density)).roundToInt(),
                                    )
                                }
                                .widthIn(max = 224.dp)
                                .shadow(12.dp, RoundedCornerShape(16.dp))
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color(0xE910263D))
                                .border(1.dp, AiCyan.copy(alpha = 0.52f), RoundedCornerShape(16.dp))
                                .padding(horizontal = 11.dp, vertical = 8.dp),
                        ) {
                            Text(
                                bubbleMessage,
                                color = Color.White,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    } else {
                        EmotionGlyph(
                            modifier = Modifier.offset {
                                IntOffset(
                                    (startX + avatarSizePx * 0.62f).roundToInt(),
                                    (startY - with(density) { 19.dp.toPx() }).coerceAtLeast(0f).roundToInt(),
                                )
                            },
                            emotion = emotion,
                            pulse = pulse,
                        )
                    }
                }
            }
        }
    }
}

private enum class KeuEmotion { CALM, HAPPY, THINKING, LISTENING, SPEAKING }

@Composable
private fun MiniControl(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .padding(start = 4.dp)
            .size(30.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.12f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = Color.White, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun EmotionGlyph(modifier: Modifier = Modifier, emotion: KeuEmotion, pulse: Float) {
    Canvas(modifier.size(34.dp)) {
        val center = Offset(size.width / 2f, size.height / 2f)
        drawCircle(Color(0xE9102B43), radius = size.minDimension * 0.48f, center = center)
        drawCircle(AiCyan.copy(alpha = pulse), radius = size.minDimension * 0.46f, center = center, style = Stroke(width = 1.4.dp.toPx()))
        val eyeY = size.height * 0.40f
        val eyeWidth = size.width * 0.12f
        drawCircle(AiCyan, eyeWidth, Offset(size.width * 0.36f, eyeY))
        drawCircle(AiCyan, eyeWidth, Offset(size.width * 0.64f, eyeY))
        val mouth = Path().apply {
            when (emotion) {
                KeuEmotion.HAPPY -> {
                    moveTo(size.width * 0.32f, size.height * 0.59f)
                    quadraticTo(size.width * 0.5f, size.height * 0.82f, size.width * 0.68f, size.height * 0.59f)
                }
                KeuEmotion.THINKING -> {
                    moveTo(size.width * 0.38f, size.height * 0.65f)
                    lineTo(size.width * 0.62f, size.height * 0.65f)
                }
                KeuEmotion.LISTENING -> {
                    moveTo(size.width * 0.36f, size.height * 0.63f)
                    quadraticTo(size.width * 0.5f, size.height * 0.54f, size.width * 0.64f, size.height * 0.63f)
                }
                KeuEmotion.SPEAKING -> {
                    moveTo(size.width * 0.39f, size.height * 0.57f)
                    quadraticTo(size.width * 0.5f, size.height * 0.78f, size.width * 0.61f, size.height * 0.57f)
                }
                KeuEmotion.CALM -> {
                    moveTo(size.width * 0.38f, size.height * 0.64f)
                    lineTo(size.width * 0.62f, size.height * 0.64f)
                }
            }
        }
        drawPath(mouth, AiCyan, style = Stroke(width = 1.8.dp.toPx()))
    }
}

@Composable
private fun HologramFace(size: Dp, pulse: Float, mouthMotion: Float, emotion: KeuEmotion) {
    var blink by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            delay((2_200L..4_800L).random())
            blink = true
            delay(115)
            blink = false
        }
    }
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(Brush.radialGradient(listOf(Color(0xFF164A68), Color(0xFF10233F), Color(0xFF050B18))))
            .border(1.4.dp, AiCyan.copy(alpha = pulse), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize().padding(size * 0.035f)) {
            val w = this.size.width
            val h = this.size.height
            val cx = w / 2f
            val glow = AiCyan.copy(alpha = 0.55f * pulse)
            val torso = Path().apply {
                moveTo(w * 0.13f, h * 0.94f)
                lineTo(w * 0.20f, h * 0.77f)
                lineTo(w * 0.37f, h * 0.68f)
                lineTo(w * 0.63f, h * 0.68f)
                lineTo(w * 0.80f, h * 0.77f)
                lineTo(w * 0.87f, h * 0.94f)
                close()
            }
            drawPath(torso, Color(0xFF163A58).copy(alpha = 0.92f))
            drawPath(torso, glow, style = Stroke(width = 2.dp.toPx()))
            drawLine(AiBlue.copy(alpha = 0.8f), Offset(w * 0.30f, h * 0.84f), Offset(w * 0.70f, h * 0.84f), 1.5.dp.toPx())
            drawRoundRect(Color(0xFF397A9B), Offset(w * 0.40f, h * 0.62f), androidx.compose.ui.geometry.Size(w * 0.20f, h * 0.17f), androidx.compose.ui.geometry.CornerRadius(w * 0.04f))
            val helmet = Path().apply {
                moveTo(cx, h * 0.08f)
                lineTo(w * 0.76f, h * 0.20f)
                lineTo(w * 0.81f, h * 0.49f)
                lineTo(w * 0.68f, h * 0.68f)
                lineTo(w * 0.32f, h * 0.68f)
                lineTo(w * 0.19f, h * 0.49f)
                lineTo(w * 0.24f, h * 0.20f)
                close()
            }
            drawPath(helmet, Brush.linearGradient(listOf(Color(0xFFB8F4FF), Color(0xFF3C789D), Color(0xFF17314F))))
            drawPath(helmet, AiCyan.copy(alpha = pulse), style = Stroke(width = 2.2.dp.toPx()))
            drawRoundRect(Color(0xFF10243B), Offset(w * 0.25f, h * 0.25f), androidx.compose.ui.geometry.Size(w * 0.50f, h * 0.19f), androidx.compose.ui.geometry.CornerRadius(w * 0.07f))
            drawLine(glow, Offset(w * 0.29f, h * 0.30f), Offset(w * 0.71f, h * 0.30f), 1.dp.toPx())
            drawRoundRect(AiBlue, Offset(w * 0.16f, h * 0.34f), androidx.compose.ui.geometry.Size(w * 0.10f, h * 0.20f), androidx.compose.ui.geometry.CornerRadius(8.dp.toPx()))
            drawRoundRect(AiBlue, Offset(w * 0.74f, h * 0.34f), androidx.compose.ui.geometry.Size(w * 0.10f, h * 0.20f), androidx.compose.ui.geometry.CornerRadius(8.dp.toPx()))

            val eyeY = h * 0.49f
            val eyeHeight = if (blink) h * 0.008f else h * 0.035f
            val eyeColor = if (emotion == KeuEmotion.THINKING) AiPurple else AiCyan
            drawRoundRect(eyeColor.copy(alpha = 0.95f), Offset(w * 0.32f, eyeY), androidx.compose.ui.geometry.Size(w * 0.15f, eyeHeight), androidx.compose.ui.geometry.CornerRadius(5.dp.toPx()))
            drawRoundRect(eyeColor.copy(alpha = 0.95f), Offset(w * 0.53f, eyeY), androidx.compose.ui.geometry.Size(w * 0.15f, eyeHeight), androidx.compose.ui.geometry.CornerRadius(5.dp.toPx()))

            val mouthHeight = h * (0.025f + 0.055f * mouthMotion)
            drawRoundRect(Color(0xFF071525), Offset(w * 0.39f, h * 0.57f), androidx.compose.ui.geometry.Size(w * 0.22f, mouthHeight), androidx.compose.ui.geometry.CornerRadius(6.dp.toPx()))
            drawRoundRect(glow, Offset(w * 0.42f, h * 0.59f), androidx.compose.ui.geometry.Size(w * 0.16f, maxOf(h * 0.012f, mouthHeight * 0.30f)), androidx.compose.ui.geometry.CornerRadius(5.dp.toPx()))
            drawLine(glow, Offset(cx, h * 0.02f), Offset(cx, h * 0.085f), 2.dp.toPx())
            drawCircle(AiCyan.copy(alpha = pulse), w * 0.025f, Offset(cx, h * 0.02f))
            repeat(3) { index ->
                val y = h * (0.70f + index * 0.035f)
                drawLine(AiCyan.copy(alpha = 0.28f * pulse), Offset(w * 0.34f, y), Offset(w * 0.66f, y), 1.dp.toPx())
            }
        }
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(AiCyan.copy(alpha = 0.16f * pulse), radius = minOf(this.size.width, this.size.height) * 0.47f, style = Stroke(width = 1.dp.toPx()))
        }
    }
}

private fun Dp.toPx(density: androidx.compose.ui.unit.Density): Float = with(density) { this@toPx.toPx() }
