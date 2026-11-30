/*
 * KeuMusic (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ai.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KeuAiTextRouterTest {
    @Test
    fun retryableFailureAdvancesToNextProvider() = runTest {
        val calls = mutableListOf<String>()
        val first = FakeProvider("first") {
            calls += "first"
            KeuAiResult.Failure(
                KeuAiFailure(KeuAiFailureCode.NETWORK, "temporarily unavailable", retryable = true),
            )
        }
        val second = FakeProvider("second") {
            calls += "second"
            KeuAiResult.Success(KeuAiAnswer("Olá.", "second"))
        }

        val result = KeuAiTextRouter(listOf(first, second), listOf("first", "second"))
            .generate(sampleRequest())

        assertTrue(result is KeuAiResult.Success)
        assertEquals(listOf("first", "second"), calls)
        assertEquals("second", (result as KeuAiResult.Success).value.providerId)
    }

    @Test
    fun nonRetryableFailureStopsRouting() = runTest {
        val calls = mutableListOf<String>()
        val first = FakeProvider("first") {
            calls += "first"
            KeuAiResult.Failure(
                KeuAiFailure(KeuAiFailureCode.AUTHENTICATION, "Provider authorization failed", retryable = false),
            )
        }
        val second = FakeProvider("second") {
            calls += "second"
            KeuAiResult.Success(KeuAiAnswer("Should not execute.", "second"))
        }

        val result = KeuAiTextRouter(listOf(first, second), listOf("first", "second"))
            .generate(sampleRequest())

        assertTrue(result is KeuAiResult.Failure)
        assertEquals(listOf("first"), calls)
    }

    @Test
    fun providerOrderIsDeterministicAndUnknownIdsAreIgnored() = runTest {
        val calls = mutableListOf<String>()
        val a = FakeProvider("a") {
            calls += "a"
            KeuAiResult.Success(KeuAiAnswer("A", "a"))
        }
        val b = FakeProvider("b") {
            calls += "b"
            KeuAiResult.Success(KeuAiAnswer("B", "b"))
        }

        KeuAiTextRouter(listOf(a, b), listOf("missing", "b", "a")).generate(sampleRequest())

        assertEquals(listOf("b"), calls)
    }

    @Test
    fun cancellationIsPropagated() = runTest {
        val provider = FakeProvider("first") { throw CancellationException("cancelled") }

        try {
            KeuAiTextRouter(listOf(provider), listOf("first")).generate(sampleRequest())
            throw AssertionError("Expected cancellation")
        } catch (_: CancellationException) {
            // Expected: a cancelled UI or lifecycle scope must stop the request.
        }
    }

    @Test
    fun officialVoiceProfileRemainsStable() {
        assertEquals("elevenlabs", KeuAiVoiceProfile.OFFICIAL.providerId)
        assertEquals("sexRxKxholSce3sSnQb", KeuAiVoiceProfile.OFFICIAL.voiceId)
        assertEquals("pt-BR", KeuAiVoiceProfile.OFFICIAL.languageTag)
    }

    private fun sampleRequest() = KeuAiConversationRequest(
        turns = listOf(KeuAiTurn(KeuAiRole.USER, "Olá, Keu.")),
    )

    private class FakeProvider(
        override val providerId: String,
        private val response: suspend () -> KeuAiResult<KeuAiAnswer>,
    ) : KeuAiTextProvider {
        override suspend fun generate(request: KeuAiConversationRequest): KeuAiResult<KeuAiAnswer> =
            response()
    }
}
