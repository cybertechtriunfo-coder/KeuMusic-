/*
 * KeuMusic IA | Command groups adapted from the IAoff Arduino project.
 * Original article: https://blogarduino.netlify.app/
 * Adaptation: native Kotlin; no Arduino, DFPlayer or external voice module required.
 */
package moe.rukamori.archivetune.ui.ai.jarvis

import java.text.Normalizer
import java.util.Locale

/** IAoff-inspired conversation/command modes, expanded for KeuMusic features. */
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
    PAUSE,
    RESUME,
    NEXT,
    PREVIOUS,
    VOLUME_UP,
    VOLUME_DOWN,
    OPEN_RADIO,
    NEXT_STATION,
    OPEN_VIDEO,
    APP_HELP,
    GOODBYE,
    UNKNOWN,
}

data class KeuRoutedCommand(
    val group: KeuCommandGroup,
    val intent: KeuCommandIntent,
)

/**
 * Classifies short utterances into the active command group.
 * It deliberately returns intents only: Android player/navigation callbacks
 * remain the only code allowed to execute app actions.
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
        val text = normalize(raw)
        val intent = when (text) {
            "conversar", "modo conversa", "vamos conversar" -> {
                activeGroup = KeuCommandGroup.CONVERSATION
                KeuCommandIntent.ENTER_CONVERSATION
            }
            "comando", "comandos", "modo comandos" -> {
                activeGroup = KeuCommandGroup.PLAYBACK
                KeuCommandIntent.ENTER_COMMANDS
            }
            "tchau", "desativar escuta", "parar de ouvir" -> KeuCommandIntent.GOODBYE
            "oi", "ola", "e ai", "bom dia", "boa tarde", "boa noite" -> KeuCommandIntent.GREETING
            "sim" -> KeuCommandIntent.CONFIRM
            "nao" -> KeuCommandIntent.DENY
            else -> classifyActiveGroup(text)
        }
        return KeuRoutedCommand(activeGroup, intent)
    }

    private fun classifyActiveGroup(text: String): KeuCommandIntent = when (activeGroup) {
        KeuCommandGroup.CONVERSATION -> KeuCommandIntent.UNKNOWN
        KeuCommandGroup.PLAYBACK -> when {
            text in setOf("tocar", "tocar musica", "reproduzir", "play") -> KeuCommandIntent.PLAY
            text in setOf("pausar", "pausa", "pause") -> KeuCommandIntent.PAUSE
            text in setOf("continuar", "retomar", "despausar") -> KeuCommandIntent.RESUME
            text in setOf("proxima", "proxima musica", "pular") -> KeuCommandIntent.NEXT
            text in setOf("anterior", "musica anterior", "voltar musica") -> KeuCommandIntent.PREVIOUS
            text in setOf("aumentar volume", "volume mais", "mais alto") -> KeuCommandIntent.VOLUME_UP
            text in setOf("diminuir volume", "volume menos", "mais baixo") -> KeuCommandIntent.VOLUME_DOWN
            text in setOf("radio", "abrir radio", "tocar radio") -> {
                activeGroup = KeuCommandGroup.RADIO
                KeuCommandIntent.OPEN_RADIO
            }
            text in setOf("video", "videos", "keu tube", "abrir keu tube") -> {
                activeGroup = KeuCommandGroup.VIDEO
                KeuCommandIntent.OPEN_VIDEO
            }
            text in setOf("ajuda", "o que voce faz", "como usar") -> {
                activeGroup = KeuCommandGroup.APP_HELP
                KeuCommandIntent.APP_HELP
            }
            else -> KeuCommandIntent.UNKNOWN
        }
        KeuCommandGroup.RADIO -> when (text) {
            "proxima", "proxima estacao", "outra radio" -> KeuCommandIntent.NEXT_STATION
            "musica", "voltar comandos", "modo comandos" -> {
                activeGroup = KeuCommandGroup.PLAYBACK
                KeuCommandIntent.ENTER_COMMANDS
            }
            else -> KeuCommandIntent.UNKNOWN
        }
        KeuCommandGroup.VIDEO -> when (text) {
            "voltar comandos", "modo comandos", "musica" -> {
                activeGroup = KeuCommandGroup.PLAYBACK
                KeuCommandIntent.ENTER_COMMANDS
            }
            else -> KeuCommandIntent.UNKNOWN
        }
        KeuCommandGroup.APP_HELP -> when (text) {
            "voltar comandos", "modo comandos", "musica" -> {
                activeGroup = KeuCommandGroup.PLAYBACK
                KeuCommandIntent.ENTER_COMMANDS
            }
            else -> KeuCommandIntent.UNKNOWN
        }
    }

    private fun normalize(value: String): String =
        Normalizer.normalize(value.lowercase(Locale("pt", "BR")), Normalizer.Form.NFD)
            .replace("\\p{Mn}+".toRegex(), "")
            .replace("[^a-z0-9 ]".toRegex(), " ")
            .replace("\\s+".toRegex(), " ")
            .trim()
}
