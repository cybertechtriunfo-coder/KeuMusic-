/*
 * KeuMusic (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ai.core

import kotlinx.coroutines.CancellationException

/**
 * Routes a request through an explicit provider order.
 *
 * Only failures marked retryable may advance to the next provider. Cancellation is
 * always propagated, and raw exceptions are never exposed to the conversation UI.
 */
class KeuAiTextRouter(
    providers: List<KeuAiTextProvider>,
    providerOrder: List<String>,
) {
    private val providersById: Map<String, KeuAiTextProvider> = providers.associateBy { it.providerId }
    private val orderedProviders: List<KeuAiTextProvider>

    init {
        require(providers.map { it.providerId }.distinct().size == providers.size) {
            "Provider IDs must be unique"
        }
        require(providerOrder.distinct().size == providerOrder.size) {
            "Provider order must not contain duplicates"
        }
        orderedProviders = providerOrder.mapNotNull(providersById::get)
    }

    suspend fun generate(request: KeuAiConversationRequest): KeuAiResult<KeuAiAnswer> {
        if (orderedProviders.isEmpty()) {
            return KeuAiResult.Failure(
                KeuAiFailure(
                    code = KeuAiFailureCode.UNAVAILABLE,
                    safeMessage = "A conexão inteligente está indisponível no momento.",
                    retryable = true,
                ),
            )
        }

        var lastFailure: KeuAiFailure? = null

        for (provider in orderedProviders) {
            val result = try {
                provider.generate(request)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                KeuAiResult.Failure(
                    KeuAiFailure(
                        code = KeuAiFailureCode.NETWORK,
                        safeMessage = "Não foi possível conectar ao serviço de inteligência.",
                        retryable = true,
                    ),
                )
            }

            when (result) {
                is KeuAiResult.Success -> return result
                is KeuAiResult.Failure -> {
                    lastFailure = result.reason
                    if (!result.reason.retryable) return result
                }
            }
        }

        return KeuAiResult.Failure(
            lastFailure ?: KeuAiFailure(
                code = KeuAiFailureCode.UNAVAILABLE,
                safeMessage = "A conexão inteligente está indisponível no momento.",
                retryable = true,
            ),
        )
    }
}
