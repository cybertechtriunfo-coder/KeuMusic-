/*
 * KeuMusic (2026) | Modified work by MuwMix
 * Muse/Moshi binary WebSocket protocol adapter
 * Moshi protocol reference: aimuseagent/kyutai-moshi client/src/protocol/encoder.ts
 * MIT-compatible protocol implementation; see upstream license notices.
 */
package moe.rukamori.archivetune.ui.ai.muse

import java.nio.charset.StandardCharsets

sealed interface MoshiServerMessage {
    data object Handshake : MoshiServerMessage
    data class Audio(val opusPacket: ByteArray) : MoshiServerMessage
    data class Text(val value: String) : MoshiServerMessage
    data class ColoredText(val color: Int, val value: String) : MoshiServerMessage
    data class Control(val action: Action) : MoshiServerMessage
    data class Metadata(val json: String) : MoshiServerMessage
    data class Error(val message: String) : MoshiServerMessage
    data object Ping : MoshiServerMessage

    enum class Action(val wireValue: Int) {
        START(0), END_TURN(1), PAUSE(2), RESTART(3)
    }
}

/**
 * Moshi's current server protocol is binary and intentionally small:
 * 0x00 handshake, 0x01 Opus audio, 0x02 UTF-8 text, 0x03 control,
 * 0x04 JSON metadata, 0x05 error, 0x06 ping, 0x07 colored text.
 *
 * The server accepts raw Opus audio packets prefixed with 0x01 at /api/chat.
 * It sends a one-byte 0x00 handshake after the WebSocket is accepted.
 */
object MoshiWireProtocol {
    fun encodeAudio(opusPacket: ByteArray): ByteArray {
        require(opusPacket.isNotEmpty()) { "Opus packet cannot be empty" }
        return byteArrayOf(0x01) + opusPacket
    }

    fun decodeServerMessage(frame: ByteArray): MoshiServerMessage {
        require(frame.isNotEmpty()) { "Moshi frame cannot be empty" }
        val type = frame[0].toInt() and 0xff
        val payload = frame.copyOfRange(1, frame.size)
        return when (type) {
            0x00 -> {
                require(payload.isEmpty()) { "Handshake frame must not contain a payload" }
                MoshiServerMessage.Handshake
            }
            0x01 -> MoshiServerMessage.Audio(payload)
            0x02 -> MoshiServerMessage.Text(payload.toString(StandardCharsets.UTF_8))
            0x03 -> {
                require(payload.size == 1) { "Control frame must contain one action byte" }
                MoshiServerMessage.Control(
                    MoshiServerMessage.Action.values().firstOrNull { it.wireValue == (payload[0].toInt() and 0xff) }
                        ?: error("Unknown Moshi control action")
                )
            }
            0x04 -> MoshiServerMessage.Metadata(payload.toString(StandardCharsets.UTF_8))
            0x05 -> MoshiServerMessage.Error(payload.toString(StandardCharsets.UTF_8))
            0x06 -> {
                require(payload.isEmpty()) { "Ping frame must not contain a payload" }
                MoshiServerMessage.Ping
            }
            0x07 -> {
                require(payload.isNotEmpty()) { "Colored text frame is missing its color byte" }
                MoshiServerMessage.ColoredText(
                    payload[0].toInt() and 0xff,
                    payload.copyOfRange(1, payload.size).toString(StandardCharsets.UTF_8)
                )
            }
            else -> error("Unknown Moshi message type: $type")
        }
    }
}
