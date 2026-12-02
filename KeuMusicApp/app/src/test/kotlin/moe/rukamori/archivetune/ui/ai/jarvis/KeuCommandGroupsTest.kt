package moe.rukamori.archivetune.ui.ai.jarvis

import org.junit.Assert.assertEquals
import org.junit.Test

class KeuCommandGroupsTest {
    @Test
    fun conversationAndCommandModesSwitchLikeIaoff() {
        val groups = KeuCommandGroups()
        assertEquals(KeuCommandIntent.GREETING, groups.route("Oi!").intent)
        assertEquals(KeuCommandIntent.ENTER_COMMANDS, groups.route("Comando").intent)
        assertEquals(KeuCommandGroup.PLAYBACK, groups.activeGroup)
        assertEquals(KeuCommandIntent.NEXT, groups.route("Próxima música").intent)
    }

    @Test
    fun radioAndVideoHaveDedicatedCommandGroups() {
        val groups = KeuCommandGroups(KeuCommandGroup.PLAYBACK)
        assertEquals(KeuCommandIntent.OPEN_RADIO, groups.route("Abrir rádio").intent)
        assertEquals(KeuCommandGroup.RADIO, groups.activeGroup)
        assertEquals(KeuCommandIntent.NEXT_STATION, groups.route("Próxima estação").intent)

        groups.select(KeuCommandGroup.PLAYBACK)
        assertEquals(KeuCommandIntent.OPEN_VIDEO, groups.route("Keu Tube").intent)
        assertEquals(KeuCommandGroup.VIDEO, groups.activeGroup)
    }

    @Test
    fun unknownUtteranceDoesNotTriggerAnAction() {
        val groups = KeuCommandGroups(KeuCommandGroup.PLAYBACK)
        assertEquals(KeuCommandIntent.UNKNOWN, groups.route("abre a geladeira").intent)
        assertEquals(KeuCommandGroup.PLAYBACK, groups.activeGroup)
    }

    @Test
    fun commandWordsAreAccentInsensitive() {
        val groups = KeuCommandGroups(KeuCommandGroup.PLAYBACK)
        assertEquals(KeuCommandIntent.VOLUME_UP, groups.route("aumentar volúme").intent)
        assertEquals(KeuCommandIntent.GOODBYE, groups.route("tchau").intent)
    }
}
