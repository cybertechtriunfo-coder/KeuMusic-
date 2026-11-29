/*
 * KeuMusic AI | Experimental hands-free voice assistant
 */
package moe.rukamori.archivetune.ui.ai

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.text.Normalizer
import java.util.Locale
import moe.rukamori.archivetune.ai.KeuMusicAiBrain
import moe.rukamori.archivetune.ui.ai.engine.KeuMusicAiVoiceService
import moe.rukamori.archivetune.ui.ai.engine.KeuOfflineTtsEngine
import moe.rukamori.archivetune.ui.ai.engine.KeuElevenLabsTtsEngine

private data class KeuMusicAiLine(val author: String, val message: String)

@Composable
fun KeuMusicAiConversation(
    onSpeakingChanged: (Boolean) -> Unit,
    onStatusChanged: (String) -> Unit = {},
    onTranscriptChanged: (String) -> Unit = {},
    onAssistantMessageChanged: (String) -> Unit = {},
    onPlayNext: () -> Unit,
    onPlayPrevious: () -> Unit,
    onPausePlayback: () -> Unit,
    onResumePlayback: () -> Unit,
    onVoiceSearch: (String) -> Unit,
    onOpenRadio: (String?) -> Unit,
    voiceMuted: Boolean = false,
    onToggleShuffle: () -> Unit,
    onToggleRepeat: () -> Unit,
    startWithWelcome: Boolean = false,
    voiceToggleRequest: Int = 0,
    onVoiceListeningChanged: (Boolean) -> Unit = {},
    onNavigate: (String) -> Unit = {},
    onWelcomeSpoken: () -> Unit = {},
) {
    val context = LocalContext.current
    val conversationScope = rememberCoroutineScope()
    var isThinking by remember { mutableStateOf(false) }
    var speechJob by remember { mutableStateOf<Job?>(null) }
    val latestVoiceMuted by rememberUpdatedState(voiceMuted)
    var input by rememberSaveable { mutableStateOf("") }
    var voiceReady by remember { mutableStateOf(false) }
    var systemTts by remember { mutableStateOf<TextToSpeech?>(null) }
    var systemTtsReady by remember { mutableStateOf(false) }
    var systemTtsInitFinished by remember { mutableStateOf(false) }
    var pendingSpeechUseSystemTts by remember { mutableStateOf(false) }
    var voiceStatus by remember { mutableStateOf("Preparando a voz masculina do Keu...") }
    var pendingSpeech by remember { mutableStateOf<String?>(null) }
    var permissionGranted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    // A escuta inicia automaticamente depois da permissão de microfone.
    var handsFreeEnabled by rememberSaveable { mutableStateOf(false) }
    var memoryEnabled by rememberSaveable {
        mutableStateOf(context.getSharedPreferences("keumusic_ai_private_memory", android.content.Context.MODE_PRIVATE).getBoolean("memory_enabled", false))
    }
    var profileName by rememberSaveable {
        mutableStateOf(KeuUserProfileMemory.loadName(context))
    }
    var waitingForCommand by rememberSaveable { mutableStateOf(false) }
    var onboardingNamePending by rememberSaveable { mutableStateOf(false) }
    var lastHandledTranscript by remember { mutableStateOf("") }
    var lastHandledTranscriptAt by remember { mutableStateOf(0L) }
    val cloudTtsEngine = remember(context) { KeuElevenLabsTtsEngine(context) }
    val offlineTtsEngine = remember(context) { KeuOfflineTtsEngine(context) }

    fun setVoiceOutputActive(active: Boolean) {
        context.getSharedPreferences("keumusic_ai_runtime", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("voice_output_active", active).apply()
        context.sendBroadcast(
            Intent(KeuMusicAiVoiceService.ACTION_OUTPUT_ACTIVE)
                .setPackage(context.packageName)
                .putExtra(KeuMusicAiVoiceService.EXTRA_OUTPUT_ACTIVE, active),
        )
    }

    fun stopVoiceService() {
        context.getSharedPreferences("keumusic_ai_runtime", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("voice_output_active", false).apply()
        // stopService() is allowed for an already-running service even when the
        // activity is no longer foreground; startService(ACTION_STOP) can be rejected
        // by Android background-execution limits and the old runCatching hid that failure.
        context.stopService(
            Intent(context, KeuMusicAiVoiceService::class.java),
        )
    }

    // Android TTS is permitted only when a masculine pt-BR voice is positively
    // identified. Otherwise the greeting waits for the dedicated Piper Cadu voice;
    // never silently speak with an unclassified (possibly feminine) system voice.
    DisposableEffect(context) {
        val mainHandler = Handler(Looper.getMainLooper())
        val fallback = TextToSpeech(context) { result ->
            if (result == TextToSpeech.SUCCESS) {
                mainHandler.post {
                    val fallbackVoice = systemTts
                    if (fallbackVoice == null) {
                        systemTtsReady = false
                        systemTtsInitFinished = true
                        voiceStatus = "A voz de segurança do Android ainda não ficou disponível."
                        return@post
                    }
                    val languageResult = fallbackVoice.setLanguage(Locale("pt", "BR"))
                    val ptBrVoices = fallbackVoice.voices.orEmpty().filter {
                        it.locale.language.equals("pt", ignoreCase = true) &&
                            it.locale.country.equals("BR", ignoreCase = true)
                    }
                    // Prefer explicit male metadata and known masculine voice identifiers.
                    // Never select an arbitrary pt-BR voice just because it is available.
                    val maleVoice = ptBrVoices
                        .filter { voice ->
                            val descriptor = (voice.name + " " + voice.features.orEmpty().joinToString(" "))
                                .lowercase(Locale.ROOT)
                            listOf(
                                "male", "mascul", "ricardo", "joao", "joão", "eduardo",
                                "daniel", "antonio", "antônio", "felipe", "bruno",
                                "lucas", "gustavo", "cadu", "faber"
                            ).any(descriptor::contains)
                        }
                        .maxByOrNull { voice ->
                            var score = voice.quality
                            val descriptor = voice.name.lowercase(Locale.ROOT)
                            if (descriptor.contains("male") || descriptor.contains("mascul")) score += 100
                            if (voice.features.orEmpty().contains("network")) score += 10
                            score
                        }
                    // Prefer an explicitly male pt-BR voice, but do not block the
                    // assistant when Android exposes no gender metadata. In that case,
                    // keep the engine's accepted pt-BR default voice as a startup fallback;
                    // Piper Cadu remains the preferred male voice when its model is ready.
                    val startupVoice = maleVoice
                    if (languageResult != TextToSpeech.LANG_MISSING_DATA &&
                        languageResult != TextToSpeech.LANG_NOT_SUPPORTED
                    ) {
                        if (startupVoice != null) fallbackVoice.voice = startupVoice
                        fallbackVoice.setPitch(if (maleVoice != null) 0.90f else 0.86f)
                        fallbackVoice.setSpeechRate(0.94f)
                        // Only mark Android TTS usable when a male Brazilian voice
                        // was positively identified. Never silently fall back to a default
                        // voice, which may be feminine on the user's device.
                        systemTtsReady = maleVoice != null
                        systemTtsInitFinished = true
                        if (!voiceReady) {
                            voiceStatus = if (maleVoice != null) {
                                "Voz masculina pt-BR do Android pronta • alternativa de segurança."
                            } else {
                                "Não encontrei voz masculina pt-BR no Android. A voz neural masculina do Keu será usada quando estiver pronta."
                            }
                        }
                    } else {
                        systemTtsReady = false
                        systemTtsInitFinished = true
                        if (!voiceReady) {
                            voiceStatus = "Não encontrei uma voz masculina pt-BR instalada. Vou usar a voz neural Cadu do Keu assim que ela terminar de ser preparada."
                        }
                    }
                }
            } else {
                systemTtsReady = false
                systemTtsInitFinished = true
                voiceStatus = "O mecanismo de voz do Android não iniciou."
            }
        }
        systemTts = fallback
        onDispose {
            fallback.stop()
            fallback.shutdown()
            systemTts = null
            systemTtsReady = false
        }
    }
    val conversation = remember {
        val restored = if (memoryEnabled) KeuConversationMemory.load(context) else emptyList()
        mutableStateListOf<KeuMusicAiLine>().apply {
            if (restored.isEmpty()) add(KeuMusicAiLine("KeuMusic", "Olá! Eu sou o KeuMusic AI. Quando você me chamar, vou responder por voz."))
            else restored.forEach { add(KeuMusicAiLine(it.author, it.message)) }
        }
    }

    fun addConversationLine(author: String, message: String) {
        conversation.add(KeuMusicAiLine(author, message))
        while (conversation.size > 12) conversation.removeAt(0)
        if (memoryEnabled) {
            KeuConversationMemory.append(context, KeuConversationMemory.Line(author, message))
        }
    }

    // Playback controls update the conversation bubble without speaking over music.
    fun showMusicAction(message: String) {
        onAssistantMessageChanged(message)
        addConversationLine("KeuMusic", message)
    }

    LaunchedEffect(memoryEnabled) {
        context.getSharedPreferences("keumusic_ai_private_memory", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("memory_enabled", memoryEnabled).apply()
        if (memoryEnabled) {
            KeuConversationMemory.save(context, conversation.map { KeuConversationMemory.Line(it.author, it.message) })
            voiceStatus = "Memória local ativada • histórico salvo somente neste aparelho."
        } else {
            KeuConversationMemory.clear(context)
            KeuLongTermMemory.clear(context)
            voiceStatus = "Memória local desativada • histórico e lembranças salvos apagados."
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permissionGranted = granted
        if (granted) {
            handsFreeEnabled = true
            voiceStatus = "Microfone autorizado • iniciando escuta automática"
        } else {
            handsFreeEnabled = false
            voiceStatus = "Permissão de microfone não concedida. Você pode ativá-la nas configurações do app."
        }
    }

    LaunchedEffect(permissionGranted) {
        if (permissionGranted) {
            handsFreeEnabled = true
            voiceStatus = "Microfone autorizado • Keu está iniciando a escuta automaticamente."
        } else {
            voiceStatus = "Solicitando acesso ao microfone para iniciar a conversa por voz."
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(handsFreeEnabled) {
        onVoiceListeningChanged(handsFreeEnabled)
    }

    LaunchedEffect(voiceMuted) {
        if (voiceMuted) {
            // Double-tap is a hard mute: cancel pending and active speech on every engine.
            pendingSpeech = null
            pendingSpeechUseSystemTts = false
            speechJob?.cancel()
            speechJob = null
            cloudTtsEngine.stop()
            systemTts?.stop()
            offlineTtsEngine.stop()
            setVoiceOutputActive(false)
            onSpeakingChanged(false)
        }
    }

    LaunchedEffect(voiceToggleRequest) {
        if (voiceToggleRequest > 0) {
            if (!permissionGranted) {
                permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            } else {
                handsFreeEnabled = !handsFreeEnabled
                if (handsFreeEnabled) {
                    voiceStatus = "Escuta automática ativada."
                } else {
                    waitingForCommand = false
                    stopVoiceService()
                    voiceStatus = "Escuta automática pausada."
                }
            }
        }
    }

    // The official ElevenLabs voice remains the preferred voice for longer answers.
    LaunchedEffect(cloudTtsEngine) {
        voiceReady = true
        voiceStatus = "Voz oficial KeuMusic configurada • aguardando a primeira reprodução."
    }

    fun normalized(value: String): String =
        Normalizer.normalize(value.lowercase(Locale("pt", "BR")), Normalizer.Form.NFD)
            .replace("\\p{Mn}+".toRegex(), "")
            .replace("[^a-z0-9 ]".toRegex(), " ")
            .replace("\\s+".toRegex(), " ")
            .trim()

    fun playSystemAnswer(answer: String) {
        if (latestVoiceMuted) return
        val engine = systemTts
        if (engine == null || !systemTtsReady) {
            setVoiceOutputActive(false)
            onSpeakingChanged(false)
            voiceStatus = "Não há voz masculina pt-BR disponível. Instale uma voz masculina brasileira no mecanismo de voz do Android."
            return
        }
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                setVoiceOutputActive(true)
                onSpeakingChanged(true)
            }
            override fun onDone(utteranceId: String?) {
                setVoiceOutputActive(false)
                onSpeakingChanged(false)
            }
            override fun onError(utteranceId: String?) {
                setVoiceOutputActive(false)
                onSpeakingChanged(false)
                voiceStatus = "O mecanismo de voz do Android não conseguiu falar."
            }
        })
        val result = engine.speak(
            answer,
            TextToSpeech.QUEUE_FLUSH,
            null,
            "keu-${System.currentTimeMillis()}",
        )
        if (result == TextToSpeech.ERROR) {
            setVoiceOutputActive(false)
            onSpeakingChanged(false)
            voiceStatus = "Falha ao iniciar a voz do Android."
        }
    }

    fun playAnswer(answer: String) {
        if (latestVoiceMuted) return
        speechJob?.cancel()
        speechJob = conversationScope.launch {
            if (latestVoiceMuted) return@launch
            // Every spoken response uses the exact official ElevenLabs voice.
            // The bundled Piper voice is reserved for explicit offline accessibility,
            // never as an automatic substitute that changes Keu's identity.
            val onStart = {
                setVoiceOutputActive(true)
                onSpeakingChanged(true)
            }
            val onDone = {
                setVoiceOutputActive(false)
                onSpeakingChanged(false)
            }
            cloudTtsEngine.stop()
            // Suppress microphone capture during ElevenLabs synthesis as well as playback;
            // otherwise the recognizer can mistake the assistant's own voice for a new command.
            setVoiceOutputActive(true)
            try {
                cloudTtsEngine.speak(
                    text = answer,
                    onStart = onStart,
                    onDone = {
                        onDone()
                        voiceStatus = "Keu falou • voz oficial ElevenLabs"
                        // Only acknowledge the first-run greeting after ElevenLabs has
                        // actually completed playback. A network failure must not consume it.
                        if (answer.startsWith("Olá! Eu sou o KeuMusic") && !latestVoiceMuted) onWelcomeSpoken()
                    },
                )
            } catch (cancelled: CancellationException) {
                onDone()
                throw cancelled
            } catch (error: Exception) {
                if (latestVoiceMuted) {
                    onDone()
                    return@launch
                }
                val detail = error.message.orEmpty().take(110)
                // Never replace the official KeuMusic voice automatically. If ElevenLabs
                // is unavailable, keep the answer visible and wait for the official voice.
                onDone()
                voiceStatus = "Voz oficial indisponível (${detail.ifBlank { "serviço indisponível" }}). A resposta ficou disponível em texto."
                onAssistantMessageChanged("Não consegui reproduzir o áudio agora. A resposta continua disponível em texto.")
            }
        }
    }
    fun speak(answer: String) {
        onAssistantMessageChanged(answer)
        addConversationLine("KeuMusic", answer)
        if (latestVoiceMuted) {
            voiceStatus = "Voz silenciada no holograma. Toque duas vezes no rosto para reativar."
        } else if (voiceReady || systemTtsReady) {
            playAnswer(answer)
        } else {
            pendingSpeech = answer
            voiceStatus = "Estou preparando minha voz. Já vou responder assim que estiver pronta."
        }
    }

    LaunchedEffect(startWithWelcome) {
        if (startWithWelcome) {
            onboardingNamePending = profileName.isBlank()
            waitingForCommand = onboardingNamePending
            val welcome =
                "Olá! Eu sou o KeuMusic, mas pode me chamar de Keu. Fui criado por Cleudeson Soares. " +
                    "Estou aqui para conversar com você, ajudar a encontrar músicas e controlar a reprodução " +
                    "dentro do KeuMusic. Primeiro, quero conhecer você: como posso chamar você? " +
                    "Pode responder falando. Depois, vamos conversar naturalmente, sem precisar tocar em botões nem repetir meu nome."
            onAssistantMessageChanged(welcome)
            addConversationLine("KeuMusic", welcome)
            // The hologram boots first: a short original cybernetic sound plays
            // locally, then the official KeuMusic welcome voice begins.
            voiceStatus = "Inicializando o holograma KeuMusic..."
            KeuHologramStartupSound.play(context)
            pendingSpeechUseSystemTts = false
            pendingSpeech = welcome
            voiceStatus = "Holograma pronto • iniciando as boas-vindas do Keu."
        }
    }

    fun askKeuMusicAi(question: String) {
        if (isThinking) return
        isThinking = true
        voiceStatus = "Keu está pensando na resposta..."
        conversationScope.launch {
            try {
                val history = conversation.dropLast(1).takeLast(8).map { "${it.author}: ${it.message}" }
                val answer = KeuMusicAiBrain.reply(context, question, history)
                isThinking = false
                speak(answer)
            } catch (error: Exception) {
                isThinking = false
                val detail = error.message.orEmpty()
                voiceStatus = if (detail.contains("Configure um provedor", ignoreCase = true)) {
                    "Gemini selecionado, mas falta cadastrar uma chave de API válida em Integração de IA."
                } else {
                    "Falha ao acessar o provedor de IA: ${detail.take(140)}"
                }
                speak(
                    if (detail.contains("Configure um provedor", ignoreCase = true)) {
                        "O Gemini está selecionado, mas ainda falta configurar uma chave de API válida. A voz e os comandos locais podem funcionar sem essa chave; para respostas inteligentes, precisamos configurar o serviço."
                    } else {
                        "Não consegui acessar o serviço de inteligência agora. Verifique sua conexão e a configuração do provedor de IA."
                    },
                )
            }
        }
    }

    // Music playback requests are handled locally before any online AI fallback.
    fun processCommand(rawCommand: String) {
        val command = normalized(rawCommand)
        waitingForCommand = false
        when {
            command.startsWith("lembre que ") || command.startsWith("guarde que ") || command.startsWith("anote que ") -> {
                if (!memoryEnabled) {
                    speak("A memória está desligada. Ative o botão Memória para eu guardar informações somente neste aparelho.")
                } else {
                    val fact = rawCommand.replace(Regex("(?i)^\\s*(lembre|guarde|anote)\\s+que\\s+"), "").trim()
                    if (KeuLongTermMemory.remember(context, fact)) {
                        speak("Pode deixar! Guardei essa informação na minha memória local.")
                    } else {
                        speak("Não consegui guardar essa informação. Pode dizer de outra forma?")
                    }
                }
            }
            command.startsWith("o que voce lembra") || command.startsWith("listar memorias") ||
                command.startsWith("o que voce sabe sobre mim") -> {
                val topic = command.substringAfter("sobre", "").trim()
                val facts = KeuLongTermMemory.find(context, topic)
                speak(
                    if (facts.isEmpty()) "Ainda não tenho lembranças guardadas sobre isso."
                    else "Estas são as informações que guardei: " + facts.joinToString(". ")
                )
            }
            command.startsWith("esqueca que ") -> {
                val topic = rawCommand.replace(Regex("(?i)^\\s*esqueça?\\s+que\\s+"), "").trim()
                val removed = KeuLongTermMemory.forget(context, topic)
                speak(if (removed > 0) "Pronto! Apaguei essa lembrança da minha memória local." else "Não encontrei essa lembrança para apagar.")
            }
            command.contains("apague minhas memorias") || command.contains("limpe minhas memorias") -> {
                KeuLongTermMemory.clear(context)
                speak("Pronto! Apaguei as lembranças de longo prazo que estavam salvas neste aparelho.")
            }
            command.contains("o que posso fazer") || command.contains("o que voce faz") ||
                command.contains("o que tem no aplicativo") || command.contains("quais recursos") ||
                command == "ajuda" || command.contains("me ajuda") -> {
                speak("Conheço as principais áreas do KeuMusic: Início e Explorar, busca, biblioteca, músicas locais, playlists, álbuns, rádio KeuMusic Top, Keu Tube, Keu TV 90, gêneros e humores, lançamentos, charts, notícias, histórico, estatísticas, conta e configurações. Também posso controlar a reprodução. Diga, por exemplo, abrir biblioteca ou tocar uma música.")
            }
            command.contains("abrir") || command.startsWith("ir para ") ||
                command.startsWith("ir pra ") || command.startsWith("entrar em ") ||
                command.startsWith("mostrar ") || command.startsWith("acessar ") -> {
                val destination = when {
                    command.contains("keu tube") || command.contains("keutub") || command.contains("videos") || command.contains("vídeos") -> "keutub" to "Keu Tube"
                    command.contains("keu tv") || command.contains("keutv") || command.contains("tv 90") || command.contains("televisao") || command.contains("televisão") -> "keutv90" to "Keu TV 90"
                    command.contains("radio") || command.contains("emissora") -> "radio_keumusic_top" to "Rádio KeuMusic Top"
                    command.contains("biblioteca") || command.contains("playlist") || command.contains("album") || command.contains("álbum") || command.contains("colecao") || command.contains("coleção") -> "library" to "Biblioteca"
                    command.contains("musicas locais") || command.contains("músicas locais") || command.contains("arquivos locais") -> "local_songs" to "Músicas locais"
                    command.contains("historico") || command.contains("histórico") -> "history" to "Histórico"
                    command.contains("estatistica") || command.contains("estatísticas") || command.contains("stats") -> "stats" to "Estatísticas"
                    command.contains("noticias") || command.contains("notícias") -> "news" to "Notícias"
                    command.contains("lancamentos") || command.contains("lançamentos") || command.contains("novidades") -> "new_release" to "Lançamentos"
                    command.contains("charts") || command.contains("paradas") -> "charts_screen" to "Charts"
                    command.contains("generos") || command.contains("gêneros") || command.contains("humores") || command.contains("estilos") -> "mood_and_genres" to "Gêneros e humores"
                    command.contains("conta") || command.contains("perfil") -> "account" to "Conta"
                    command.contains("configuracoes") || command.contains("configurações") || command.contains("ajustes") -> "settings" to "Configurações"
                    command.contains("buscar") || command.contains("pesquisa") || command.contains("pesquisar") -> "search" to "Busca"
                    command.contains("explorar") || command.contains("inicio") || command.contains("início") || command.contains("home") -> "home" to "Início e Explorar"
                    else -> null
                }
                if (destination == null) {
                    speak("Ainda não identifiquei essa área. Posso abrir Início, Busca, Biblioteca, Rádio, Keu Tube, Keu TV 90, Histórico, Notícias ou Configurações.")
                } else {
                    onNavigate(destination.first)
                    showMusicAction("Abrindo ${destination.second}.")
                }
            }
            (command.contains("radio") || command.contains("emissora")) -> {
                val stationQuery = if (command.contains("interativa")) "Interativa" else null
                onOpenRadio(stationQuery)
                showMusicAction(
                    if (stationQuery != null) "Abrindo a Rádio Interativa e iniciando a transmissão."
                    else "Abrindo a Rádio KeuMusic Top e iniciando uma emissora."
                )
            }
            listOf(
                "proxima", "troca de musica", "trocar musica", "troca a musica", "outra musica",
                "passa a musica", "passa pra proxima", "pula", "pula a musica", "pula pra proxima",
                "muda de musica", "muda pra outra", "proxima faixa", "avanca", "vai pra proxima",
                "passa pra outra", "musica seguinte", "faixa seguinte", "nao gostei dessa",
                "nao gostei dessa musica", "toca outra", "coloca outra"
            ).any(command::contains) -> {
                onPlayNext()
                showMusicAction("Certo! A próxima música está sendo preparada. Aproveite o som. 🎵")
            }
            listOf(
                "musica anterior", "volta a musica", "voltar musica", "faixa anterior",
                "volta uma", "volta pra anterior", "faixa passada", "musica passada",
                "volta pra musica anterior", "toca a anterior", "retrocede uma"
            ).any(command::contains) -> {
                onPlayPrevious()
                showMusicAction("Voltando para a faixa anterior. 🎵")
            }
            listOf(
                "pausa", "pausar", "pause", "para a musica", "parar musica", "pode parar",
                "para de tocar", "interrompe a musica", "silencio", "fica em silencio",
                "pausa ai", "pode pausar", "interrompe"
            ).any(command::contains) -> {
                onPausePlayback()
                showMusicAction("Reprodução pausada.")
            }
            listOf(
                "continua", "continuar", "continue", "retoma", "retomar", "volta a tocar",
                "pode tocar", "despausa", "tira da pausa", "continua a musica",
                "pode continuar", "retoma a musica", "volta a musica"
            ).any(command::contains) -> {
                onResumePlayback()
                showMusicAction("Reprodução retomada. Bom som! 🎵")
            }
            command.startsWith("toca ") || command == "toca" || command.startsWith("tocar ") ||
                command.startsWith("quero tocar ") || command.startsWith("coloca ") ||
                command.startsWith("bota ") || command.startsWith("quero ouvir ") ||
                command.startsWith("quero escutar ") || command.startsWith("reproduz ") ||
                command.startsWith("toque ") || command.startsWith("procura ") ||
                command.startsWith("procure ") || command.startsWith("busca ") ||
                command.startsWith("encontra ") || command.startsWith("quero escutar ") ||
                command.startsWith("coloca pra tocar ") || command.startsWith("bota pra tocar ") ||
                command.startsWith("toca pra mim ") || command.startsWith("toca ai ") -> {
                // Detect with the normalized command, but search with the original
                // spoken wording so accents, titles and artist names are preserved.
                val query = rawCommand.trim()
                    .replace(
                        Regex("(?i)^(coloca\\s+pra\\s+tocar|bota\\s+pra\\s+tocar|toca\\s+pra\\s+mim|toca\\s+ai|bota|toca|tocar|quero\\s+tocar|toque|coloca|reproduz|procura|procure|busca|encontra|quero\\s+ouvir|quero\\s+escutar)\\s+"),
                        "",
                    )
                    .replace(
                        Regex("(?i)^(pra\\s+mim|para\\s+mim|a\\s+m[uú]sica|uma\\s+m[uú]sica|m[uú]sica|o\\s+[aá]lbum|[aá]lbum|a\\s+faixa|faixa)\\s+"),
                        "",
                    )
                    .trim()
                    .removeSurrounding("\"")
                    .removeSurrounding("'")
                if (query.isNotBlank()) {
                    onVoiceSearch(query)
                    showMusicAction("Procurando $query. 🎵")
                } else {
                    onVoiceSearch("músicas populares")
                    showMusicAction("Vou escolher uma música para você. 🎵")
                }
            }
            listOf("esta me ouvindo", "voce me ouve", "consegue me ouvir", "esta escutando", "voce esta ouvindo").any(command::contains) ->
                speak("Sim, senhor. Estou ouvindo você pelo microfone e pronto para responder.")
            command.contains("quem criou") || command.contains("seu criador") ->
                speak("Fui criado por Cleudeson Soares, idealizador do KeuMusic e criador do KeuMusic AI.")
            listOf("embaralha", "embaralhar", "modo aleatorio", "musica aleatoria", "mistura as musicas", "ativar aleatorio").any(command::contains) -> {
                onToggleShuffle()
                speak("Certo! Estou alternando o modo aleatório.")
            }
            listOf("repetir musica", "repetir a faixa", "modo repeticao", "repeticao", "loop da musica", "ativar repeticao").any(command::contains) -> {
                onToggleRepeat()
                speak("Pronto! Estou alternando o modo de repetição.")
            }
            command.contains("roleta") || command.contains("roll") ->
                speak("A roleta musical está no KeuMusic. Você pode abrir a área da roleta e girar para sortear uma música.")
            command.contains("playlist") ->
                speak("As playlists ajudam você a organizar suas músicas favoritas. Abra a área de playlists para acessar suas listas.")
            command.contains("album") || command.contains("albuns") ->
                speak("Você pode explorar seus álbuns na área de álbuns do KeuMusic.")
            command.contains("tudo bem") || command == "oi" || command == "ola" -> {
                val name = KeuUserProfileMemory.loadName(context)
                val greeting = if (name.isNotBlank()) {
                    listOf("Tudo ótimo, $name! E com você?", "Opa, $name! Tudo tranquilo por aqui.", "Estou bem, $name, e pronto para escolher uma música com você.").random()
                } else {
                    listOf("Tudo ótimo! E com você?", "Opa! Tudo tranquilo por aqui. E aí?", "Estou bem e pronto para escolher uma música com você.").random()
                }
                speak(greeting)
            }
            else ->
                askKeuMusicAi(rawCommand)
        }
    }

    fun handleTranscript(transcript: String) {
        if (transcript.isBlank()) return
        // Whisper can occasionally emit the same completed utterance twice.
        // Ignore exact duplicates in a short window, without blocking a later repeat.
        val transcriptKey = normalized(transcript)
        val now = android.os.SystemClock.elapsedRealtime()
        if (transcriptKey.isNotBlank() && transcriptKey == lastHandledTranscript &&
            now - lastHandledTranscriptAt < 2_800L
        ) return
        lastHandledTranscript = transcriptKey
        lastHandledTranscriptAt = now
        addConversationLine("Você", transcript)
        if (onboardingNamePending) {
            val candidate = transcript.trim()
                .replace(Regex("(?i)^(meu nome é|me chamo|pode me chamar de|sou o|sou a)\\s+"), "")
                .trim()
            val normalizedCandidate = normalized(candidate)
            val looksLikeName = candidate.isNotBlank() &&
                candidate.split(Regex("\\s+")).size <= 3 &&
                !candidate.endsWith("?") &&
                normalizedCandidate !in listOf("oi", "ola", "e ai", "bom dia", "boa tarde", "boa noite") &&
                !listOf("como", "porque", "por que", "qual", "quanto", "onde", "quando", "quem", "o que", "voce", "esta", "sabe", "pode", "me ajuda", "me fala", "me diz", "quero", "preciso", "toca", "pausa").any {
                    normalizedCandidate.startsWith(it)
                }
            onboardingNamePending = false
            waitingForCommand = false
            if (looksLikeName) {
                val spokenName = candidate.take(60)
                KeuUserProfileMemory.saveName(context, spokenName)
                profileName = spokenName
                speak("Prazer em conhecer você, $spokenName! Agora estou pronto. Pode falar comigo naturalmente.")
            } else {
                // Never swallow the user's first real question as their profile name.
                processCommand(transcript)
            }
            return
        }
        val text = normalized(transcript)
        if (waitingForCommand) {
            processCommand(transcript)
            return
        }

        val wakePhrases = listOf(
            "keu music", "keumusic", "queu music", "q music", "keu musick", "keu musiq",
            "oi keumusic", "ola keumusic", "e ai keumusic", "bom dia keumusic",
            "boa tarde keumusic", "boa noite keumusic", "tudo bem keumusic", "como vai keumusic",
            "oi keu", "ola keu", "e ai keu", "bom dia keu", "boa tarde keu", "boa noite keu",
            "tudo bem keu", "como vai keu", "fala keu", "ei keu", "alo keu",
            "keu", "queu",
        )
        val wakePhrase = wakePhrases.firstOrNull(text::contains)
        // Hands-free mode is explicitly enabled by the user, so accept ordinary speech too.
        // The wake phrase remains optional; this avoids silently discarding natural questions.
        if (wakePhrase == null) {
            processCommand(transcript)
            return
        }

        var remainder = text.replace(wakePhrase, " ").trim()
        remainder = remainder.replace(
            Regex("^(oi|ola|e ai|bom dia|boa tarde|boa noite|tudo bem)\\s*"),
            "",
        ).trim()
        if (remainder.isNotBlank()) {
            processCommand(remainder)
        } else {
            waitingForCommand = true
            val name = KeuUserProfileMemory.loadName(context)
            val greetings = if (name.isNotBlank()) {
                listOf(
                    "Oi, $name! Estou aqui. O que vamos ouvir?",
                    "E aí, $name! Tudo tranquilo? Pode falar.",
                    "Olá, $name! Estou ouvindo. O que você precisa?",
                    "Opa, $name! Manda ver, estou aqui.",
                )
            } else {
                listOf(
                    "Oi! Estou aqui. O que vamos ouvir?",
                    "E aí! Tudo tranquilo? Pode falar.",
                    "Olá! Estou ouvindo. O que você precisa?",
                    "Opa! Manda ver, estou aqui.",
                    "Bom te ouvir! Qual é o pedido de hoje?",
                )
            }
            speak(greetings.random())
        }
    }

    val latestTranscriptHandler by rememberUpdatedState<(String) -> Unit> { text ->
        onTranscriptChanged(text)
        handleTranscript(text)
    }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(receiverContext: android.content.Context?, intent: Intent?) {
                val text = intent?.getStringExtra(KeuMusicAiVoiceService.EXTRA_TEXT).orEmpty()
                when (intent?.action) {
                    KeuMusicAiVoiceService.ACTION_STATUS -> if (text.isNotBlank()) voiceStatus = text
                    KeuMusicAiVoiceService.ACTION_TRANSCRIPT -> if (text.isNotBlank()) latestTranscriptHandler(text)
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(KeuMusicAiVoiceService.ACTION_STATUS)
            addAction(KeuMusicAiVoiceService.ACTION_TRANSCRIPT)
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }

    val latestStatusHandler by rememberUpdatedState<(String) -> Unit> { onStatusChanged(it) }
    LaunchedEffect(voiceStatus) { latestStatusHandler(voiceStatus) }

    LaunchedEffect(voiceReady, systemTtsReady, systemTtsInitFinished, pendingSpeech, pendingSpeechUseSystemTts, voiceMuted) {
        if (voiceMuted) {
            pendingSpeech = null
            pendingSpeechUseSystemTts = false
            return@LaunchedEffect
        }
        val queued = pendingSpeech
        val canSpeakQueued = if (pendingSpeechUseSystemTts) {
            systemTtsReady || (systemTtsInitFinished && voiceReady)
        } else {
            voiceReady || systemTtsReady
        }
        if (queued != null && canSpeakQueued) {
            pendingSpeech = null
            if (pendingSpeechUseSystemTts && systemTtsReady) {
                playSystemAnswer(queued)
            } else {
                playAnswer(queued)
            }
            pendingSpeechUseSystemTts = false
        }
    }

    DisposableEffect(cloudTtsEngine, offlineTtsEngine) {
        onDispose {
            cloudTtsEngine.stop()
            offlineTtsEngine.release()
            onSpeakingChanged(false)
        }
    }

    LaunchedEffect(handsFreeEnabled, permissionGranted) {
        if (handsFreeEnabled && permissionGranted) {
            try {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, KeuMusicAiVoiceService::class.java)
                        .setAction(KeuMusicAiVoiceService.ACTION_START),
                )
                voiceStatus = "Serviço de voz ativo • reconhecimento offline em português."
            } catch (error: Exception) {
                voiceStatus = "Não consegui iniciar a escuta em segundo plano: ${error.message.orEmpty().take(100)}"
            }
        } else {
            stopVoiceService()
        }
    }


    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0x66061120), RoundedCornerShape(18.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 150.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            conversation.takeLast(8).forEach { line ->
                Text(
                    text = "${line.author}: ${line.message}",
                    color = if (line.author == "KeuMusic") Color(0xFFBDEFFF) else Color.White,
                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                )
            }
        }
        OutlinedTextField(
            value = profileName,
            onValueChange = { profileName = it.take(60) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Como posso chamar você?") },
            singleLine = true,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = {
                    val safeName = profileName.trim()
                    if (safeName.isNotBlank()) {
                        KeuUserProfileMemory.saveName(context, safeName)
                        profileName = safeName
                        voiceStatus = "Nome salvo neste aparelho. Não é enviado ao provedor de IA."
                    } else {
                        voiceStatus = "Digite um nome antes de salvar."
                    }
                },
                modifier = Modifier.weight(1f),
                enabled = profileName.isNotBlank(),
            ) {
                Text("Salvar meu nome")
            }
            Button(
                onClick = {
                    KeuUserProfileMemory.clear(context)
                    profileName = ""
                    voiceStatus = "Nome salvo apagado do perfil local."
                },
                modifier = Modifier.weight(1f),
            ) {
                Text("Apagar nome")
            }
        }
        Text(
            text = "O nome fica salvo somente neste aparelho e é usado nas saudações do Keu. Ele não é enviado ao serviço de IA.",
            color = Color(0xFF8297AA),
            style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
        )
        Text(
            text = "Com a memória ligada, diga “lembre que...” para guardar uma informação, “o que você lembra?” para consultar ou “esqueça que...” para apagar. As lembranças ficam neste aparelho.",
            color = Color(0xFF8297AA),
            style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = {
                    val nextEnabled = !memoryEnabled
                    context.getSharedPreferences("keumusic_ai_private_memory", android.content.Context.MODE_PRIVATE)
                        .edit()
                        .putBoolean("memory_enabled", nextEnabled)
                        .apply()
                    memoryEnabled = nextEnabled
                    voiceStatus = if (nextEnabled) {
                        "Memória local ativada. Só vou guardar informações quando você pedir."
                    } else {
                        "Memória local desativada. Não vou guardar novas informações."
                    }
                },
                modifier = Modifier.weight(1f),
            ) {
                Text(if (memoryEnabled) "Memória: ligada" else "Memória: desligada")
            }
            Button(
                onClick = {
                    if (!permissionGranted) permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    else {
                        handsFreeEnabled = !handsFreeEnabled
                        if (handsFreeEnabled) voiceStatus = "Escuta automática ativada."
                        else {
                            waitingForCommand = false
                            stopVoiceService()
                            voiceStatus = "Escuta automática pausada."
                        }
                    }
                },
                modifier = Modifier.weight(1f),
            ) {
                Text(if (handsFreeEnabled) "Parar escuta" else "Ativar escuta")
            }
        }
        Text(
            text = if (isThinking) "Keu está pensando..." else voiceStatus,
            color = Color(0xFF9AB4C8),
            style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
        )
        Text(
            text = "Reconhecimento de voz offline em português, processado no aparelho. A conversa inteligente usa o provedor configurado em Integração de IA.",
            color = Color(0xFF8297AA),
            style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
        )
    }
}
