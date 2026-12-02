/*
 * KeuMusic IA | Command groups adapted from the IAoff Arduino project.
 * Original article: https://blogarduino.netlify.app/
 * Adaptation: native Kotlin; no Arduino, DFPlayer or external voice module required.
 */
package moe.rukamori.archivetune.ui.ai.jarvis

import java.text.Normalizer
import java.util.Locale

/** IAoff-inspired command modes, expanded for KeuMusic features. */
enum class KeuCommandGroup {
    CONVERSATION,
    PLAYBACK,
    RADIO,
    VIDEO,
    APP_HELP,
}

enum class KeuCommandIntent {
    GREETING,
    CONFIRM,
    DENY,
    ENTER_CONVERSATION,
    ENTER_COMMANDS,
    PLAY,
    PLAY_REQUESTED_TRACK,
    PAUSE,
    RESUME,
    NEXT,
    PREVIOUS,
    VOLUME_UP,
    VOLUME_DOWN,
    OPEN_RADIO,
    NEXT_STATION,
    OPEN_VIDEO,
    OPEN_EXPLORE,
    OPEN_SEARCH,
    APP_HELP,
    GOODBYE,
    UNKNOWN,
}

/**
 * A safe routing result. The router never executes an Android action itself.
 * requestedTrack is populated only for an explicit "play <track>" utterance.
 */
data class KeuRoutedCommand(
    val group: KeuCommandGroup,
    val intent: KeuCommandIntent,
    val requestedTrack: String? = null,
    val wakeWordDetected: Boolean = false,
)

/**
 * Routes natural short utterances into a small active command group.
 * Player/navigation callbacks remain the only code allowed to execute app actions.
 */
class KeuCommandGroups(
    initialGroup: KeuCommandGroup = KeuCommandGroup.CONVERSATION,
) {
    var activeGroup: KeuCommandGroup = initialGroup
        private set

    fun select(group: KeuCommandGroup) {
        activeGroup = group
    }

    fun route(raw: String): KeuRoutedCommand {
        val normalized = normalize(raw)
        val wakeWordDetected = hasWakeWord(normalized)
        val text = stripWakeWord(normalized)
        if (text.isBlank()) {
            return KeuRoutedCommand(activeGroup, KeuCommandIntent.UNKNOWN, wakeWordDetected = wakeWordDetected)
        }

        val requestedTrack = extractRequestedTrack(text)
        val intent = when {
            isGoodbye(text) -> KeuCommandIntent.GOODBYE
            isConversationMode(text) -> {
                activeGroup = KeuCommandGroup.CONVERSATION
                KeuCommandIntent.ENTER_CONVERSATION
            }
            isCommandMode(text) -> {
                activeGroup = KeuCommandGroup.PLAYBACK
                KeuCommandIntent.ENTER_COMMANDS
            }
            isGreeting(text) -> KeuCommandIntent.GREETING
            text == "sim" || text.startsWith("sim ") -> KeuCommandIntent.CONFIRM
            text == "nao" || text.startsWith("nao ") -> KeuCommandIntent.DENY
            requestedTrack != null -> KeuCommandIntent.PLAY_REQUESTED_TRACK
            else -> classifyActiveGroup(text)
        }
        return KeuRoutedCommand(
            group = activeGroup,
            intent = intent,
            requestedTrack = requestedTrack.takeIf { intent == KeuCommandIntent.PLAY_REQUESTED_TRACK },
            wakeWordDetected = wakeWordDetected,
        )
    }

    private fun classifyActiveGroup(text: String): KeuCommandIntent = when (activeGroup) {
        KeuCommandGroup.CONVERSATION -> when {
            containsAny(text, "abrir explorar", "abrir o explorar", "abre explorar", "abre o explorar", "ir para explorar") -> KeuCommandIntent.OPEN_EXPLORE
            containsAny(text, "abrir busca", "abrir pesquisa", "pesquisar musica", "buscar musica") -> KeuCommandIntent.OPEN_SEARCH
            containsAny(text, "ajuda", "o que voce faz", "como usar", "quais comandos") -> {
                activeGroup = KeuCommandGroup.APP_HELP
                KeuCommandIntent.APP_HELP
            }
            else -> KeuCommandIntent.UNKNOWN
        }

        KeuCommandGroup.PLAYBACK -> when {
            containsAny(text, "aumentar volume", "aumenta o volume", "volume mais", "mais alto", "som mais alto") -> KeuCommandIntent.VOLUME_UP
            containsAny(text, "diminuir volume", "diminui o volume", "volume menos", "mais baixo", "som mais baixo") -> KeuCommandIntent.VOLUME_DOWN
            containsAny(text, "pausar", "pausa", "pause", "parar musica", "para a musica") -> KeuCommandIntent.PAUSE
            containsAny(text, "continuar", "retomar", "despausar", "voltar a tocar", "continue tocando") -> KeuCommandIntent.RESUME
            containsAny(text, "proxima musica", "pular musica", "passar musica", "pula essa", "passa essa", "proxima") -> KeuCommandIntent.NEXT
            containsAny(text, "musica anterior", "voltar musica", "volta uma musica", "anterior") -> KeuCommandIntent.PREVIOUS
            containsAny(text, "tocar musica", "tocar", "reproduzir", "dar play", "play", "começar musica", "comecar musica") -> KeuCommandIntent.PLAY
            containsAny(text, "abrir radio", "tocar radio", "ir para radio", "radio") -> {
                activeGroup = KeuCommandGroup.RADIO
                KeuCommandIntent.OPEN_RADIO
            }
            containsAny(text, "abrir keu tube", "abrir video", "abrir videos", "ir para videos", "keu tube") -> {
                activeGroup = KeuCommandGroup.VIDEO
                KeuCommandIntent.OPEN_VIDEO
            }
            containsAny(text, "abrir explorar", "abre explorar", "ir para explorar") -> KeuCommandIntent.OPEN_EXPLORE
            containsAny(text, "abrir busca", "abrir pesquisa", "pesquisar musica", "buscar musica") -> KeuCommandIntent.OPEN_SEARCH
            containsAny(text, "ajuda", "o que voce faz", "como usar", "quais comandos") -> {
                activeGroup = KeuCommandGroup.APP_HELP
                KeuCommandIntent.APP_HELP
            }
            else -> KeuCommandIntent.UNKNOWN
        }

        KeuCommandGroup.RADIO -> when {
            containsAny(text, "proxima estacao", "outra radio", "proxima radio", "proxima") -> KeuCommandIntent.NEXT_STATION
            containsAny(text, "voltar comandos", "modo comandos", "musica", "voltar para musica") -> {
                activeGroup = KeuCommandGroup.PLAYBACK
                KeuCommandIntent.ENTER_COMMANDS
            }
            else -> KeuCommandIntent.UNKNOWN
        }

        KeuCommandGroup.VIDEO -> when {
            containsAny(text, "voltar comandos", "modo comandos", "musica", "voltar para musica") -> {
                activeGroup = KeuCommandGroup.PLAYBACK
                KeuCommandIntent.ENTER_COMMANDS
            }
            else -> KeuCommandIntent.UNKNOWN
        }

        KeuCommandGroup.APP_HELP -> when {
            containsAny(text, "voltar comandos", "modo comandos", "musica", "voltar para musica") -> {
                activeGroup = KeuCommandGroup.PLAYBACK
                KeuCommandIntent.ENTER_COMMANDS
            }
            else -> KeuCommandIntent.UNKNOWN
        }
    }

    private fun extractRequestedTrack(text: String): String? {
        val prefixes = listOf("toca a musica ", "tocar a musica ", "toca musica ", "tocar musica ", "toque ")
        val prefix = prefixes.firstOrNull { text.startsWith(it) } ?: return null
        return text.removePrefix(prefix).trim().takeIf { it.length >= 2 }
    }

    private fun isGoodbye(text: String) =
        text in setOf("tchau", "desativar escuta", "parar de ouvir", "pode descansar", "ate mais")

    private fun isConversationMode(text: String) =
        text in setOf("conversar", "modo conversa", "vamos conversar", "entrar em conversa")

    private fun isCommandMode(text: String) =
        text in setOf("comando", "comandos", "modo comandos", "modo musica", "entrar nos comandos")

    private fun isGreeting(text: String) =
        text in setOf("oi", "ola", "e ai", "bom dia", "boa tarde", "boa noite", "tudo bem")

    private fun containsAny(text: String, vararg phrases: String): Boolean =
        phrases.any { phrase -> text == phrase || text.contains(" $phrase ") || text.startsWith("$phrase ") || text.endsWith(" $phrase") }

    private fun hasWakeWord(text: String): Boolean =
        text == "keu" || text == "keumusic" ||
            text.startsWith("keu ") || text.startsWith("keumusic ")

    private fun stripWakeWord(text: String): String = when {
        text == "keu" || text == "keumusic" -> ""
        text.startsWith("keumusic ") -> text.removePrefix("keumusic ").trim()
        text.startsWith("keu ") -> text.removePrefix("keu ").trim()
        else -> text
    }

    private fun normalize(value: String): String =
        Normalizer.normalize(value.lowercase(Locale("pt", "BR")), Normalizer.Form.NFD)
            .replace("\\p{Mn}+".toRegex(), "")
            .replace("[^a-z0-9 ]".toRegex(), " ")
            .replace("\\s+".toRegex(), " ")
            .trim()
}
