package moe.rukamori.archivetune.ui.ai.muse

import org.junit.Assert.assertEquals
import org.junit.Test

class MuseVoiceSessionTest {
    @Test
    fun ignoresSpeechUntilWakePhrase() {
        val session = MuseVoiceSession()
        assertEquals(MuseVoiceEvent.Ignored, session.onTranscript("bom dia", 100))
        assertEquals(MuseVoiceEvent.WakeAcknowledged, session.onTranscript("Oi, Keu!", 200))
        assertEquals(MuseVoiceMode.COMMAND, session.mode)
    }

    @Test
    fun wakePhraseAndCommandInOneBreath() {
        val session = MuseVoiceSession()
        assertEquals(MuseVoiceEvent.Command("toque musica"), session.onTranscript("KeuMusic, toque música", 100))
        assertEquals(MuseVoiceMode.GUARD, session.mode)
    }

    @Test
    fun guardModeTreatsNewSpeechAsBargeIn() {
        val session = MuseVoiceSession()
        session.onTranscript("Keu", 100)
        assertEquals(MuseVoiceEvent.Command("próxima música"), session.onTranscript("próxima música", 200))
        assertEquals(MuseVoiceMode.GUARD, session.mode)
        assertEquals(MuseVoiceEvent.Interrupt("qualquer coisa"), session.onTranscript("qualquer coisa", 300))
        assertEquals(MuseVoiceMode.COMMAND, session.mode)
    }

    @Test
    fun completedCommandReturnsToWakeStandbyAfterAssistantFinishes() {
        val session = MuseVoiceSession()
        session.onTranscript("Keu", 100)
        session.onAssistantStarted("Estou ouvindo", 150)
        session.onAssistantFinished()
        assertEquals(MuseVoiceMode.COMMAND, session.mode)
        session.onTranscript("próxima música", 200)
        session.onAssistantStarted("Próxima música", 250)
        session.onAssistantFinished()
        assertEquals(MuseVoiceMode.WAKE, session.mode)
    }

    @Test
    fun assistantEchoIsIgnoredDuringGuardWindow() {
        val session = MuseVoiceSession()
        session.onAssistantStarted("Olá, senhor. Estou ouvindo.", 1_000)
        assertEquals(MuseVoiceEvent.Ignored, session.onTranscript("estou ouvindo", 1_500))
    }

    @Test
    fun speechCanInterruptAssistantAfterEchoWindow() {
        val session = MuseVoiceSession()
        session.onAssistantStarted("Resposta longa", 1_000)
        assertEquals(MuseVoiceEvent.Interrupt("pare"), session.onTranscript("pare", 3_000))
        assertEquals(MuseVoiceMode.COMMAND, session.mode)
    }

    @Test
    fun assistantEchoIsStillRejectedImmediatelyAfterBargeIn() {
        val session = MuseVoiceSession()
        session.onAssistantStarted("Estou procurando sua música", 1_000)
        session.onSpeechStarted()
        val now = System.nanoTime() / 1_000_000L
        assertEquals(MuseVoiceEvent.Ignored, session.onTranscript("procurando sua música", now))
        assertEquals(MuseVoiceMode.COMMAND, session.mode)
    }

    @Test
    fun deafModeSuppressesAllTranscriptsUntilResumed() {
        val session = MuseVoiceSession()
        session.enterDeafMode()
        assertEquals(MuseVoiceEvent.Ignored, session.onTranscript("Keu", 1_000))
        session.leaveDeafMode()
        assertEquals(MuseVoiceEvent.WakeAcknowledged, session.onTranscript("Keu", 2_000))
    }
}
