/*
 * KeuMusic AI | Central conversational brain with provider failover
 * Conversation history, identity and speech remain owned by KeuMusic.
 */
package moe.rukamori.archivetune.ai

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.first
import moe.rukamori.archivetune.constants.AiApiKeyKey
import moe.rukamori.archivetune.constants.AiCustomEndpointKey
import moe.rukamori.archivetune.constants.AiCustomModelKey
import moe.rukamori.archivetune.constants.AiProvider
import moe.rukamori.archivetune.constants.AiProviderKey
import moe.rukamori.archivetune.constants.AiSelectedModelKey
import moe.rukamori.archivetune.constants.KeuAiChatGptApiKeyKey
import moe.rukamori.archivetune.constants.KeuAiGeminiApiKeyKey
import moe.rukamori.archivetune.constants.KeuAiClaudeApiKeyKey
import moe.rukamori.archivetune.constants.KeuAiOpenRouterApiKeyKey
import moe.rukamori.archivetune.extensions.toEnum
import moe.rukamori.archivetune.utils.dataStore

private data class KeuAiProviderCandidate(
    val provider: AiProvider,
    val apiKey: String,
    val model: String = "",
    val customEndpoint: String = "",
)

object KeuMusicAiBrain {
    private const val FailoverPrefs = "keumusic_ai_provider_failover"

    suspend fun reply(
        context: Context,
        question: String,
        recentHistory: List<String> = emptyList(),
    ): String = withContext(Dispatchers.IO) {
        val requestStartedAt = System.currentTimeMillis()
        val localDecision = KeuAiLocalFirstRouter.decide(context, question)
        localDecision.answer?.let { answer ->
            KeuAiTraceStore.record(context, KeuAiRoute.LOCAL_RULES, System.currentTimeMillis() - requestStartedAt, true)
            return@withContext answer
        }
        val preferences = context.dataStore.data.first()
        val selectedProvider = preferences[AiProviderKey].toEnum(AiProvider.NONE)
        val selectedModel = if (selectedProvider == AiProvider.CUSTOM) {
            preferences[AiCustomModelKey].orEmpty()
        } else {
            preferences[AiSelectedModelKey].orEmpty()
        }
        val candidates = buildList {
            val primaryKey = preferences[AiApiKeyKey].orEmpty()
            val primaryEndpoint = preferences[AiCustomEndpointKey].orEmpty()
            if (selectedProvider != AiProvider.NONE && primaryKey.isNotBlank() &&
                (selectedProvider != AiProvider.CUSTOM || primaryEndpoint.isNotBlank())
            ) {
                add(KeuAiProviderCandidate(selectedProvider, primaryKey, selectedModel, primaryEndpoint))
            }
            fun addBackup(provider: AiProvider, key: String?) {
                val value = key.orEmpty().trim()
                if (value.isNotBlank() && none { it.provider == provider }) {
                    add(KeuAiProviderCandidate(provider, value))
                }
            }
            addBackup(AiProvider.CHATGPT, preferences[KeuAiChatGptApiKeyKey])
            addBackup(AiProvider.GEMINI, preferences[KeuAiGeminiApiKeyKey])
            addBackup(AiProvider.CLAUDE, preferences[KeuAiClaudeApiKeyKey])
            addBackup(AiProvider.OPENROUTER, preferences[KeuAiOpenRouterApiKeyKey])
        }

        val history = recentHistory.takeLast(5).joinToString("\n")
        val appMap = """
            MAPA VERIFICADO DO APLICATIVO KEUMUSIC:
            - Início/Explorar: tela inicial para descobrir conteúdo e atalhos.
            - Busca: pesquisa de músicas e conteúdo online.
            - Biblioteca: coleção pessoal, playlists e álbuns.
            - Músicas locais: arquivos de áudio do aparelho.
            - Rádio KeuMusic Top: estações e reprodução de rádio ao vivo.
            - Keu Tube: área de vídeos.
            - Keu TV 90: área de TV.
            - Gêneros e humores: descoberta por estilo e estado de espírito.
            - Lançamentos, Charts, Notícias, Histórico, Estatísticas e Conta: áreas próprias do aplicativo.
            - Configurações: preferências e integrações do app.
            O app também possui controles de reprodução, fila, aleatório e repetição.
            Não invente botões, telas ou configurações que não estejam neste mapa. Se uma função específica não estiver confirmada,
            explique isso com honestidade e oriente o usuário para a área mais próxima. Quando pedirem para abrir uma área,
            o app tenta navegar localmente; não diga que abriu se o comando não tiver sido executado.
        """.trimIndent()
        val contextualQuestion = "Contexto do KeuMusic:\n$appMap\nPedido do usuário: $question"
        val systemPrompt = """
            Você é KeuMusic, também chamado de Keu, o assistente virtual masculino do aplicativo KeuMusic.
            Você foi criado por Cleudeson Soares, idealizador do KeuMusic.
            Converse naturalmente em português brasileiro, com simpatia e objetividade. Responda
            perguntas gerais e mantenha o contexto recente. Não diga que é humano nem invente ações.
            Seja orientado a ações: quando o usuário pedir para tocar música, não faça uma sequência de perguntas
            sobre cantor, faixa ou biografia. Se não houver título ou artista, sugira uma escolha popular ou peça
            no máximo uma informação essencial. Seja breve e não repita perguntas já respondidas.
            Comandos musicais e navegação do aplicativo são executados localmente quando disponíveis.
            Use o mapa verificado do KeuMusic fornecido no contexto; não invente funcionalidades.
            Responda em texto simples,
            normalmente em 1 a 3 frases curtas, sem introduções longas, markdown ou emojis excessivos,
            pois a resposta será falada em voz alta.
        """.trimIndent()
        val userPrompt = buildString {
            if (history.isNotBlank()) append("Histórico recente da mesma conversa:\n").append(history).append("\n")
            append("Usuário: ").append(contextualQuestion)
        }

        val failures = mutableListOf<String>()
        var lastError: Exception? = null
        try {
        withTimeout(18_000L) {
        // Always try the KeuMusic central brain first. The Worker keeps provider
        // credentials server-side, so users do not need to select a provider or
        // paste API keys into the app. Configured providers remain as automatic backup.
        try {
            val centralAnswer = withTimeout(8_000L) {
                AiTextService.completeCentral(contextualQuestion, recentHistory).trim()
            }
            if (centralAnswer.isNotBlank()) {
                KeuAiTraceStore.record(context, KeuAiRoute.CENTRAL_BRAIN, System.currentTimeMillis() - requestStartedAt, true)
                return@withTimeout centralAnswer
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            KeuAiTraceStore.record(context, KeuAiRoute.CENTRAL_BRAIN, System.currentTimeMillis() - requestStartedAt, false)
            failures += "KeuMusic IA central: ${error.message.orEmpty().take(100)}"
        }

        if (candidates.isEmpty()) {
            val answer = offlineReply(question)
            KeuAiTraceStore.record(context, KeuAiRoute.LOCAL_OFFLINE_FALLBACK, System.currentTimeMillis() - requestStartedAt, true)
            return@withTimeout answer
        }

        for (candidate in candidates.take(1)) {
            val cooldownKey = "until_${candidate.provider.name}"
            val cooldownUntil = context.getSharedPreferences(FailoverPrefs, Context.MODE_PRIVATE)
                .getLong(cooldownKey, 0L)
            if (cooldownUntil > System.currentTimeMillis()) {
                failures += "${candidate.provider.name}: em pausa temporária"
                continue
            }

            try {
                val answer = withTimeout(8_000L) {
                    AiTextService.complete(
                    config = AiServiceConfig(
                        provider = candidate.provider,
                        apiKey = candidate.apiKey,
                        customEndpoint = candidate.customEndpoint,
                        model = candidate.model,
                    ),
                    systemPrompt = systemPrompt,
                    userPrompt = userPrompt,
                    temperature = 0.55,
                    maxTokens = 420,
                ).trim()
                }
                if (answer.isBlank()) throw AiServiceException("A inteligência retornou uma resposta vazia.")
                context.getSharedPreferences(FailoverPrefs, Context.MODE_PRIVATE)
                    .edit().remove(cooldownKey).apply()
                KeuAiTraceStore.record(context, KeuAiRoute.PROVIDER_FALLBACK, System.currentTimeMillis() - requestStartedAt, true)
                return@withTimeout answer
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                lastError = error
                failures += "${candidate.provider.name}: ${error.message.orEmpty().take(100)}"
                val status = (error as? AiServiceException)?.statusCode
                val pauseMillis = when {
                    status == 401 || status == 403 -> 5 * 60 * 1000L
                    status == 429 -> 2 * 60 * 1000L
                    status != null && status >= 500 -> 30 * 1000L
                    else -> 45 * 1000L
                }
                context.getSharedPreferences(FailoverPrefs, Context.MODE_PRIVATE)
                    .edit().putLong(cooldownKey, System.currentTimeMillis() + pauseMillis).apply()
            }
        }

        val summary = failures.take(3).joinToString("; ")
        KeuAiTraceStore.record(context, KeuAiRoute.LOCAL_OFFLINE_FALLBACK, System.currentTimeMillis() - requestStartedAt, true)
        return@withTimeout offlineReply(question)
        }
        } catch (timeout: TimeoutCancellationException) {
            KeuAiTraceStore.record(context, KeuAiRoute.CENTRAL_BRAIN, System.currentTimeMillis() - requestStartedAt, false)
            KeuAiTraceStore.record(context, KeuAiRoute.LOCAL_OFFLINE_FALLBACK, System.currentTimeMillis() - requestStartedAt, true)
            return@withContext offlineReply(question)
        }
    }

    private fun offlineReply(question: String): String {
        val normalized = question.lowercase()
        return when {
            normalized in listOf("oi", "olá", "ola", "e aí", "eai", "bom dia", "boa tarde", "boa noite") ||
                normalized.startsWith("tudo bem") ->
                "Olá! Estou por aqui e pronto para ajudar. Pode falar comigo sobre suas músicas ou pedir um comando de reprodução."
            normalized.contains("quem criou") || normalized.contains("seu criador") ->
                "Fui criado por Cleudeson Soares, idealizador do KeuMusic."
            normalized.contains("nao sei o que fazer") || normalized.contains("o que tem pra fazer") ||
                normalized.contains("me indica algo") || normalized.contains("me recomenda algo") ->
                "Se estiver em dúvida, abra a aba Explorar. Lá você pode descobrir músicas, artistas, álbuns, playlists, rádio e vídeos. Se quiser, também posso ajudar a escolher o que ouvir."
            normalized.contains("o que você faz") || normalized.contains("o que voce faz") ||
                normalized.contains("o que pode fazer") || normalized.contains("ajuda") ->
                "Posso ajudar com o KeuMusic e também conversar sobre assuntos gerais quando a conexão inteligente estiver ativa. Para começar, você pode pedir uma música, avançar, voltar, pausar, continuar, embaralhar ou repetir. Se estiver em dúvida sobre o aplicativo, abra a aba Explorar e descubra os recursos disponíveis."
            normalized.contains("seu nome") || normalized.contains("quem é você") || normalized.contains("quem e voce") ->
                "Sou o KeuMusic, mas pode me chamar de Keu. Fui criado por Cleudeson Soares."
            else ->
                "A conexão inteligente está indisponível para perguntas gerais. Os comandos de música continuam locais: diga tocar uma música, próxima, anterior, pausar ou continuar."
        }
    }
}
