/*
 * KeuMusic (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import androidx.datastore.preferences.core.edit
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import dagger.hilt.android.HiltAndroidApp
import moe.rukamori.archivetune.app.init.createAppImageLoader
import moe.rukamori.archivetune.app.init.initializeDeferredAsync
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.canvas.ArchiveTuneCanvas
import moe.rukamori.archivetune.cipher.CipherBootstrap
import moe.rukamori.archivetune.cipher.CipherEngineType
import moe.rukamori.archivetune.constants.*
import moe.rukamori.archivetune.innertube.YouTube
import moe.rukamori.archivetune.innertube.models.YouTubeLocale
import moe.rukamori.archivetune.kugou.KuGou
import moe.rukamori.archivetune.lastfm.LastFM
import moe.rukamori.archivetune.lyrics.SharedLyricsEngine
import moe.rukamori.archivetune.spotify.Spotify
import moe.rukamori.archivetune.spotify.SpotifyGraphqlClient
import moe.rukamori.archivetune.spotify.SpotifyHashDiscovery
import moe.rukamori.archivetune.spotify.SpotifyHashRefresher
import moe.rukamori.archivetune.ui.ai.engine.KeuOfflineSpeechEngine
import moe.rukamori.archivetune.ui.ai.engine.KeuOfflineTtsEngine
import moe.rukamori.archivetune.ui.player.CanvasArtworkPlaybackCache
import moe.rukamori.archivetune.ui.screens.settings.graphics.DeviceGraphicsClassifier
import moe.rukamori.archivetune.utils.PreferenceStore
import moe.rukamori.archivetune.utils.ProxyAuth
import moe.rukamori.archivetune.utils.SyncUtils
import moe.rukamori.archivetune.utils.clearPlaybackAuthSession
import moe.rukamori.archivetune.utils.clearPlaybackWebAuthSession
import moe.rukamori.archivetune.utils.dataStore
import moe.rukamori.archivetune.utils.potoken.BotGuardTokenGenerator
import timber.log.Timber
import java.io.File
import java.util.*
import java.util.concurrent.atomic.AtomicBoolean

@HiltAndroidApp
class App :
    Application(),
    SingletonImageLoader.Factory {
    @Inject internal lateinit var syncUtils: SyncUtils
    @Inject lateinit var deviceGraphicsClassifier: DeviceGraphicsClassifier

    internal val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    @Volatile internal var isInitialized = false
    internal val didRunImageCacheTrim = AtomicBoolean(false)
    private val voicePreloadInProgress = AtomicBoolean(false)

    private fun currentProcessName(): String? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            getProcessName()
        } else {
            val pid = android.os.Process.myPid()
            val activityManager = getSystemService(ACTIVITY_SERVICE) as? ActivityManager
            activityManager?.runningAppProcesses?.firstOrNull { it.pid == pid }?.processName
        }

    @OptIn(DelicateCoroutinesApi::class)
    override fun onCreate() {
        super.onCreate()
        val t0 = if (BuildConfig.DEBUG) moe.rukamori.archivetune.playback.PlaybackTiming.markProcessStart() else 0L
        if (BuildConfig.DEBUG) {
            moe.rukamori.archivetune.innertube.InnerTube.TimingHook.onRetry = { attempt, delayMs ->
                Timber.tag(moe.rukamori.archivetune.playback.PlaybackTiming.TAG).d(
                    "HTTP_RETRY attempt=$attempt delayMs=$delayMs tNs=${moe.rukamori.archivetune.playback.PlaybackTiming.nowNanos()}"
                )
            }
        }
        instance = this
        if (currentProcessName()?.endsWith(":crash") == true) {
            Timber.plant(Timber.DebugTree())
            return
        }
        BotGuardTokenGenerator.initialize(this)
        PreferenceStore.start(this)
        Timber.plant(Timber.DebugTree())
        if (BuildConfig.DEBUG) {
            Timber.tag(moe.rukamori.archivetune.playback.PlaybackTiming.TAG).d("PROCESS_START tNs=$t0")
        }
        try {
            Timber.plant(moe.rukamori.archivetune.utils.GlobalLogTree())
        } catch (_: Exception) {
        }

        initializeCriticalSync()
        initializeDeferredAsync()
        registerKeuMusicVoicePreloader()
    }

    /**
     * Keep the offline voice assets prepared before the user enables KeuMusic IA.
     * If the app starts offline, retry automatically as soon as Wi-Fi returns.
     */
    private fun registerKeuMusicVoicePreloader() {
        val connectivity = getSystemService(ConnectivityManager::class.java) ?: return
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .build()
        runCatching {
            connectivity.registerNetworkCallback(request, object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: android.net.Network) {
                    prepareKeuMusicVoiceOnWifi()
                }
            })
        }.onFailure { error ->
            Timber.tag("KeuMusicAI").w(error, "Could not monitor Wi-Fi for voice preparation.")
        }
        // Also start immediately when Wi-Fi was already connected at app startup.
        prepareKeuMusicVoiceOnWifi()
    }

    private fun prepareKeuMusicVoiceOnWifi() {
        val connectivity = getSystemService(ConnectivityManager::class.java) ?: return
        val network = connectivity.activeNetwork ?: return
        val capabilities = connectivity.getNetworkCapabilities(network) ?: return
        if (!capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return
        if (filesDir.usableSpace < 350L * 1024L * 1024L) {
            Timber.tag("KeuMusicAI").i("Voice preload postponed: insufficient free storage.")
            return
        }
        if (!voicePreloadInProgress.compareAndSet(false, true)) return

        applicationScope.launch(Dispatchers.IO) {
            try {
                // Prepare Whisper before AI activation; no microphone permission/capture.
                val speechEngine = KeuOfflineSpeechEngine(applicationContext)
                try {
                    speechEngine.prepareModel()
                    Timber.tag("KeuMusicAI").i("Offline Portuguese speech-recognition model is ready.")
                } catch (error: Exception) {
                    Timber.tag("KeuMusicAI").w(error, "Could not preload speech recognition; it will retry on a later Wi-Fi connection.")
                } finally {
                    speechEngine.release()
                }

                // Prepare the offline fallback voice independently.
                val voiceEngine = KeuOfflineTtsEngine(applicationContext)
                try {
                    voiceEngine.prepareAssets { message ->
                        Timber.tag("KeuMusicAI").d("Voice preload: $message")
                    }
                    Timber.tag("KeuMusicAI").i("Brazilian Portuguese male voice assets are ready.")
                } catch (error: Exception) {
                    Timber.tag("KeuMusicAI").w(error, "Could not preload the male voice; it will retry on a later Wi-Fi connection.")
                } finally {
                    voiceEngine.release()
                }
            } finally {
                voicePreloadInProgress.set(false)
            }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
    }

    private fun initializeCriticalSync() {
        ProxyAuth.init()
        CanvasArtworkPlaybackCache.init(this)
        CipherBootstrap.init(this, CipherEngineType.QUICKJS)
        ArchiveTuneCanvas.initialize(
            bearerToken = BuildConfig.CANVAS_BEARER_TOKEN,
            tidalToken = BuildConfig.CANVAS_TIDAL_TOKEN,
        )
        SharedLyricsEngine.update()

        val locale = Locale.getDefault()
        val languageTag = locale.toLanguageTag().replace("-Hant", "")
        YouTube.locale = YouTubeLocale(
            gl = locale.country.takeIf { it in CountryCodeToName } ?: "US",
            hl = locale.language.takeIf { it in LanguageCodeToName }
                ?: languageTag.takeIf { it in LanguageCodeToName }
                ?: "en",
        )
        if (languageTag == "zh-TW") KuGou.useTraditionalChinese = true
        LastFM.initialize(apiKey = BuildConfig.LASTFM_API_KEY, secret = BuildConfig.LASTFM_SECRET)
        Spotify.logger = { level, message ->
            when (level) {
                "D" -> Timber.tag("SpotifyPipeline").d(message)
                "W" -> Timber.tag("SpotifyPipeline").w(message)
                "E" -> Timber.tag("SpotifyPipeline").e(message)
                else -> Timber.tag("SpotifyPipeline").i(message)
            }
        }
        installSpotifyHashRefresher()
        YouTube.traceLogger = { message ->
            Timber.tag("ArtistItemsTrace").d(message)
        }
    }

    private fun installSpotifyHashRefresher() {
        val refresher =
            SpotifyHashRefresher(
                discovery =
                    SpotifyHashDiscovery(
                        fetch = { url -> SpotifyGraphqlClient.gqlClient.get(url) { header(HttpHeaders.Accept, "*/*") }.bodyAsText() },
                    ),
                store = File(filesDir, "spotify_gql_hashes.json"),
            )
        Spotify.hashRefresher = refresher
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader = createAppImageLoader(context)

    companion object {
        lateinit var instance: App
            private set

        fun forgetAccount(
            context: Context,
            clearWebAuthSession: Boolean = true,
        ) {
            if (clearWebAuthSession) clearPlaybackWebAuthSession(context)
            CoroutineScope(Dispatchers.IO).launch {
                context.dataStore.edit { settings -> settings.clearPlaybackAuthSession() }
            }
        }
    }
}
