package moe.rukamori.archivetune.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class KeuAiLocalFirstRouterTest {
    @Test
    fun greetingIsHandledWithoutCloud() {
        val decision = KeuAiLocalFirstRouter.decide("Olá, Keu!")
        assertEquals(KeuAiRoute.LOCAL_RULES, decision.route)
        assertNotNull(decision.answer)
    }

    @Test
    fun creatorQuestionIsHandledWithoutCloud() {
        val decision = KeuAiLocalFirstRouter.decide("Quem criou você?")
        assertEquals(KeuAiRoute.LOCAL_RULES, decision.route)
        assertEquals(
            "Fui criado por Cleudeson Soares, idealizador do KeuMusic.",
            decision.answer,
        )
    }

    @Test
    fun discoverySuggestionIsHandledWithoutCloud() {
        val decision = KeuAiLocalFirstRouter.decide("Não sei o que fazer no aplicativo")
        assertEquals(KeuAiRoute.LOCAL_RULES, decision.route)
        assertNotNull(decision.answer)
    }

    @Test
    fun generalQuestionIsRoutedToCentralBrain() {
        val decision = KeuAiLocalFirstRouter.decide("Explique como funciona a gravidade")
        assertEquals(KeuAiRoute.CENTRAL_BRAIN, decision.route)
        assertNull(decision.answer)
    }
}
