package moe.rukamori.archivetune.ui.ai.jarvis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
    fun wakeWordIsRemovedBeforeRoutingAndReported() {
        val groups = KeuCommandGroups(KeuCommandGroup.PLAYBACK)
        val routed = groups.route("KeuMusic, próxima música por favor")
        assertEquals(KeuCommandIntent.NEXT, routed.intent)
        assertTrue(routed.wakeWordDetected)
    }

    @Test
    fun requestedTrackIsExtractedWithoutExecutingIt() {
        val groups = KeuCommandGroups()
        val routed = groups.route("Keu, toca a música Evidências")
        assertEquals(KeuCommandIntent.PLAY_REQUESTED_TRACK, routed.intent)
        assertEquals("evidencias", routed.requestedTrack)
        assertTrue(routed.wakeWordDetected)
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
    fun conversationCanNavigateToExploreAndSearch() {
        val groups = KeuCommandGroups()
        assertEquals(KeuCommandIntent.OPEN_EXPLORE, groups.route("Keu, abre o explorar").intent)
        assertEquals(KeuCommandIntent.OPEN_SEARCH, groups.route("abrir pesquisa de música").intent)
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
