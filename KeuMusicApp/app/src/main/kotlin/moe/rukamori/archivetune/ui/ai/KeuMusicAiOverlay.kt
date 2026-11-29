/*
 * KeuMusic (2026) | Modified work by MuwMix
 * KeuMusic IA | Floating holographic companion
 * GPL-3.0 License
 */
package moe.rukamori.archivetune.ui.ai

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
import androidx.compose.ui.input.pointer.awaitPointerEventScope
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
fun KeuMusicAiOverlay(playerViewModel: PlayerViewModel) {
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
        touchReaction = when {
            doubleTap -> 4
            position.y / height < 0.34f -> 1
            position.y / height > 0.68f -> 3
            position.x / width < 0.34f || position.x / width > 0.66f -> 2
            else -> 4
        }
        touchSequence++
    }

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
                onToggleShuffle = playerViewModel::toggleShuffle,
                onToggleRepeat = playerViewModel::toggleRepeat,
                startWithWelcome = showIntro,
                voiceToggleRequest = voiceToggleRequest,
                onVoiceListeningChanged = { voiceListening = it },
            )
        }

        if (!dismissed && !videoPlaybackActive) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(avatarX, avatarY, avatarScale, expanded, controlsVisible) {
                        var fingerWasDown = false
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val finger = event.changes.firstOrNull { it.pressed }
                                if (finger == null) {
                                    fingerWasDown = false
                                } else {
                                    val point = finger.position
                                    val surfaceWidth = size.width.toFloat()
                                    val surfaceHeight = size.height.toFloat()
                                    val sizePx = 96f * avatarScale * density
                                    val left = if (avatarX.isNaN()) (surfaceWidth - sizePx - 14f * density).coerceAtLeast(0f) else avatarX
                                    val top = if (avatarY.isNaN()) (surfaceHeight - sizePx - 14f * density).coerceAtLeast(0f) else avatarY
                                    val insideAvatar = point.x in left..(left + sizePx) && point.y in top..(top + sizePx)
                                    val controlsLeft = (left - 116f * density).coerceAtLeast(4f * density)
                                    val controlsTop = top + sizePx * 0.22f
                                    val insideAvatarControls = controlsVisible &&
                                        point.x in controlsLeft..(controlsLeft + 78f * density) &&
                                        point.y in controlsTop..(controlsTop + 40f * density)
                                    val panelLeft = left.coerceIn(0f, (surfaceWidth - 260f * density).coerceAtLeast(0f))
                                    val panelTop = (top - 310f * density).coerceAtLeast(8f * density)
                                    val insideExpandedPanel = expanded &&
                                        point.x in panelLeft..(panelLeft + 260f * density) &&
                                        point.y in panelTop..(panelTop + 360f * density)
                                    if (!insideAvatar && !insideAvatarControls && !insideExpandedPanel) {
                                        gazeX = ((point.x - (left + sizePx / 2f)) / (surfaceWidth * 0.52f).coerceAtLeast(1f)).coerceIn(-1f, 1f)
                                        gazeY = ((point.y - (top + sizePx / 2f)) / (surfaceHeight * 0.52f).coerceAtLeast(1f)).coerceIn(-1f, 1f)
                                        if (!fingerWasDown) {
                                            touchReaction = 4
                                            touchSequence++
                                        }
                                    }
                                    fingerWasDown = true
                                }
                            }
                        }
                    },
            ) {
                val avatarSize = (96f * avatarScale).dp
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
                                "KEU",
                                modifier = Modifier.weight(1f),
                                color = AiCyan,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                            )
                            MiniControl(if (voiceListening) "Ⅱ" else "MIC") { voiceToggleRequest++ }
                            MiniControl("⌄") { expanded = false }
                            MiniControl("×") { dismissed = true; expanded = false }
                        }
                        HologramFace(
                            size = (154f * avatarScale).dp,
                            pulse = pulse,
                            emotion = emotion,
                            gazeX = gazeX,
                            gazeY = gazeY,
                            touchReaction = touchReaction,
                            onTouch = { position, width, height, doubleTap ->
                                reactToAvatarTouch(position, width, height, doubleTap)
                            },
                        )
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
                            .pointerInput(maxWidth, maxHeight, avatarSize, avatarScale) {
                                detectTransformGestures { centroid, pan, zoom, _ ->
                                    avatarScale = (avatarScale * zoom).coerceIn(0.65f, 2.1f)
                                    avatarX = ((if (avatarX.isNaN()) startX else avatarX) + pan.x)
                                        .coerceIn(0f, (maxWidthPx - avatarSizePx).coerceAtLeast(0f))
                                    avatarY = ((if (avatarY.isNaN()) startY else avatarY) + pan.y)
                                        .coerceIn(0f, (maxHeightPx - avatarSizePx).coerceAtLeast(0f))
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        HologramFace(
                            size = avatarSize,
                            pulse = pulse,
                            emotion = emotion,
                            gazeX = gazeX,
                            gazeY = gazeY,
                            touchReaction = touchReaction,
                            onTouch = { _, _, _, _ ->
                                // Avatar tap only reveals controls; it is not a screen-gaze event.
                                controlsVisible = !controlsVisible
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
                                bubbleMessage,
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
private fun HologramFace(
    size: Dp,
    pulse: Float,
    emotion: KeuEmotion,
    gazeX: Float,
    gazeY: Float,
    touchReaction: Int,
    onTouch: (Offset, Float, Float, Boolean) -> Unit,
) {
    // Transparent canvas: show only Keu's 3D avatar, without a circular/square frame.
    Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
        AndroidView(
            factory = { context -> KeuHologram3DView(context) },
            update = { view -> view.updateState(emotion == KeuEmotion.SPEAKING, emotion.ordinal, pulse, gazeX, gazeY, touchReaction) },
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(size) {
                    detectTapGestures(
                        onTap = { onTouch(it, this.size.width.toFloat(), this.size.height.toFloat(), false) },
                        onDoubleTap = { onTouch(it, this.size.width.toFloat(), this.size.height.toFloat(), true) },
                    )
                },
        )
    }
}

private fun Dp.toPx(density: androidx.compose.ui.unit.Density): Float = with(density) { this@toPx.toPx() }
