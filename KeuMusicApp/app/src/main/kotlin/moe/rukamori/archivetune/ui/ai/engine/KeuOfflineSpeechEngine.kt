/*
 * KeuMusic AI | Offline Brazilian Portuguese speech input
 * Uses sherpa-onnx Whisper multilingual locally; no Android/Google SpeechRecognizer.
 */
package moe.rukamori.archivetune.ui.ai.engine

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.os.Handler
import android.os.Looper
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import androidx.core.content.ContextCompat
import java.io.File
import java.io.FileOutputStream
import java.util.ArrayDeque
import kotlin.math.sqrt

/**
 * Keeps capture and transcription inside the app. Whisper Tiny multilingual is bundled in the APK
 * and copied into app-private storage on first launch; no runtime model download is needed.
 */
class KeuOfflineSpeechEngine(private val context: Context) {
    companion object {
        private const val SAMPLE_RATE = 16_000
        private const val FRAME_SAMPLES = 1_600 // 100 ms
        private const val MODEL_DIR = "keumusic-voice/whisper-tiny"
        private val modelPreparationLock = Any()
    }

    private val main = Handler(Looper.getMainLooper())
    // Adapted from Jarvis (MIT): adaptive microphone gain and noise-floor tracking.
    private val micGain = MicGain()
    @Volatile private var running = false
    @Volatile private var released = false
    @Volatile private var outputActive = false
    @Volatile private var recognizer: OfflineRecognizer? = null
    @Volatile private var worker: Thread? = null
    @Volatile private var activeRecord: AudioRecord? = null
    @Volatile private var onStatus: (String) -> Unit = {}
    @Volatile private var onTranscript: (String) -> Unit = {}

    fun start(status: (String) -> Unit, transcript: (String) -> Unit) {
        onStatus = status
        onTranscript = transcript
        // Do not create a second AudioRecord while a previous worker is still
        // unwinding from an interrupted native read or Whisper decode.
        if (released || running || worker?.isAlive == true) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            postStatus("Permissão de microfone necessária.")
            return
        }
        running = true
        worker = Thread({ loadAndListen() }, "keumusic-offline-voice").also { it.start() }
    }

    fun setOutputActive(active: Boolean) {
        outputActive = active
    }

    fun stop() {
        running = false
        val currentWorker = worker
        currentWorker?.interrupt()
        // AudioRecord.read() may not react to Thread.interrupt(); explicitly stop the
        // active recorder so the foreground service can shut down without a stuck mic.
        runCatching { activeRecord?.stop() }
        runCatching { currentWorker?.join(2_500) }
        // Keep the reference if native decode is still unwinding. A new start() will
        // wait for the worker's finally block instead of opening a second microphone.
        if (currentWorker?.isAlive != true && worker === currentWorker) worker = null
    }

    fun release() {
        released = true
        stop()
        recognizer?.release()
        recognizer = null
    }

    private fun postStatus(value: String) = main.post { if (!released) onStatus(value) }
    private fun postTranscript(value: String) = main.post { if (!released && running) onTranscript(value) }

    private fun modelFiles(): Triple<File, File, File> {
        val dir = File(context.filesDir, MODEL_DIR)
        return Triple(
            File(dir, "tiny-encoder.int8.onnx"),
            File(dir, "tiny-decoder.int8.onnx"),
            File(dir, "tiny-tokens.txt"),
        )
    }

    /**
     * Copies the pre-bundled Whisper model from APK assets into app-private storage.
     * No network access or first-use model download is performed on the device.
     */
    fun prepareModel(): Boolean = synchronized(modelPreparationLock) {
        ensureModelLocked()
    }

    private fun ensureModel(): Boolean = synchronized(modelPreparationLock) {
        ensureModelLocked()
    }

    private fun ensureModelLocked(): Boolean {
        val (encoder, decoder, tokens) = modelFiles()
        if (encoder.isFile && decoder.isFile && tokens.isFile &&
            encoder.length() > 10_000_000L && decoder.length() > 80_000_000L &&
            tokens.length() > 700_000L
        ) return true

        postStatus("Preparando o reconhecimento offline em português a partir do APK...")
        val root = File(context.filesDir, "keumusic-voice").apply { mkdirs() }
        val staging = File(root, "whisper-tiny-staging").apply {
            deleteRecursively()
            mkdirs()
        }
        val bundledFiles = listOf(
            "tiny-encoder.int8.onnx",
            "tiny-decoder.int8.onnx",
            "tiny-tokens.txt",
        )
        try {
            bundledFiles.forEach { name ->
                context.assets.open("$MODEL_DIR/$name").use { input ->
                    FileOutputStream(File(staging, name)).use { output ->
                        input.copyTo(output)
                    }
                }
            }
            val stagedEncoder = File(staging, "tiny-encoder.int8.onnx")
            val stagedDecoder = File(staging, "tiny-decoder.int8.onnx")
            val stagedTokens = File(staging, "tiny-tokens.txt")
            if (stagedEncoder.length() <= 10_000_000L ||
                stagedDecoder.length() <= 80_000_000L ||
                stagedTokens.length() <= 700_000L
            ) {
                error("Os arquivos de reconhecimento incluídos no APK estão incompletos.")
            }
            val finalDir = encoder.parentFile!!
            finalDir.deleteRecursively()
            if (!staging.renameTo(finalDir)) {
                staging.copyRecursively(finalDir, overwrite = true)
                staging.deleteRecursively()
            }
            postStatus("Reconhecimento offline em português pronto • Keu está escutando.")
            return true
        } catch (error: Exception) {
            staging.deleteRecursively()
            throw IllegalStateException(
                "Não encontrei o modelo offline dentro deste APK. Reinstale a versão completa do KeuMusic.",
                error,
            )
        }
    }

    private fun createRecognizer(): OfflineRecognizer {
        val (encoder, decoder, tokens) = modelFiles()
        val model = OfflineModelConfig(
            whisper = OfflineWhisperModelConfig(
                encoder = encoder.absolutePath,
                decoder = decoder.absolutePath,
                language = "pt",
                task = "transcribe",
            ),
            tokens = tokens.absolutePath,
            numThreads = 2,
            provider = "cpu",
            modelType = "whisper",
        )
        return OfflineRecognizer(
            config = OfflineRecognizerConfig(
                featConfig = FeatureConfig(sampleRate = SAMPLE_RATE, featureDim = 80),
                modelConfig = model,
                decodingMethod = "greedy_search",
            ),
        )
    }

    private fun loadAndListen() {
        var retry = 0
        try {
            while (running && !released) {
                try {
                    ensureModel()
                    if (!running || released) break
                    recognizer?.release()
                    recognizer = createRecognizer()
                    postStatus("Voz offline pronta • Keu está escutando dentro do KeuMusic.")
                    captureLoop()
                    if (running && !released) error("A captura do microfone foi encerrada inesperadamente.")
                    retry = 0
                } catch (error: Throwable) {
                    if (!running || released || error is InterruptedException) break
                    runCatching { recognizer?.release() }
                    recognizer = null
                    retry++
                    val waitMs = minOf(30_000L, 2_000L shl (retry - 1).coerceAtMost(4))
                    postStatus(
                        "A voz encontrou um problema: ${error.message ?: "erro desconhecido"}. " +
                            "Vou tentar novamente em ${waitMs / 1_000}s.",
                    )
                    try {
                        Thread.sleep(waitMs)
                    } catch (_: InterruptedException) {
                        break
                    }
                }
            }
        } finally {
            runCatching { worker = null }
        }
    }

    private fun captureLoop() {
        val minBuffer = AudioRecord.getMinBufferSize(
            SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuffer <= 0) error("Microfone incompatível com áudio de 16 kHz.")
        val record = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            maxOf(minBuffer, FRAME_SAMPLES * 4),
        )
        var echo: AcousticEchoCanceler? = null
        try {
            if (record.state != AudioRecord.STATE_INITIALIZED) error("Não foi possível abrir o microfone.")
            activeRecord = record
            if (AcousticEchoCanceler.isAvailable()) {
                echo = runCatching { AcousticEchoCanceler.create(record.audioSessionId)?.apply { enabled = true } }.getOrNull()
            }
            record.startRecording()
            val frame = ShortArray(FRAME_SAMPLES)
            val preRoll = ArrayDeque<FloatArray>()
            val utterance = ArrayList<FloatArray>()
            var speaking = false
            var silenceFrames = 0
            var speechFrames = 0
            while (running && !released) {
                val count = record.read(frame, 0, frame.size)
                if (count == AudioRecord.ERROR_DEAD_OBJECT) {
                    error("O microfone foi desconectado pelo Android.")
                }
                if (count < 0) {
                    error("Falha ao ler áudio do microfone (código $count).")
                }
                if (count == 0) continue
                if (outputActive) {
                    preRoll.clear()
                    utterance.clear()
                    speaking = false
                    silenceFrames = 0
                    continue
                }
                val samples = FloatArray(count) { frame[it] / 32768.0f }
                // Classify the unamplified frame first. Only non-speech frames may
                // update the adaptive noise floor; otherwise continuous speech gradually
                // raises the VAD threshold until normal commands are ignored.
                val rawRms = MicGain.rms(samples)
                val voiceThreshold = maxOf(0.0015f, micGain.noiseFloor * 3.2f)
                val voiced = rawRms > voiceThreshold
                micGain.process(samples, learn = !voiced)
                if (!speaking) {
                    preRoll.addLast(samples)
                    while (preRoll.size > 5) preRoll.removeFirst()
                    if (voiced) {
                        speaking = true
                        speechFrames = 0
                        silenceFrames = 0
                        preRoll.forEach { utterance.add(it) }
                        preRoll.clear()
                    }
                } else {
                    utterance.add(samples)
                    if (voiced) {
                        speechFrames++
                        silenceFrames = 0
                    } else {
                        silenceFrames++
                    }
                    if (utterance.size >= 150 || (silenceFrames >= 7 && speechFrames >= 2)) {
                        if (speechFrames >= 2) transcribe(utterance)
                        utterance.clear()
                        preRoll.clear()
                        speaking = false
                        silenceFrames = 0
                        speechFrames = 0
                    }
                }
            }
        } finally {
            runCatching { record.stop() }
            record.release()
            if (activeRecord === record) activeRecord = null
            echo?.release()
        }
    }

    private fun transcribe(frames: List<FloatArray>) {
        val activeRecognizer = recognizer ?: return
        postStatus("Keu está entendendo o que você falou...")
        val samples = frames.flatMap { it.asIterable() }.toFloatArray()
        val stream = activeRecognizer.createStream()
        try {
            stream.acceptWaveform(samples, SAMPLE_RATE)
            activeRecognizer.decode(stream)
            val text = activeRecognizer.getResult(stream).text.trim()
            if (text.isNotBlank()) {
                postTranscript(text)
            } else {
                postStatus("Não entendi. Pode repetir chamando: Keu.")
            }
        } finally {
            stream.release()
        }
    }
}
