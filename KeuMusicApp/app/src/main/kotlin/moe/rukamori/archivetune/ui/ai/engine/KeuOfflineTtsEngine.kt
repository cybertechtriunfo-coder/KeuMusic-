/*
 * KeuMusic AI | Offline Brazilian Portuguese male voice
 * Piper Cadu medium via sherpa-onnx. The model and Brazilian Portuguese phonemes are bundled in the APK.
 */
package moe.rukamori.archivetune.ui.ai.engine

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import android.media.MediaPlayer
import org.json.JSONObject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class KeuOfflineTtsEngine(private val context: Context) {
    companion object {
        private const val MODEL_DIR = "piper-pt-br-cadu-medium"
        private const val MODEL_FILE = "pt_BR-cadu-medium.onnx"
        private val voiceFilesMutex = Mutex()
    }

    private val main = Handler(Looper.getMainLooper())
    private val initializationLock = voiceFilesMutex
    @Volatile private var tts: OfflineTts? = null
    @Volatile private var currentTrack: AudioTrack? = null
    @Volatile private var released = false

    /**
     * Copies the bundled voice files without loading the native synthesizer.
     * The app runs this during startup so activation does not trigger a model download.
     */
    suspend fun prepareAssets(onStatus: (String) -> Unit = {}) {
        withContext(Dispatchers.IO) {
            if (released) return@withContext
            initializationLock.withLock {
                if (released) return@withLock
                ensureVoiceFiles { message -> main.post { onStatus(message) } }
            }
        }
    }

    suspend fun initialize(onStatus: (String) -> Unit = {}) {
        withContext(Dispatchers.IO) {
            if (released) error("O mecanismo de voz foi encerrado.")
            if (tts != null) return@withContext
            initializationLock.withLock {
                if (released) error("O mecanismo de voz foi encerrado.")
                if (tts != null) return@withLock

                val directory = ensureVoiceFiles { message -> main.post { onStatus(message) } }
                main.post { onStatus("Arquivos de voz instalados • carregando o cérebro de fala do Keu...") }
                val vits = OfflineTtsVitsModelConfig(
                    model = File(directory, MODEL_FILE).absolutePath,
                    tokens = File(directory, "tokens.txt").absolutePath,
                    dataDir = File(directory, "espeak-ng-data").absolutePath,
                    noiseScale = 0.5f,
                    noiseScaleW = 0.333f,
                    lengthScale = 1.0f,
                )
                val config = OfflineTtsConfig(
                    model = OfflineTtsModelConfig(vits = vits, numThreads = 2, provider = "cpu"),
                )
                main.post { onStatus("Inicializando a voz neural masculina pt-BR...") }
                tts = OfflineTts(config = config)
                main.post { onStatus("Voz masculina do Keu pronta • preparando a primeira resposta...") }
            }
        }
    }

    suspend fun speak(
        text: String,
        onStart: () -> Unit = {},
        onDone: () -> Unit = {},
        onError: (String) -> Unit = {},
    ) = withContext(Dispatchers.IO) {
        val engine = tts ?: error("A voz masculina ainda está sendo preparada.")
        val spokenText = text.trim().take(1_200)
        if (spokenText.isBlank()) return@withContext
        var track: AudioTrack? = null
        try {
            var sampleRate = 0
            var totalWritten = 0L
            val pieces = KeuSpeechChunks.split(spokenText, first = 72, max = 150)
            for (piece in pieces) {
                if (released || (track != null && currentTrack !== track)) break
                val generated = engine.generate(piece, sid = 0, speed = 0.96f)
                if (generated.samples.isEmpty() || generated.sampleRate <= 0) continue
                if (sampleRate == 0) sampleRate = generated.sampleRate
                if (generated.sampleRate != sampleRate) error("A voz mudou a frequência de áudio durante a resposta.")
                val samples = KeuVoiceEffects.process(generated.samples, generated.sampleRate)
                if (track == null) {
                    // PCM 16-bit is the most widely supported AudioTrack output
                    // format across Android OEM audio HALs. Some devices report
                    // PCM_FLOAT support but silently produce no audible output.
                    val minBuffer = AudioTrack.getMinBufferSize(
                        sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT,
                    )
                    if (minBuffer <= 0) error("O aparelho não aceita saída de áudio PCM 16-bit (código $minBuffer).")
                    val format = AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                    val attributes = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                    track = AudioTrack.Builder()
                        .setAudioAttributes(attributes)
                        .setAudioFormat(format)
                        .setBufferSizeInBytes(maxOf(minBuffer, 16_384))
                        .setTransferMode(AudioTrack.MODE_STREAM)
                        .build()
                    if (track.state != AudioTrack.STATE_INITIALIZED) error("Não foi possível iniciar a saída de áudio.")
                    currentTrack = track
                    track.play()
                    main.post(onStart)
                }
                // Convert sherpa's normalized float samples to signed PCM16.
                // AudioTrack.write(ShortArray) is supported consistently on Android 8+.
                val pcm16 = ShortArray(samples.size) { index ->
                    (samples[index].coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                }
                var offset = 0
                while (offset < pcm16.size && !released && currentTrack === track) {
                    val written = track.write(pcm16, offset, minOf(2_048, pcm16.size - offset), AudioTrack.WRITE_BLOCKING)
                    if (written < 0) error("Falha ao reproduzir a voz (AudioTrack.write=$written).")
                    if (written == 0) Thread.sleep(8) else {
                        offset += written
                        totalWritten += written
                    }
                }
                if (released || currentTrack !== track) break
            }
            val activeTrack = track
            if (activeTrack != null && totalWritten > 0) {
                while (!released && currentTrack === activeTrack &&
                    activeTrack.playState == AudioTrack.PLAYSTATE_PLAYING &&
                    activeTrack.playbackHeadPosition.toLong() < totalWritten
                ) Thread.sleep(20)
                if (!released && currentTrack === activeTrack) main.post(onDone)
            } else if (!released) {
                error("O sintetizador não gerou áudio para a resposta.")
            }
        } catch (error: Throwable) {
            if (error is CancellationException) throw error
            main.post { onError(error.message ?: "Falha ao sintetizar a voz.") }
            throw error
        } finally {
            if (currentTrack === track) currentTrack = null
            runCatching {
                if (track?.state == AudioTrack.STATE_INITIALIZED) {
                    if (track.playState == AudioTrack.PLAYSTATE_PLAYING) track.stop()
                    track.release()
                }
            }
        }
    }

    fun stop() {
        val track = currentTrack
        currentTrack = null
        runCatching {
            if (track?.state == AudioTrack.STATE_INITIALIZED) {
                track.pause()
                track.flush()
                track.stop()
                track.release()
            }
        }
    }

    fun release() {
        released = true
        stop()
        runCatching { tts?.release() }
        tts = null
    }

    /**
     * Installs the verified male pt-BR voice and pronunciation data bundled in the APK.
     * There are no first-use downloads on the user's device.
     */
    private fun ensureVoiceFiles(onStatus: (String) -> Unit): File {
        val root = File(context.filesDir, "keumusic-voice").apply { mkdirs() }
        val finalDir = File(root, MODEL_DIR)
        if (isVoiceReady(finalDir)) return finalDir

        onStatus("Preparando a voz masculina do Keu a partir dos arquivos do APK...")
        val staging = File(root, "$MODEL_DIR-staging").apply {
            deleteRecursively()
            mkdirs()
        }
        try {
            val assetRoot = "keumusic-voice/$MODEL_DIR"
            copyAssetTree(assetRoot, staging)
            if (!isVoiceReady(staging)) {
                error("Os arquivos da voz masculina incluídos no APK estão incompletos.")
            }
            finalDir.deleteRecursively()
            if (!staging.renameTo(finalDir)) {
                staging.copyRecursively(finalDir, overwrite = true)
                staging.deleteRecursively()
            }
            onStatus("Voz masculina offline pt-BR instalada • Keu está pronto para responder.")
            return finalDir
        } catch (error: Exception) {
            staging.deleteRecursively()
            throw IllegalStateException(
                "Não encontrei a voz masculina offline dentro deste APK. Reinstale a versão completa do KeuMusic.",
                error,
            )
        }
    }

    private fun copyAssetTree(assetPath: String, destination: File) {
        val children = context.assets.list(assetPath).orEmpty()
        if (children.isNotEmpty()) {
            destination.mkdirs()
            children.forEach { child ->
                copyAssetTree("$assetPath/$child", File(destination, child))
            }
        } else {
            destination.parentFile?.mkdirs()
            context.assets.open(assetPath).use { input ->
                FileOutputStream(destination).use { output -> input.copyTo(output) }
            }
        }
    }

    private fun isVoiceReady(dir: File): Boolean =
        File(dir, MODEL_FILE).let { it.isFile && it.length() > 20_000_000L } &&
            File(dir, "tokens.txt").let { it.isFile && it.length() > 500L } &&
            File(dir, "espeak-ng-data/phontab").isFile


}


/**
 * Official KeuMusic cloud voice. The ElevenLabs key remains server-side in Cloudflare;
 * the Android app only calls the protected Worker endpoint and receives MP3 audio.
 */
class KeuElevenLabsTtsEngine(private val context: Context) {
    companion object {
        private const val SPEECH_ENDPOINT =
            "https://keumusic-ia-voice-v2.cybertech-triunfo.workers.dev/v1/speech"
    }

    @Volatile private var activePlayer: MediaPlayer? = null

    suspend fun speak(
        text: String,
        onStart: () -> Unit = {},
        onDone: () -> Unit = {},
    ) {
        val spokenText = text.trim().take(1_200)
        if (spokenText.isBlank()) return

        val audioFile = withContext(Dispatchers.IO) {
            val connection = (URL(SPEECH_ENDPOINT).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = 60_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Accept", "audio/mpeg")
                setRequestProperty("User-Agent", "KeuMusic-Android/1.0")
            }
            try {
                val payload = JSONObject().put("text", spokenText).toString().toByteArray(Charsets.UTF_8)
                connection.outputStream.use { it.write(payload) }
                val status = connection.responseCode
                if (status !in 200..299) {
                    val detail = runCatching {
                        connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                    }.getOrDefault("")
                    error("Voz oficial indisponível (HTTP $status). ${detail.take(180)}")
                }
                val file = File.createTempFile("keumusic-voice-", ".mp3", context.cacheDir)
                try {
                    connection.inputStream.use { input ->
                        FileOutputStream(file).use { output -> input.copyTo(output) }
                    }
                    if (file.length() < 256L) error("O serviço de voz retornou um áudio vazio.")
                    file
                } catch (error: Throwable) {
                    file.delete()
                    throw error
                }
            } finally {
                connection.disconnect()
            }
        }

        try {
            withContext(Dispatchers.Main.immediate) {
                suspendCancellableCoroutine<Unit> { continuation ->
                    val player = MediaPlayer()
                    activePlayer = player
                    player.setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    player.setDataSource(audioFile.absolutePath)
                    player.setOnPreparedListener { prepared ->
                        if (!continuation.isActive) {
                            runCatching { prepared.release() }
                        } else {
                            onStart()
                            prepared.start()
                        }
                    }
                    player.setOnCompletionListener { completed ->
                        if (activePlayer === completed) activePlayer = null
                        runCatching { completed.release() }
                        if (continuation.isActive) {
                            onDone()
                            continuation.resume(Unit)
                        }
                    }
                    player.setOnErrorListener { failed, what, extra ->
                        if (activePlayer === failed) activePlayer = null
                        runCatching { failed.release() }
                        if (continuation.isActive) {
                            continuation.resumeWithException(
                                IllegalStateException("Falha ao reproduzir a voz oficial ($what/$extra).")
                            )
                        }
                        true
                    }
                    continuation.invokeOnCancellation {
                        if (activePlayer === player) activePlayer = null
                        runCatching { player.stop() }
                        runCatching { player.release() }
                    }
                    try {
                        player.prepareAsync()
                    } catch (error: Throwable) {
                        if (activePlayer === player) activePlayer = null
                        runCatching { player.release() }
                        if (continuation.isActive) continuation.resumeWithException(error)
                    }
                }
            }
        } finally {
            audioFile.delete()
        }
    }

    fun stop() {
        val player = activePlayer
        activePlayer = null
        runCatching { player?.stop() }
        runCatching { player?.release() }
    }
}
