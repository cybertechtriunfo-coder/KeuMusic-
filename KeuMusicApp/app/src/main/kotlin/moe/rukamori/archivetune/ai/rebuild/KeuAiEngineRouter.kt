package moe.rukamori.archivetune.ai.rebuild

import kotlinx.coroutines.CancellationException

/**
 * Native Android contracts inspired by OpenJarvis' five-primitives architecture.
 * These are KeuMusic-owned interfaces; no Python runtime is embedded.
 */
enum class KeuAiEngineKind { LOCAL, REMOTE }

data class KeuAiModel(
    val id: String,
    val engineId: String,
    val displayName: String,
    val languages: Set<String> = emptySet(),
    val minimumRamMb: Int = 0,
    val supportsStreaming: Boolean = false,
)

data class KeuAiRequest(
    val prompt: String,
    val systemPrompt: String = "",
    val conversation: List<String> = emptyList(),
)

data class KeuAiResponse(
    val text: String,
    val engineId: String,
    val modelId: String,
    val elapsedMs: Long,
)

interface KeuAiInferenceEngine {
    val id: String
    val kind: KeuAiEngineKind
    fun isAvailable(): Boolean
    suspend fun generate(request: KeuAiRequest): KeuAiResponse
}

data class KeuAiEngineFailure(val engineId: String, val reason: String)

sealed interface KeuAiRoutingResult {
    data class Success(val response: KeuAiResponse) : KeuAiRoutingResult
    data class Unavailable(val failures: List<KeuAiEngineFailure>) : KeuAiRoutingResult
}

/**
 * Deterministic local-first router. Remote engines are never contacted unless the
 * caller explicitly enables remote fallback for this request.
 */
class KeuAiEngineRouter(
    engines: List<KeuAiInferenceEngine>,
) {
    private val engines = engines.distinctBy { it.id }

    suspend fun generate(
        request: KeuAiRequest,
        allowRemoteFallback: Boolean,
    ): KeuAiRoutingResult {
        val ordered = engines.filter { it.kind == KeuAiEngineKind.LOCAL } +
            if (allowRemoteFallback) engines.filter { it.kind == KeuAiEngineKind.REMOTE } else emptyList()
        val failures = mutableListOf<KeuAiEngineFailure>()

        for (engine in ordered) {
            if (!runCatching { engine.isAvailable() }.getOrDefault(false)) {
                failures += KeuAiEngineFailure(engine.id, "engine_unavailable")
                continue
            }
            try {
                val response = engine.generate(request)
                if (response.text.isNotBlank()) return KeuAiRoutingResult.Success(response)
                failures += KeuAiEngineFailure(engine.id, "empty_response")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failures += KeuAiEngineFailure(engine.id, "generation_failed")
            }
        }
        return KeuAiRoutingResult.Unavailable(failures)
    }
}

interface KeuAiAgent {
    val id: String
    suspend fun respond(request: KeuAiRequest): KeuAiRoutingResult
}

/** Memory writes are explicit; the runtime must never silently persist raw audio or prompts. */
interface KeuAiMemoryStore {
    suspend fun search(query: String, limit: Int = 5): List<String>
    suspend fun remember(fact: String)
    suspend fun clear()
}

interface KeuAiTool {
    val id: String
    suspend fun execute(arguments: Map<String, String>): KeuAiToolResult
}

data class KeuAiToolResult(
    val succeeded: Boolean,
    val userMessage: String,
    val data: Map<String, String> = emptyMap(),
)

/** Telemetry intentionally contains metadata only, never prompt, transcript or response text. */
data class KeuAiTrace(
    val route: String,
    val engineId: String?,
    val elapsedMs: Long,
    val succeeded: Boolean,
)
