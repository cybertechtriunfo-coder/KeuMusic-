/*
 * KeuMusic JARVIS adaptation | Android voice-session state machine
 * Adapted from the MIT-licensed J.A.R.V.I.S. voice-loop design.
 */
package moe.rukamori.archivetune.ui.ai.jarvis

import java.text.Normalizer
import java.util.Locale

/**
 * The four operating modes used by the JARVIS voice loop.
 *
 * WAKE: wait for "Keu" / "KeuMusic".
 * COMMAND: collect the user's command after acknowledgement.
 * GUARD: the assistant is responding; speech can interrupt it.
 * DEAF: suppress transcription while video/audio capture must not be interpreted.
 */
enum class JarvisVoiceMode { WAKE, COMMAND, GUARD, DEAF }

sealed interface JarvisVoiceEvent {
    data object Ignored : JarvisVoiceEvent
    data object WakeAcknowledged : JarvisVoiceEvent
    data class Command(val text: String) : JarvisVoiceEvent
    data class Interrupt(val text: String) : JarvisVoiceEvent
}

/**
 * Platform-independent state machine ported from upstream J.A.R.V.I.S. voice.ts.
 *
 * Audio capture, VAD and transcription stay in Android-native adapters. This
 * class owns only turn-taking, wake phrase recognition and interruption policy,
 * making those behaviours deterministic and unit-testable.
 */
class JarvisVoiceSession(
    initialMode: JarvisVoiceMode = JarvisVoiceMode.WAKE,
    private val echoWindowMs: Long = 1_800L,
) {
    var mode: JarvisVoiceMode = initialMode
        private set

    private var lastAssistantText = ""
    private var assistantStartedAt = Long.MIN_VALUE
    private var assistantFinishedAt = Long.MIN_VALUE
    private var modeBeforeGuard = JarvisVoiceMode.WAKE

    fun onTranscript(rawText: String, nowMs: Long): JarvisVoiceEvent {
        val text = normalize(rawText)
        if (text.isBlank() || mode == JarvisVoiceMode.DEAF) return JarvisVoiceEvent.Ignored
        if (mode == JarvisVoiceMode.COMMAND && isAssistantEcho(text, nowMs)) return JarvisVoiceEvent.Ignored

        if (mode == JarvisVoiceMode.GUARD) {
            if (isAssistantEcho(text, nowMs)) return JarvisVoiceEvent.Ignored
            mode = JarvisVoiceMode.COMMAND
            modeBeforeGuard = JarvisVoiceMode.WAKE
            return JarvisVoiceEvent.Interrupt(rawText.trim())
        }

        if (mode == JarvisVoiceMode.WAKE) {
            val wake = findWakePhrase(text) ?: return JarvisVoiceEvent.Ignored
            val trailing = text.substring(wake.last + 1).trim()
            mode = if (trailing.isBlank()) JarvisVoiceMode.COMMAND else JarvisVoiceMode.GUARD
            if (trailing.isNotBlank()) modeBeforeGuard = JarvisVoiceMode.WAKE
            return if (trailing.isBlank()) {
                JarvisVoiceEvent.WakeAcknowledged
            } else {
                JarvisVoiceEvent.Command(trailing)
            }
        }

        // COMMAND mode consumes one complete utterance, then returns to wake standby.
        modeBeforeGuard = JarvisVoiceMode.WAKE
        mode = JarvisVoiceMode.GUARD
        return JarvisVoiceEvent.Command(rawText.trim())
    }

    /** Call as soon as audio output actually starts, not when synthesis is merely queued. */
    fun onAssistantStarted(text: String, nowMs: Long) {
        if (mode != JarvisVoiceMode.GUARD) modeBeforeGuard = mode
        lastAssistantText = normalize(text)
        assistantStartedAt = nowMs
        assistantFinishedAt = Long.MIN_VALUE
        mode = JarvisVoiceMode.GUARD
    }

    /** Return to wake-word standby only after the output has actually finished. */
    fun onAssistantFinished(nowMs: Long = System.nanoTime() / 1_000_000L) {
        assistantFinishedAt = nowMs
        if (mode != JarvisVoiceMode.DEAF) mode = modeBeforeGuard
    }

    /** A detected user speech onset during GUARD is a barge-in signal. */
    fun onSpeechStarted(): JarvisVoiceEvent {
        if (mode != JarvisVoiceMode.GUARD) return JarvisVoiceEvent.Ignored
        mode = JarvisVoiceMode.COMMAND
        modeBeforeGuard = JarvisVoiceMode.WAKE
        assistantFinishedAt = System.nanoTime() / 1_000_000L
        return JarvisVoiceEvent.Interrupt("")
    }

    fun enterDeafMode() {
        mode = JarvisVoiceMode.DEAF
    }

    fun leaveDeafMode() {
        mode = JarvisVoiceMode.WAKE
        modeBeforeGuard = JarvisVoiceMode.WAKE
        lastAssistantText = ""
        assistantStartedAt = Long.MIN_VALUE
        assistantFinishedAt = Long.MIN_VALUE
    }

    fun resetToWake() {
        mode = JarvisVoiceMode.WAKE
        modeBeforeGuard = JarvisVoiceMode.WAKE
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

    private fun findWakePhrase(text: String): IntRange? {
        val match = WAKE_REGEX.find(text) ?: return null
        return match.range
    }

    private fun normalize(value: String): String =
        Normalizer.normalize(value.lowercase(Locale("pt", "BR")), Normalizer.Form.NFD)
            .replace("\\p{Mn}+".toRegex(), "")
            .replace("[^a-z0-9 ]".toRegex(), " ")
            .replace("\\s+".toRegex(), " ")
            .trim()

    private companion object {
        // Match the name as a word, never as part of an unrelated word.
        val WAKE_REGEX = Regex(
            "\\b(?:hey |oi |ola |e ai |fala |ei )?(?:keu music|keumusic|keu)\\b",
        )
    }
}
