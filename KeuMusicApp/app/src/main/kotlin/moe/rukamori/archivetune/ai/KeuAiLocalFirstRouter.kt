/*
 * KeuMusic AI | Local-first routing adapted from OpenJarvis architecture patterns.
 * Native Android implementation: no Python runtime, no API key, no network dependency.
 *
 * This layer handles only high-confidence, app-specific intents locally. General
 * language generation still uses the existing central Worker/provider fallback;
 * a true on-device LLM engine is intentionally not claimed or bundled here.
 */
package moe.rukamori.archivetune.ai

import android.content.Context
import moe.rukamori.archivetune.ui.ai.KeuLongTermMemory
import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer

internal enum class KeuAiRoute {
    LOCAL_RULES,
    CENTRAL_BRAIN,
    PROVIDER_FALLBACK,
    LOCAL_OFFLINE_FALLBACK,
}

internal data class KeuAiRouteDecision(
    val route: KeuAiRoute,
    val answer: String? = null,
)

internal object KeuAiLocalFirstRouter {
    fun decide(context: Context, question: String): KeuAiRouteDecision {
        val standardDecision = decide(question)
        if (standardDecision.answer != null || !asksMemory(question)) return standardDecision

        val preferences = context.getSharedPreferences("keumusic_ai_private_memory", Context.MODE_PRIVATE)
        val memoryEnabled = preferences.getBoolean("memory_enabled", false)
        val rememberedFacts = if (memoryEnabled) KeuLongTermMemory.find(context).take(5) else emptyList()
        val answer = when {
            !memoryEnabled ->
                "A memória local está desativada, senhor. Quando estiver ativada, posso guardar lembranças neste aparelho."
            rememberedFacts.isEmpty() ->
                "Ainda não tenho lembranças salvas, senhor. Posso guardar informações quando a memória local estiver ativada."
            else ->
                "Estas são algumas coisas que tenho salvas sobre você: " + rememberedFacts.joinToString("; ") + "."
        }
        return KeuAiRouteDecision(KeuAiRoute.LOCAL_RULES, answer)
    }

    private fun asksMemory(question: String): Boolean {
        val value = normalize(question)
        return listOf(
            "o que voce lembra", "o que lembra de mim", "o que voce sabe sobre mim",
            "quais coisas voce sabe sobre mim", "minhas lembrancas", "minha memoria",
        ).any(value::contains)
    }

    fun decide(question: String): KeuAiRouteDecision {
        val normalized = normalize(question)
        if (normalized.isBlank()) {
            return KeuAiRouteDecision(KeuAiRoute.LOCAL_OFFLINE_FALLBACK)
        }

        val answer = when {
            isGreeting(normalized) ->
                "Olá! Estou por aqui, senhor. Posso ajudar com suas músicas e com os recursos do KeuMusic."

            asksCreator(normalized) ->
                "Fui criado por Cleudeson Soares, idealizador do KeuMusic."

            asksIdentity(normalized) ->
                "Sou o KeuMusic, mas pode me chamar de Keu. Fui criado por Cleudeson Soares."

            isUnsureOrRecommendation(normalized) ->
                "Se estiver em dúvida, senhor, abra a aba Explorar. Lá você encontra músicas, artistas, álbuns, playlists, rádio e vídeos para descobrir."

            asksForHelp(normalized) ->
                "Posso ajudar a encontrar músicas, controlar a reprodução e descobrir os recursos do aplicativo. Se não souber por onde começar, abra Explorar."

            else -> null
        }

        return if (answer != null) {
            KeuAiRouteDecision(KeuAiRoute.LOCAL_RULES, answer)
        } else {
            KeuAiRouteDecision(KeuAiRoute.CENTRAL_BRAIN)
        }
    }

    private fun isGreeting(value: String): Boolean {
        val greetings = setOf(
            "oi", "ola", "e ai", "eai", "bom dia", "boa tarde", "boa noite",
            "tudo bem", "como vai", "oi keu", "ola keu", "e ai keu",
        )
        return value in greetings || greetings.any { value.startsWith("$it ") }
    }

    private fun asksCreator(value: String): Boolean =
        listOf("quem te criou", "quem criou voce", "quem e seu criador", "seu criador").any(value::contains)

    private fun asksIdentity(value: String): Boolean =
        listOf("qual seu nome", "qual e seu nome", "quem e voce", "quem e vc", "seu nome").any(value::contains)

    private fun isUnsureOrRecommendation(value: String): Boolean =
        listOf(
            "nao sei o que fazer", "nao sei o que ouvir", "o que eu faco",
            "o que tem para fazer", "o que tem pra fazer", "me indica algo",
            "me recomenda algo", "estou sem ideia", "to sem ideia",
            "estou em duvida", "to em duvida",
        ).any(value::contains)

    private fun asksForHelp(value: String): Boolean =
        value in setOf("ajuda", "me ajuda", "o que voce faz", "o que pode fazer", "como voce pode me ajudar") ||
            listOf("quais recursos", "o que tem no aplicativo", "o que tem no app").any(value::contains)

    private fun normalize(value: String): String =
        Normalizer.normalize(value.lowercase().trim(), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .replace(Regex("[^\\p{L}\\p{N} ]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
}

/**
 * Privacy-preserving local traces inspired by OpenJarvis' trace-driven architecture.
 * Stores route, duration and outcome only — never the user's prompt or response.
 */
internal object KeuAiTraceStore {
    private const val PREFS = "keumusic_ai_runtime_traces"
    private const val KEY_EVENTS = "events"
    private const val MAX_EVENTS = 80

    @Synchronized
    fun record(context: Context, route: KeuAiRoute, durationMs: Long, succeeded: Boolean) {
        val preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val events = runCatching {
            JSONArray(preferences.getString(KEY_EVENTS, "[]").orEmpty())
        }.getOrDefault(JSONArray())

        events.put(
            JSONObject()
                .put("at", System.currentTimeMillis())
                .put("route", route.name)
                .put("duration_ms", durationMs.coerceAtLeast(0L))
                .put("success", succeeded),
        )

        val bounded = JSONArray()
        val first = (events.length() - MAX_EVENTS).coerceAtLeast(0)
        for (index in first until events.length()) {
            events.optJSONObject(index)?.let(bounded::put)
        }
        preferences.edit().putString(KEY_EVENTS, bounded.toString()).apply()
    }

    fun routeCounts(context: Context): Map<KeuAiRoute, Int> {
        val events = runCatching {
            JSONArray(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_EVENTS, "[]"))
        }.getOrDefault(JSONArray())
        return KeuAiRoute.entries.associateWith { route ->
            (0 until events.length()).count { index ->
                events.optJSONObject(index)?.optString("route") == route.name
            }
        }
    }
}
