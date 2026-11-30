/*
 * KeuMusic (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ai.core

/**
 * Stable, Android-free domain contracts for the clean KeuMusic AI implementation.
 * Implementations must keep provider secrets outside the Android application.
 */
sealed interface KeuAiResult<out T> {
    data class Success<T>(val value: T) : KeuAiResult<T>
    data class Failure(val reason: KeuAiFailure) : KeuAiResult<Nothing>
}

enum class KeuAiFailureCode {
    UNAVAILABLE,
    NETWORK,
    AUTHENTICATION,
    RATE_LIMITED,
    INVALID_RESPONSE,
    INTERNAL,
}

data class KeuAiFailure(
    val code: KeuAiFailureCode,
    /** Safe, user-facing text. Never place credentials or conversation payloads here. */
    val safeMessage: String,
    /** True only when trying another configured provider is appropriate. */
    val retryable: Boolean,
)

enum class KeuAiRole {
    SYSTEM,
    USER,
    ASSISTANT,
}

data class KeuAiTurn(
    val role: KeuAiRole,
    val content: String,
)

data class KeuAiConversationRequest(
    val turns: List<KeuAiTurn>,
    val languageTag: String = "pt-BR",
)

data class KeuAiAnswer(
    val text: String,
    val providerId: String,
    val modelId: String? = null,
)

interface KeuAiTextProvider {
    val providerId: String

    suspend fun generate(request: KeuAiConversationRequest): KeuAiResult<KeuAiAnswer>
}

data class KeuAiAudio(
    val bytes: ByteArray,
    val contentType: String,
    val providerId: String,
)

data class KeuAiVoiceProfile(
    val providerId: String,
    val voiceId: String,
    val languageTag: String,
) {
    companion object {
        /** Existing official KeuMusic masculine voice. Keep this identity during the rebuild. */
        val OFFICIAL = KeuAiVoiceProfile(
            providerId = "elevenlabs",
            voiceId = "sexRxKxholSce3sSnQb",
            languageTag = "pt-BR",
        )
    }
}

interface KeuAiSpeechEngine {
    val profile: KeuAiVoiceProfile

    suspend fun synthesize(text: String): KeuAiResult<KeuAiAudio>
}

interface KeuAiAudioOutput {
    suspend fun play(audio: KeuAiAudio): KeuAiResult<Unit>

    fun stop()
}
