/*
 * KeuMusic (2026) | Modified work by MuwMix
 * KeuMusic IA | Floating holographic companion
 * GPL-3.0 License
 */
package moe.rukamori.archivetune.ui.ai

import android.net.Uri
import androidx.navigation.NavHostController
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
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
fun KeuMusicAiOverlay(playerViewModel: PlayerViewModel, navController: NavHostController) {
    val context = LocalContext.current
    var expanded by rememberSaveable { mutableStateOf(false) }
    var dismissed by rememberSaveable { mutableStateOf(false) }
    var controlsVisible by rememberSaveable { mutableStateOf(false) }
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
    var voiceListening by rememberSaveable { mutableStateOf(false) }
    var voiceMuted by rememberSaveable { mutableStateOf(false) }
    var voiceToggleRequest by rememberSaveable { mutableStateOf(0) }
    var gazeX by remember { mutableFloatStateOf(0f) }
    var gazeY by remember { mutableFloatStateOf(0f) }
    var touchReaction by remember { mutableStateOf(0) }
    var touchSequence by remember { mutableStateOf(0) }

    LaunchedEffect(touchSequence) {
        if (touchSequence > 0) {
            delay(1_900)
            touchReaction = 0
            gazeX = 0f
            gazeY = 0f
        }
    }

    fun reactToAvatarTouch(position: Offset, width: Float, height: Float, doubleTap: Boolean = false) {
        if (width <= 0f || height <= 0f) return
        gazeX = ((position.x / width) * 2f - 1f).coerceIn(-1f, 1f)
        gazeY = ((position.y / height) * 2f - 1f).coerceIn(-1f, 1f)
        if (doubleTap) {
            voiceMuted = !voiceMuted
            bubbleMessage = if (voiceMuted) "Voz silenciada" else "Voz reativada"
            touchReaction = 0
        } else {
            touchReaction = when {
                position.y / height < 0.34f -> 1
                position.y / height > 0.68f -> 3
                position.x / width < 0.34f || position.x / width > 0.66f -> 2
                else -> 4
            }
        }
        touchSequence++
    }

    // Repeat the welcome on every fresh app launch so the user can verify
    // that the JARVIS voice is actually working. Do not persist a "presented"
    // flag before audio playback succeeds: a network/TTS failure must not
    // permanently suppress the greeting on the next launch.
    LaunchedEffect(Unit) {
        showIntro = true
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

    LaunchedEffect(controlsVisible) {
        if (controlsVisible) {
            delay(2_800)
            controlsVisible = false
        }
    }

    LaunchedEffect(assistantMessage) {
        if (assistantMessage.isNotBlank()) {
            bubbleMessage = assistantMessage
            delay(6_500)
            if (bubbleMessage == assistantMessage) bubbleMessage = ""
        }
    }
    LaunchedEffect(lastTranscript) {
        val reactionTranscript = lastTranscript
        if (reactionTranscript.isNotBlank()) {
            delay(2_600)
            if (lastTranscript == reactionTranscript) lastTranscript = ""
        }
    }


    val transition = rememberInfiniteTransition(label = "keuHologramPulse")
    val pulse by transition.animateFloat(
        initialValue = 0.48f,
        targetValue = 0.96f,
        animationSpec = infiniteRepeatable(animation = tween(1_650)),
        label = "keuHologramPulseAlpha",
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
                onOpenRadio = { stationQuery ->
                    val query = stationQuery?.let { "&query=${Uri.encode(it)}" }.orEmpty()
                    navController.navigate("radio_keumusic_top?autoplay=true$query") {
                        launchSingleTop = true
                    }
                },
                voiceMuted = voiceMuted,
                onToggleShuffle = playerViewModel::toggleShuffle,
                onToggleRepeat = playerViewModel::toggleRepeat,
                startWithWelcome = showIntro,
                voiceToggleRequest = voiceToggleRequest,
                onVoiceListeningChanged = { voiceListening = it },
                onNavigate = { route ->
                    if (route == "radio_keumusic_top") {
                        navController.navigate("radio_keumusic_top?autoplay=true") { launchSingleTop = true }
                    } else {
                        navController.navigate(route) { launchSingleTop = true }
                    }
                },
            )
        }

        if (!dismissed && !videoPlaybackActive) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()

            ) {
                val avatarSize = (96f * avatarScale).dp
                val density = androidx.compose.ui.platform.LocalDensity.current
                val maxWidthPx = with(density) { maxWidth.toPx() }
                val maxHeightPx = with(density) { maxHeight.toPx() }
                val avatarSizePx = with(density) { avatarSize.toPx() }
                val marginPx = with(density) { 14.dp.toPx() }
                val startX = if (avatarX.isNaN()) (maxWidthPx - avatarSizePx - marginPx).coerceAtLeast(0f) else avatarX
                val startY = if (avatarY.isNaN()) (maxHeightPx - avatarSizePx - marginPx).coerceAtLeast(0f) else avatarY
                val emotion = remember(aiSpeaking, voiceStatus, lastTranscript, assistantMessage, bubbleMessage) {
                    val moodText = (assistantMessage + " " + bubbleMessage + " " + lastTranscript).lowercase()
                    val detectedMood = when {
                        listOf("sinto muito", "lamento", "triste", "infelizmente", "me desculpa", "que pena").any(moodText::contains) -> KeuEmotion.SAD
                        listOf("com raiva", "irritado", "irritante", "absurdo", "não aceito", "nao aceito", "inaceitável", "inaceitavel").any(moodText::contains) -> KeuEmotion.ANGRY
                        listOf("parabéns", "parabens", "que ótimo", "que otimo", "excelente", "adorei", "fico feliz", "obrigado", "obrigada", "legal", "perfeito").any(moodText::contains) -> KeuEmotion.HAPPY
                        moodText.contains("?") || listOf("vou verificar", "deixe-me pensar", "vamos analisar").any(moodText::contains) -> KeuEmotion.THINKING
                        else -> KeuEmotion.CALM
                    }
                    when {
                        aiSpeaking && detectedMood != KeuEmotion.CALM -> detectedMood
                        aiSpeaking -> KeuEmotion.SPEAKING
                        voiceStatus.contains("pens", true) || voiceStatus.contains("analis", true) -> KeuEmotion.THINKING
                        voiceStatus.contains("escut", true) || voiceStatus.contains("microfone", true) -> KeuEmotion.LISTENING
                        else -> detectedMood
                    }
                }

                if (expanded) {
                    val expandedX = startX.coerceIn(0f, (maxWidthPx - with(density) { 260.dp.toPx() }).coerceAtLeast(0f))
                    Column(
                        modifier = Modifier
                            .offset { IntOffset(expandedX.roundToInt(), (startY - with(density) { 310.dp.toPx() }).coerceAtLeast(8.dp.toPx(density)).roundToInt()) }
                            .widthIn(min = 224.dp, max = 260.dp)
                            .shadow(22.dp, RoundedCornerShape(24.dp))
                            .clip(RoundedCornerShape(24.dp))
                            .background(Brush.linearGradient(listOf(AiPanel, Color(0xF20D2038), Color(0xF20A1228))))
                            .border(1.dp, AiCyan.copy(alpha = 0.58f), RoundedCornerShape(24.dp))
                            .padding(12.dp)
                            .pointerInput(maxWidth, maxHeight) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    avatarX = ((if (avatarX.isNaN()) startX else avatarX) + dragAmount.x)
                                        .coerceIn(0f, (maxWidthPx - with(density) { 260.dp.toPx() }).coerceAtLeast(0f))
                                    avatarY = ((if (avatarY.isNaN()) startY else avatarY) + dragAmount.y)
                                        .coerceIn(with(density) { 318.dp.toPx() }, maxHeightPx)
                                }
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "J.A.R.V.I.S  •  KEUMUSIC",
                                modifier = Modifier.weight(1f),
                                color = AiCyan,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                            )
                            MiniControl(if (voiceListening) "Ⅱ" else "MIC") { voiceToggleRequest++ }
                            MiniControl("⌄") { expanded = false }
                            MiniControl("×") { dismissed = true; expanded = false }
                        }
                        Box(
                            modifier = Modifier
                                .size((154f * avatarScale).dp)
                                .pointerInput(avatarScale, voiceMuted) {
                                    detectTapGestures(
                                        onTap = {
                                            reactToAvatarTouch(
                                                Offset(it.x, it.y),
                                                size.width.toFloat(),
                                                size.height.toFloat(),
                                            )
                                        },
                                        onDoubleTap = {
                                            reactToAvatarTouch(
                                                Offset(it.x, it.y),
                                                size.width.toFloat(),
                                                size.height.toFloat(),
                                                true,
                                            )
                                        },
                                    )
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            // Use the exact approved robot artwork in both compact and expanded
                            // modes. The previous expanded-only JarvisCoreDisplay drew a
                            // blue circular HUD, making the approved character disappear.
                            KeuRobotAvatar(
                                size = (154f * avatarScale).dp,
                                pulse = pulse,
                                speaking = aiSpeaking,
                                muted = voiceMuted,
                                listening = voiceListening,
                                emotion = when (emotion) {
                                    KeuEmotion.HAPPY -> 1
                                    KeuEmotion.THINKING -> 2
                                    KeuEmotion.LISTENING -> 3
                                    KeuEmotion.SAD -> 5
                                    KeuEmotion.ANGRY -> 6
                                    else -> 0
                                },
                            )
                        }
                        if (controlsVisible) {
                            Text(
                                text = voiceStatus,
                                color = AiCyan.copy(alpha = 0.95f),
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (bubbleMessage.isNotBlank()) {
                            Text(
                                text = "${when (emotion) { KeuEmotion.HAPPY -> "😊"; KeuEmotion.THINKING -> "🤔"; KeuEmotion.LISTENING -> "👂"; KeuEmotion.SPEAKING -> "💬"; KeuEmotion.SAD -> "🥺"; KeuEmotion.ANGRY -> "😠"; else -> "💙" }} $bubbleMessage",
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
                            .pointerInput(maxWidth, maxHeight, avatarSize, avatarScale) {
                                detectTransformGestures { centroid, pan, zoom, _ ->
                                    avatarScale = (avatarScale * zoom).coerceIn(0.65f, 2.1f)
                                    avatarX = ((if (avatarX.isNaN()) startX else avatarX) + pan.x)
                                        .coerceIn(0f, (maxWidthPx - avatarSizePx).coerceAtLeast(0f))
                                    avatarY = ((if (avatarY.isNaN()) startY else avatarY) + pan.y)
                                        .coerceIn(0f, (maxHeightPx - avatarSizePx).coerceAtLeast(0f))
                                }
                            }
                            .pointerInput(avatarSize, voiceMuted) {
                                detectTapGestures(
                                    onTap = { controlsVisible = !controlsVisible },
                                    onDoubleTap = {
                                        reactToAvatarTouch(
                                            Offset(size.width / 2f, size.height / 2f),
                                            size.width.toFloat(),
                                            size.height.toFloat(),
                                            true,
                                        )
                                    },
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        KeuRobotAvatar(
                            size = avatarSize,
                            pulse = pulse,
                            speaking = aiSpeaking,
                            muted = voiceMuted,
                            listening = voiceListening,
                            emotion = when (emotion) {
                                KeuEmotion.HAPPY -> 1
                                KeuEmotion.THINKING -> 2
                                KeuEmotion.LISTENING -> 3
                                KeuEmotion.SAD -> 5
                                KeuEmotion.ANGRY -> 6
                                else -> 0
                            },
                        )
                    }

                    if (controlsVisible) {
                        Row(
                            modifier = Modifier.offset {
                                IntOffset((startX - with(density) { 116.dp.toPx() }).coerceAtLeast(4.dp.toPx(density)).roundToInt(), (startY + avatarSizePx * 0.22f).roundToInt())
                            },
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            MiniControl("Abrir") { expanded = true; controlsVisible = false }
                            MiniControl("×") { dismissed = true; controlsVisible = false }
                        }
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
                                "${when (emotion) { KeuEmotion.HAPPY -> "😊"; KeuEmotion.THINKING -> "🤔"; KeuEmotion.LISTENING -> "👂"; KeuEmotion.SPEAKING -> "💬"; KeuEmotion.SAD -> "🥺"; KeuEmotion.ANGRY -> "😠"; else -> "💙" }} $bubbleMessage",
                                color = Color.White,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    } else if (emotion == KeuEmotion.HAPPY || emotion == KeuEmotion.THINKING) {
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

private enum class KeuEmotion { CALM, HAPPY, THINKING, LISTENING, SPEAKING, SAD, ANGRY }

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
                KeuEmotion.SAD -> {
                    moveTo(size.width * 0.32f, size.height * 0.70f)
                    quadraticTo(size.width * 0.5f, size.height * 0.48f, size.width * 0.68f, size.height * 0.70f)
                }
                KeuEmotion.ANGRY -> {
                    moveTo(size.width * 0.34f, size.height * 0.66f)
                    lineTo(size.width * 0.66f, size.height * 0.66f)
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
private fun JarvisCoreDisplay(
    size: Dp,
    pulse: Float,
    speaking: Boolean,
    muted: Boolean,
    emotion: KeuEmotion,
    gazeX: Float,
    gazeY: Float,
    touchReaction: Int,
    onTouch: (Offset, Float, Float, Boolean) -> Unit,
) {
    val active = if (muted) Color(0xFF66818D) else AiCyan
    val secondary = if (muted) Color(0xFF344B59) else AiBlue
    val intensity = if (speaking) 1f else pulse
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val cx = this.size.width / 2f
            val cy = this.size.height / 2f
            val radius = this.size.minDimension * 0.43f
            val stroke = this.size.minDimension * 0.012f
            val center = Offset(cx, cy)
            drawCircle(secondary.copy(alpha = 0.16f), radius * 1.02f, center)
            drawCircle(active.copy(alpha = 0.72f * intensity), radius, center, style = Stroke(stroke))
            drawCircle(secondary.copy(alpha = 0.72f), radius * 0.82f, center, style = Stroke(stroke * 0.7f))
            for (index in 0 until 60) {
                val angle = Math.toRadians(index * 6.0 - 90.0)
                val inner = radius * if (index % 5 == 0) 0.87f else 0.92f
                val outer = radius * 0.98f
                val x1 = cx + kotlin.math.cos(angle).toFloat() * inner
                val y1 = cy + kotlin.math.sin(angle).toFloat() * inner
                val x2 = cx + kotlin.math.cos(angle).toFloat() * outer
                val y2 = cy + kotlin.math.sin(angle).toFloat() * outer
                drawLine(active.copy(alpha = if (index % 5 == 0) 0.95f else 0.38f), Offset(x1, y1), Offset(x2, y2), stroke * 0.9f)
            }
            drawArc(active.copy(alpha = 0.95f), pulse * 360f, if (speaking) 112f else 76f, false,
                Offset(cx - radius * 0.76f, cy - radius * 0.76f),
                androidx.compose.ui.geometry.Size(radius * 1.52f, radius * 1.52f),
                style = Stroke(stroke * 2f))
            drawArc(secondary.copy(alpha = 0.9f), 180f + pulse * 210f, 48f, false,
                Offset(cx - radius * 0.66f, cy - radius * 0.66f),
                androidx.compose.ui.geometry.Size(radius * 1.32f, radius * 1.32f),
                style = Stroke(stroke * 1.4f))
            drawCircle(active.copy(alpha = 0.12f + intensity * 0.1f), radius * 0.47f, center)
            drawCircle(active.copy(alpha = 0.8f), radius * 0.42f, center, style = Stroke(stroke))
            val hex = Path()
            for (index in 0 until 6) {
                val angle = Math.toRadians(index * 60.0 - 30.0)
                val point = Offset(cx + kotlin.math.cos(angle).toFloat() * radius * 0.30f,
                    cy + kotlin.math.sin(angle).toFloat() * radius * 0.30f)
                if (index == 0) hex.moveTo(point.x, point.y) else hex.lineTo(point.x, point.y)
            }
            hex.close()
            drawPath(hex, active, style = Stroke(stroke * 1.5f))
            drawCircle(active.copy(alpha = 0.9f), radius * (0.12f + intensity * 0.02f), center)
            val dx = gazeX.coerceIn(-1f, 1f) * radius * 0.03f
            val dy = gazeY.coerceIn(-1f, 1f) * radius * 0.03f
            drawLine(active.copy(alpha = 0.5f), Offset(cx - radius * 0.55f, cy + dy), Offset(cx - radius * 0.42f, cy + dy), stroke)
            drawLine(active.copy(alpha = 0.5f), Offset(cx + radius * 0.42f, cy + dy), Offset(cx + radius * 0.55f, cy + dy), stroke)
            drawLine(active.copy(alpha = 0.5f), Offset(cx + dx, cy - radius * 0.55f), Offset(cx + dx, cy - radius * 0.42f), stroke)
            drawLine(active.copy(alpha = 0.5f), Offset(cx + dx, cy + radius * 0.42f), Offset(cx + dx, cy + radius * 0.55f), stroke)
        }
        Text(
            text = when {
                muted -> "MUTED"
                speaking -> "TRANSMIT"
                emotion == KeuEmotion.LISTENING -> "LISTENING"
                emotion == KeuEmotion.THINKING -> "PROCESSING"
                else -> "J.A.R.V.I.S"
            },
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = size * 0.08f),
            color = active,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
        Box(Modifier.fillMaxSize().pointerInput(size) {
            detectTapGestures(
                onTap = { onTouch(it, this.size.width.toFloat(), this.size.height.toFloat(), false) },
                onDoubleTap = { onTouch(it, this.size.width.toFloat(), this.size.height.toFloat(), true) },
            )
        })
    }
}

private fun Dp.toPx(density: androidx.compose.ui.unit.Density): Float = with(density) { this@toPx.toPx() }
