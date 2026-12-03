/*
 * KeuMusic (2026) | Modified work by MuwMix
 * KeuMusic IA | Isolated visual-only hologram
 * GPL-3.0 License
 */
package moe.rukamori.archivetune.ui.ai

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.constants.KeuMusicAiVisualEnabledKey
import moe.rukamori.archivetune.ui.PlayerViewModel
import moe.rukamori.archivetune.ui.ai.engine.KeuElevenLabsTtsEngine
import moe.rukamori.archivetune.ui.ai.engine.KeuOfflineTtsEngine
import moe.rukamori.archivetune.utils.dataStore
import kotlin.math.roundToInt

private val VisualKeuCyan = Color(0xFF00D9FF)
private val VisualKeuPanel = Color(0xE9081B2B)

/**
 * Host for the isolated hologram preview.
 *
 * This component deliberately has no dependency on KeuMusicAiConversation,
 * microphone permissions, speech recognition, TTS, network or AI providers.
 */
@Composable
fun KeuMusicAiVisualOverlayHost(playerViewModel: PlayerViewModel) {
    val context = LocalContext.current
    val preferences by context.dataStore.data.collectAsState(initial = androidx.datastore.preferences.core.emptyPreferences())
    val enabled = preferences[KeuMusicAiVisualEnabledKey] ?: false

    if (enabled) {
        KeuMusicAiVisualOverlay(playerViewModel = playerViewModel)
    }
}

@Composable
private fun KeuMusicAiVisualOverlay(playerViewModel: PlayerViewModel) {
    val context = LocalContext.current
    var dismissed by rememberSaveable { mutableStateOf(false) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var avatarX by rememberSaveable { mutableFloatStateOf(Float.NaN) }
    var avatarY by rememberSaveable { mutableFloatStateOf(Float.NaN) }
    var avatarScale by rememberSaveable { mutableFloatStateOf(1f) }
    var videoPlaybackActive by rememberSaveable { mutableStateOf(false) }
    var speaking by rememberSaveable { mutableStateOf(false) }
    var voiceJob by remember { mutableStateOf<Job?>(null) }
    var voiceStatus by rememberSaveable { mutableStateOf("Voz pronta para teste") }
    val scope = rememberCoroutineScope()
    // Keep hologram startup visual-only. Construct audio engines only after an explicit voice test.
    val voiceEngine = remember(context) {
        lazy(LazyThreadSafetyMode.NONE) { KeuElevenLabsTtsEngine(context.applicationContext) }
    }
    val offlineVoiceEngine = remember(context) {
        lazy(LazyThreadSafetyMode.NONE) { KeuOfflineTtsEngine(context.applicationContext) }
    }

    DisposableEffect(Unit) {
        onDispose {
            if (voiceEngine.isInitialized()) voiceEngine.value.stop()
            if (offlineVoiceEngine.isInitialized()) offlineVoiceEngine.value.release()
        }
    }

    LaunchedEffect(playerViewModel) {
        while (true) {
            videoPlaybackActive = playerViewModel.hasActiveVideoPlayback()
            if (videoPlaybackActive && (speaking || voiceJob?.isActive == true)) {
                voiceJob?.cancel()
                voiceJob = null
                if (voiceEngine.isInitialized()) voiceEngine.value.stop()
                speaking = false
                voiceStatus = "Voz pausada durante vídeo"
            }
            delay(300)
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "keuVisualOnlyPulse")
    val pulse by pulseTransition.animateFloat(
        initialValue = 0.42f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_700),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "keuVisualOnlyPulseAlpha",
    )

    if (dismissed || videoPlaybackActive) return

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val density = androidx.compose.ui.platform.LocalDensity.current
        val maxWidthPx = with(density) { maxWidth.toPx() }
        val maxHeightPx = with(density) { maxHeight.toPx() }
        val panelWidth = ((if (expanded) 204f else 124f) * avatarScale).dp
        val panelHeight = ((if (expanded) 282f else 174f) * avatarScale).dp
        val panelWidthPx = with(density) { panelWidth.toPx() }
        val panelHeightPx = with(density) { panelHeight.toPx() }
        val marginPx = with(density) { 14.dp.toPx() }
        val startX = if (avatarX.isNaN()) (maxWidthPx - panelWidthPx - marginPx).coerceAtLeast(0f) else avatarX
        val startY = if (avatarY.isNaN()) (maxHeightPx - panelHeightPx - with(density) { 88.dp.toPx() }).coerceAtLeast(0f) else avatarY

        Column(
            modifier = Modifier
                .offset { IntOffset(startX.roundToInt(), startY.roundToInt()) }
                .size(width = panelWidth, height = panelHeight)
                .clip(RoundedCornerShape(22.dp))
                .background(Brush.linearGradient(listOf(VisualKeuPanel, Color(0xE90B2940))))
                .border(1.dp, VisualKeuCyan.copy(alpha = 0.62f), RoundedCornerShape(22.dp))
                .pointerInput(maxWidth, maxHeight, expanded) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        avatarX = ((if (avatarX.isNaN()) startX else avatarX) + dragAmount.x)
                            .coerceIn(0f, (maxWidthPx - panelWidthPx).coerceAtLeast(0f))
                        avatarY = ((if (avatarY.isNaN()) startY else avatarY) + dragAmount.y)
                            .coerceIn(0f, (maxHeightPx - panelHeightPx).coerceAtLeast(0f))
                    }
                }
                .pointerInput(expanded, maxWidth, maxHeight) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        avatarScale = (avatarScale * zoom).coerceIn(0.72f, 1.65f)
                        avatarX = ((if (avatarX.isNaN()) startX else avatarX) + pan.x)
                            .coerceIn(0f, (maxWidthPx - panelWidthPx).coerceAtLeast(0f))
                        avatarY = ((if (avatarY.isNaN()) startY else avatarY) + pan.y)
                            .coerceIn(0f, (maxHeightPx - panelHeightPx).coerceAtLeast(0f))
                    }
                }
                .padding(horizontal = 7.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().height(25.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End,
            ) {
                Text(
                    text = "KEU • VISUAL",
                    modifier = Modifier.weight(1f),
                    color = VisualKeuCyan,
                    style = MaterialTheme.typography.labelSmall,
                )
                Text(
                    text = if (expanded) "−" else "＋",
                    modifier = Modifier.padding(horizontal = 7.dp).clickable {
                        expanded = !expanded
                        avatarX = Float.NaN
                        avatarY = Float.NaN
                    },
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "×",
                    modifier = Modifier.padding(horizontal = 5.dp).clickable { dismissed = true },
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                )
            }

            Box(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                // Mount the native OpenGL hologram only while this preview is visible.
                // If Android cannot create the GL surface, keep the app usable with a text fallback.
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { viewContext ->
                        runCatching { KeuHologram3DView(viewContext) }.getOrElse {
                            android.widget.TextView(viewContext).apply {
                                text = "Keu IA"
                                gravity = android.view.Gravity.CENTER
                                setTextColor(android.graphics.Color.WHITE)
                                textSize = 14f
                            }
                        }
                    },
                    update = { view ->
                        (view as? KeuHologram3DView)?.updateState(
                            speaking = speaking,
                            emotion = if (speaking) 1 else 0,
                            pulse = pulse,
                            gazeX = 0f,
                            gazeY = 0f,
                            touchReaction = 0,
                        )
                    },
                )
            }

            Button(
                onClick = {
                    if (speaking || voiceJob?.isActive == true) {
                        voiceJob?.cancel()
                        voiceJob = null
                        if (voiceEngine.isInitialized()) voiceEngine.value.stop()
                        speaking = false
                        voiceStatus = "Voz interrompida"
                    } else {
                        voiceJob = scope.launch {
                            voiceStatus = "Conectando à voz oficial..."
                            val greeting = "Olá! Sou o KeuMusic, mas pode me chamar de Keu. Fui criado por Cleudeson Soares. Estou pronto para ajudar você a aproveitar sua música."
                            val onVoiceStart = {
                                speaking = true
                                voiceStatus = "Keu está falando"
                            }
                            val onVoiceDone = {
                                speaking = false
                                voiceStatus = "Resposta de voz concluída"
                            }
                            try {
                                voiceEngine.value.speak(
                                    text = greeting,
                                    onStart = onVoiceStart,
                                    onDone = {
                                        onVoiceDone()
                                        voiceStatus = "Voz oficial concluída"
                                    },
                                )
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (cloudError: Exception) {
                                voiceStatus = "Voz online indisponível • preparando alternativa offline..."
                                try {
                                    offlineVoiceEngine.value.initialize { status -> voiceStatus = status }
                                    offlineVoiceEngine.value.speak(
                                        text = greeting,
                                        onStart = onVoiceStart,
                                        onDone = onVoiceDone,
                                    )
                                    voiceStatus = "Keu falando • voz masculina offline pt-BR"
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (offlineError: Throwable) {
                                    speaking = false
                                    val detail = (offlineError.message ?: offlineError.javaClass.simpleName).take(105)
                                    voiceStatus = "Voz indisponível: $detail"
                                }
                            } finally {
                                speaking = false
                                voiceJob = null
                            }
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().height(32.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = VisualKeuCyan,
                    contentColor = Color(0xFF03111C),
                ),
            ) {
                Text(
                    text = if (speaking) "Parar voz" else "Ouvir voz do Keu",
                    style = MaterialTheme.typography.labelMedium,
                )
            }

            Text(
                text = voiceStatus,
                color = if (speaking) VisualKeuCyan else Color.White.copy(alpha = 0.78f),
                style = MaterialTheme.typography.labelSmall,
                maxLines = 2,
            )

            Text(
                text = if (expanded) "KeuMusic • Assistente visual" else "KEUMUSIC",
                color = VisualKeuCyan.copy(alpha = 0.92f),
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}
