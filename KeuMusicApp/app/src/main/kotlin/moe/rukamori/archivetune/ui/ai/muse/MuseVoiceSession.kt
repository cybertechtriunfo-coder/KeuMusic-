/*
 * KeuMusic (2026) | Modified work by MuwMix
 * KeuMusic IA | Muse voice-session orchestration
 * GPL-3.0 License
 */
package moe.rukamori.archivetune.ui.ai.muse

import java.text.Normalizer
import java.util.Locale

/**
 * Android-side turn coordinator for the planned Muse/Moshi speech client.
 *
 * This class deliberately owns only app interaction policy: wake phrase,
 * command collection, assistant-output guard, echo suppression and mute/deaf
 * mode. Audio capture, transcription, model inference and TTS remain separate
 * adapters so a remote Moshi transport can be added without coupling it to UI.
 */
enum class MuseVoiceMode { WAKE, COMMAND, GUARD, DEAF }

sealed interface MuseVoiceEvent {
    data object Ignored : MuseVoiceEvent
    data object WakeAcknowledged : MuseVoiceEvent
    data class Command(val text: String) : MuseVoiceEvent
    data class Interrupt(val text: String) : MuseVoiceEvent
}

class MuseVoiceSession(
    initialMode: MuseVoiceMode = MuseVoiceMode.WAKE,
    private val echoWindowMs: Long = 1_800L,
) {
    var mode: MuseVoiceMode = initialMode
        private set

    private var lastAssistantText = ""
    private var assistantStartedAt = Long.MIN_VALUE
    private var assistantFinishedAt = Long.MIN_VALUE
    private var modeBeforeGuard = MuseVoiceMode.WAKE

    fun onTranscript(rawText: String, nowMs: Long): MuseVoiceEvent {
        val text = normalize(rawText)
        if (text.isBlank() || mode == MuseVoiceMode.DEAF) return MuseVoiceEvent.Ignored
        if (mode == MuseVoiceMode.COMMAND && isAssistantEcho(text, nowMs)) return MuseVoiceEvent.Ignored

        if (mode == MuseVoiceMode.GUARD) {
            if (isAssistantEcho(text, nowMs)) return MuseVoiceEvent.Ignored
            mode = MuseVoiceMode.COMMAND
            modeBeforeGuard = MuseVoiceMode.WAKE
            return MuseVoiceEvent.Interrupt(rawText.trim())
        }

        if (mode == MuseVoiceMode.WAKE) {
            val wake = WAKE_REGEX.find(text) ?: return MuseVoiceEvent.Ignored
            val trailing = text.substring(wake.range.last + 1).trim()
            mode = if (trailing.isBlank()) MuseVoiceMode.COMMAND else MuseVoiceMode.GUARD
            if (trailing.isNotBlank()) modeBeforeGuard = MuseVoiceMode.WAKE
            return if (trailing.isBlank()) MuseVoiceEvent.WakeAcknowledged
            else MuseVoiceEvent.Command(trailing)
        }

        modeBeforeGuard = MuseVoiceMode.WAKE
        mode = MuseVoiceMode.GUARD
        return MuseVoiceEvent.Command(rawText.trim())
    }

    /** Call when audio playback actually begins, not when synthesis is queued. */
    fun onAssistantStarted(text: String, nowMs: Long) {
        if (mode != MuseVoiceMode.GUARD) modeBeforeGuard = mode
        lastAssistantText = normalize(text)
        assistantStartedAt = nowMs
        assistantFinishedAt = Long.MIN_VALUE
        mode = MuseVoiceMode.GUARD
    }

    /** Restore the previous listening mode only after output really finishes. */
    fun onAssistantFinished(nowMs: Long = System.nanoTime() / 1_000_000L) {
        assistantFinishedAt = nowMs
        if (mode != MuseVoiceMode.DEAF) mode = modeBeforeGuard
    }

    /** A speech-onset signal during output cancels speech and opens a new turn. */
    fun onSpeechStarted(nowMs: Long = System.nanoTime() / 1_000_000L): MuseVoiceEvent {
        if (mode != MuseVoiceMode.GUARD) return MuseVoiceEvent.Ignored
        mode = MuseVoiceMode.COMMAND
        modeBeforeGuard = MuseVoiceMode.WAKE
        assistantFinishedAt = nowMs
        return MuseVoiceEvent.Interrupt("")
    }

    fun enterDeafMode() {
        mode = MuseVoiceMode.DEAF
    }

    fun leaveDeafMode() {
        resetToWake()
    }

    fun resetToWake() {
        mode = MuseVoiceMode.WAKE
        modeBeforeGuard = MuseVoiceMode.WAKE
        lastAssistantText = ""
        assistantStartedAt = Long.MIN_VALUE
        assistantFinishedAt = Long.MIN_VALUE
    }

    private fun isAssistantEcho(text: String, nowMs: Long): Boolean {
        if (lastAssistantText.isBlank() || assistantStartedAt == Long.MIN_VALUE) return false
        val assistantStillSpeaking = assistantFinishedAt == Long.MIN_VALUE
        if (!assistantStillSpeaking && nowMs - assistantFinishedAt !in 0..echoWindowMs) return false
        return text == lastAssistantText ||
            lastAssistantText.contains(text) ||
            text.contains(lastAssistantText)
    }

    private fun normalize(value: String): String =
        Normalizer.normalize(value.lowercase(Locale("pt", "BR")), Normalizer.Form.NFD)
            .replace("\\p{Mn}+".toRegex(), "")
            .replace("[^a-z0-9 ]".toRegex(), " ")
            .replace("\\s+".toRegex(), " ")
            .trim()

    private companion object {
        val WAKE_REGEX = Regex(
            "\\b(?:hey |oi |ola |e ai |fala |ei )?(?:keu music|keumusic|keu)\\b",
        )
    }
}
