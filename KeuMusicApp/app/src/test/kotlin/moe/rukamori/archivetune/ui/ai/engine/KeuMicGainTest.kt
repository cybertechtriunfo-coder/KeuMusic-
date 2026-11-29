package moe.rukamori.archivetune.ui.ai.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KeuMicGainTest {
    @Test
    fun continuousSpeechDoesNotRaiseTheNoiseFloor() {
        val gain = MicGain()
        val initialNoiseFloor = gain.noiseFloor

        repeat(500) {
            val frame = FloatArray(1_600) { 0.025f }
            val rawRms = MicGain.rms(frame)
            val threshold = maxOf(0.0015f, gain.noiseFloor * 3.2f)
            val voiced = rawRms > threshold
            gain.process(frame, learn = !voiced)
        }

        assertEquals(initialNoiseFloor, gain.noiseFloor, 0.000001f)
    }

    @Test
    fun quietFramesCanStillLowerTheNoiseFloor() {
        val gain = MicGain()
        repeat(10) {
            gain.process(FloatArray(1_600) { 0.0001f }, learn = true)
        }

        assertTrue(gain.noiseFloor < 0.0005f)
    }
}
