/*
 * KeuMusic (2026) | Official ElevenLabs speech output
 * The Cloudflare Worker keeps the ElevenLabs API credential server-side.
 */
package moe.rukamori.archivetune.ui.ai.engine

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

class KeuElevenLabsTtsEngine(private val context: Context) {
    companion object {
        private const val SPEECH_ENDPOINT =
            "https://keumusic-ia-voice-v2.cybertech-triunfo.workers.dev/v1/speech"
        private const val MAX_TEXT_LENGTH = 4_000
    }

    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile private var currentPlayer: MediaPlayer? = null
    @Volatile private var currentContinuation: CancellableContinuation<Unit>? = null
    @Volatile private var currentAudioFile: File? = null

    suspend fun speak(
        text: String,
        onStart: () -> Unit = {},
        onDone: () -> Unit = {},
    ) {
        val spokenText = text.trim().take(MAX_TEXT_LENGTH)
        require(spokenText.isNotBlank()) { "Não há texto para transformar em voz." }

        stop()
        val audioFile = withContext(Dispatchers.IO) { requestSpeech(spokenText) }
        try {
            withContext(Dispatchers.Main.immediate) {
                suspendCancellableCoroutine { continuation ->
                    val player = MediaPlayer()
                    val finished = AtomicBoolean(false)
                    currentPlayer = player
                    currentContinuation = continuation
                    currentAudioFile = audioFile

                    fun releasePlayer() {
                        if (currentPlayer === player) currentPlayer = null
                        if (currentContinuation === continuation) currentContinuation = null
                        runCatching { player.setOnPreparedListener(null) }
                        runCatching { player.setOnCompletionListener(null) }
                        runCatching { player.setOnErrorListener(null) }
                        runCatching { player.reset() }
                        runCatching { player.release() }
                        if (currentAudioFile === audioFile) currentAudioFile = null
                        audioFile.delete()
                    }

                    continuation.invokeOnCancellation {
                        mainHandler.post { releasePlayer() }
                    }

                    try {
                        player.setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                .build(),
                        )
                        player.setOnPreparedListener {
                            if (!continuation.isActive || finished.get()) {
                                releasePlayer()
                                return@setOnPreparedListener
                            }
                            try {
                                onStart()
                                it.start()
                            } catch (error: Exception) {
                                if (finished.compareAndSet(false, true) && continuation.isActive) {
                                    releasePlayer()
                                    continuation.resumeWithException(
                                        IllegalStateException("Não consegui iniciar a voz oficial: ${error.message.orEmpty()}", error),
                                    )
                                }
                            }
                        }
                        player.setOnCompletionListener {
                            if (finished.compareAndSet(false, true)) {
                                releasePlayer()
                                if (continuation.isActive) {
                                    try {
                                        onDone()
                                        continuation.resume(Unit)
                                    } catch (error: Exception) {
                                        continuation.resumeWithException(error)
                                    }
                                }
                            }
                        }
                        player.setOnErrorListener { _, what, extra ->
                            if (finished.compareAndSet(false, true)) {
                                releasePlayer()
                                if (continuation.isActive) {
                                    continuation.resumeWithException(
                                        IllegalStateException("Falha ao reproduzir a voz oficial (MediaPlayer $what/$extra)."),
                                    )
                                }
                            }
                            true
                        }
                        // setDataSource can throw before prepareAsync is reached.
                        player.setDataSource(audioFile.absolutePath)
                        player.prepareAsync()
                    } catch (error: Exception) {
                        if (finished.compareAndSet(false, true)) {
                            releasePlayer()
                            if (continuation.isActive) {
                                continuation.resumeWithException(
                                    IllegalStateException("Não consegui preparar o áudio oficial: ${error.message.orEmpty()}", error),
                                )
                            }
                        }
                    }
                }
            }
        } finally {
            audioFile.delete()
        }
    }

    fun stop() {
        val player = currentPlayer
        val continuation = currentContinuation
        currentPlayer = null
        currentContinuation = null
        currentAudioFile?.delete()
        currentAudioFile = null

        val cleanup = {
            runCatching { player?.stop() }
            runCatching { player?.reset() }
            runCatching { player?.release() }
            if (continuation?.isActive == true) continuation.cancel()
        }
        if (Looper.myLooper() == Looper.getMainLooper()) cleanup()
        else mainHandler.post(cleanup)
    }

    private fun requestSpeech(text: String): File {
        val connection = (URL(SPEECH_ENDPOINT).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 60_000
            doOutput = true
            setRequestProperty("Accept", "audio/mpeg")
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }

        try {
            val payload = JSONObject().put("text", text).toString().toByteArray(Charsets.UTF_8)
            connection.outputStream.use { output ->
                output.write(payload)
                output.flush()
            }

            val status = connection.responseCode
            if (status !in 200..299) {
                val detail = runCatching {
                    (connection.errorStream ?: connection.inputStream).bufferedReader().use { it.readText() }
                }.getOrDefault("resposta vazia").take(240)
                throw IllegalStateException("Voz oficial indisponível (HTTP $status): $detail")
            }

            val contentType = connection.contentType.orEmpty().substringBefore(';').trim().lowercase()
            if (contentType.isNotBlank() &&
                contentType !in setOf("audio/mpeg", "audio/mp3", "application/octet-stream")
            ) {
                val detail = runCatching {
                    connection.inputStream.bufferedReader().use { it.readText() }
                }.getOrDefault("").take(180)
                throw IllegalStateException(
                    "O serviço de voz retornou $contentType em vez de áudio: $detail",
                )
            }

            val file = File.createTempFile("keumusic-elevenlabs-", ".mp3", context.cacheDir)
            try {
                connection.inputStream.use { input ->
                    file.outputStream().use { output -> input.copyTo(output) }
                }
                if (file.length() <= 256L) {
                    throw IllegalStateException("O serviço de voz retornou um áudio vazio ou incompleto.")
                }
                val header = file.inputStream().use { input -> ByteArray(3).also { input.read(it) } }
                val hasId3 = header[0] == 'I'.code.toByte() &&
                    header[1] == 'D'.code.toByte() && header[2] == '3'.code.toByte()
                val hasMpegFrame = header[0] == 0xFF.toByte() &&
                    (header[1].toInt() and 0xE0) == 0xE0
                if (!hasId3 && !hasMpegFrame) {
                    throw IllegalStateException("A resposta do serviço não contém um MP3 válido.")
                }
                return file
            } catch (error: Exception) {
                file.delete()
                throw error
            }
        } finally {
            connection.disconnect()
        }
    }
}
