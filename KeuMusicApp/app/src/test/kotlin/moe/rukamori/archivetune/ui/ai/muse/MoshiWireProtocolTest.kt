package moe.rukamori.archivetune.ui.ai.muse

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class MoshiWireProtocolTest {
    @Test
    fun encodesOpusAudioWithMoshiMessagePrefix() {
        assertArrayEquals(byteArrayOf(1, 10, 20, 30), MoshiWireProtocol.encodeAudio(byteArrayOf(10, 20, 30)))
    }

    @Test
    fun decodesServerHandshake() {
        assertEquals(MoshiServerMessage.Handshake, MoshiWireProtocol.decodeServerMessage(byteArrayOf(0)))
    }

    @Test
    fun decodesUtf8TextTokens() {
        assertEquals(MoshiServerMessage.Text("Olá, senhor!"), MoshiWireProtocol.decodeServerMessage(byteArrayOf(2) + "Olá, senhor!".toByteArray()))
    }

    @Test
    fun decodesAudioPacketsWithoutChangingBytes() {
        val packet = byteArrayOf(1, 4, 5, 6)
        val decoded = MoshiWireProtocol.decodeServerMessage(packet) as MoshiServerMessage.Audio
        assertArrayEquals(byteArrayOf(4, 5, 6), decoded.opusPacket)
    }

    @Test
    fun decodesColoredTextAndControlFrames() {
        assertEquals(MoshiServerMessage.ColoredText(5, "Keu"), MoshiWireProtocol.decodeServerMessage(byteArrayOf(7, 5) + "Keu".toByteArray()))
        assertEquals(MoshiServerMessage.Control(MoshiServerMessage.Action.END_TURN), MoshiWireProtocol.decodeServerMessage(byteArrayOf(3, 1)))
    }

    @Test
    fun rejectsEmptyFramesAndUnknownTypes() {
        try {
            MoshiWireProtocol.decodeServerMessage(byteArrayOf())
            throw AssertionError("Expected empty frame rejection")
        } catch (_: IllegalArgumentException) {
        }
        try {
            MoshiWireProtocol.decodeServerMessage(byteArrayOf(99))
            throw AssertionError("Expected unknown type rejection")
        } catch (_: IllegalStateException) {
        }
    }
}
