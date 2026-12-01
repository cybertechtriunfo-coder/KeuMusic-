package moe.rukamori.archivetune.ui.ai.jarvis

import org.junit.Assert.assertEquals
import org.junit.Test

class JarvisVoiceSessionTest {
    @Test
    fun ignoresSpeechUntilWakePhrase() {
        val session = JarvisVoiceSession()
        assertEquals(JarvisVoiceEvent.Ignored, session.onTranscript("bom dia", 100))
        assertEquals(JarvisVoiceEvent.WakeAcknowledged, session.onTranscript("Oi, Keu!", 200))
        assertEquals(JarvisVoiceMode.COMMAND, session.mode)
    }

    @Test
    fun wakePhraseAndCommandInOneBreath() {
        val session = JarvisVoiceSession()
        assertEquals(
            JarvisVoiceEvent.Command("toque musica"),
            session.onTranscript("KeuMusic, toque música", 100),
        )
        assertEquals(JarvisVoiceMode.GUARD, session.mode)
    }

    @Test
    fun guardModeTreatsNewSpeechAsBargeIn() {
        val session = JarvisVoiceSession()
        session.onTranscript("Keu", 100)
        assertEquals(JarvisVoiceEvent.Command("próxima música"), session.onTranscript("próxima música", 200))
        assertEquals(JarvisVoiceMode.GUARD, session.mode)
        assertEquals(JarvisVoiceEvent.Interrupt("qualquer coisa"), session.onTranscript("qualquer coisa", 300))
        assertEquals(JarvisVoiceMode.COMMAND, session.mode)
    }

    @Test
    fun completedCommandReturnsToWakeStandbyAfterAssistantFinishes() {
        val session = JarvisVoiceSession()
        session.onTranscript("Keu", 100)
        session.onAssistantStarted("Estou ouvindo", 150)
        session.onAssistantFinished()
        assertEquals(JarvisVoiceMode.COMMAND, session.mode)
        session.onTranscript("próxima música", 200)
        session.onAssistantStarted("Próxima música", 250)
        session.onAssistantFinished()
        assertEquals(JarvisVoiceMode.WAKE, session.mode)
    }

    @Test
    fun assistantEchoIsIgnoredDuringGuardWindow() {
        val session = JarvisVoiceSession()
        session.onAssistantStarted("Olá, senhor. Estou ouvindo.", 1_000)
        assertEquals(JarvisVoiceEvent.Ignored, session.onTranscript("estou ouvindo", 1_500))
    }

    @Test
    fun speechCanInterruptAssistantAfterEchoWindow() {
        val session = JarvisVoiceSession()
        session.onAssistantStarted("Resposta longa", 1_000)
        assertEquals(JarvisVoiceEvent.Interrupt("pare"), session.onTranscript("pare", 3_000))
        assertEquals(JarvisVoiceMode.COMMAND, session.mode)
    }

    @Test
    fun assistantEchoIsStillRejectedImmediatelyAfterBargeIn() {
        val session = JarvisVoiceSession()
        session.onAssistantStarted("Estou procurando sua música", 1_000)
        session.onSpeechStarted()
        val now = System.nanoTime() / 1_000_000L
        assertEquals(JarvisVoiceEvent.Ignored, session.onTranscript("procurando sua música", now))
        assertEquals(JarvisVoiceMode.COMMAND, session.mode)
    }

    @Test
    fun deafModeSuppressesAllTranscriptsUntilResumed() {
        val session = JarvisVoiceSession()
        session.enterDeafMode()
        assertEquals(JarvisVoiceEvent.Ignored, session.onTranscript("Keu", 1_000))
        session.leaveDeafMode()
        assertEquals(JarvisVoiceEvent.WakeAcknowledged, session.onTranscript("Keu", 2_000))
    }
}
