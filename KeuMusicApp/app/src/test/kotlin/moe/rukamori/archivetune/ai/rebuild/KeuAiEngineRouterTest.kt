package moe.rukamori.archivetune.ai.rebuild

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KeuAiEngineRouterTest {
    private class FakeEngine(
        override val id: String,
        override val kind: KeuAiEngineKind,
        private val available: Boolean = true,
        private val output: String = "resposta",
    ) : KeuAiInferenceEngine {
        var calls = 0
        override fun isAvailable() = available
        override suspend fun generate(request: KeuAiRequest): KeuAiResponse {
            calls++
            return KeuAiResponse(output, id, "test-model", 1)
        }
    }

    @Test
    fun localEngineHasPriorityOverRemote() = runBlocking {
        val local = FakeEngine("local", KeuAiEngineKind.LOCAL)
        val remote = FakeEngine("remote", KeuAiEngineKind.REMOTE)
        val result = KeuAiEngineRouter(listOf(remote, local))
            .generate(KeuAiRequest("oi"), allowRemoteFallback = true)
        assertTrue(result is KeuAiRoutingResult.Success)
        assertEquals(1, local.calls)
        assertEquals(0, remote.calls)
    }

    @Test
    fun remoteFallbackIsNotUsedUnlessExplicitlyAllowed() = runBlocking {
        val remote = FakeEngine("remote", KeuAiEngineKind.REMOTE)
        val result = KeuAiEngineRouter(listOf(remote))
            .generate(KeuAiRequest("oi"), allowRemoteFallback = false)
        assertTrue(result is KeuAiRoutingResult.Unavailable)
        assertEquals(0, remote.calls)
    }

    @Test
    fun blankLocalResponseFallsBackToRemoteWhenAllowed() = runBlocking {
        val local = FakeEngine("local", KeuAiEngineKind.LOCAL, output = " ")
        val remote = FakeEngine("remote", KeuAiEngineKind.REMOTE)
        val result = KeuAiEngineRouter(listOf(local, remote))
            .generate(KeuAiRequest("oi"), allowRemoteFallback = true)
        assertTrue(result is KeuAiRoutingResult.Success)
        assertEquals("remote", (result as KeuAiRoutingResult.Success).response.engineId)
    }
}
