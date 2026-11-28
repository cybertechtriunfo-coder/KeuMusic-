/*
 * KeuMusic (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

@file:Suppress("DEPRECATION")

package moe.rukamori.archivetune.playback

import moe.rukamori.archivetune.playback.engine.ExoDeck
import moe.rukamori.archivetune.playback.engine.ExoDeckController
import moe.rukamori.archivetune.playback.engine.SafeTrackSelectionFactory
import moe.rukamori.archivetune.playback.recovery.PlaybackRecoveryEngine
import moe.rukamori.archivetune.playback.recovery.RecoveryDecision
import moe.rukamori.archivetune.playback.recovery.PlaybackStreamRecoveryTracker
import moe.rukamori.archivetune.playback.resolvers.updateActualPlaybackSources
import moe.rukamori.archivetune.playback.together.ServiceTogetherCoordinator
import moe.rukamori.archivetune.playback.audio.*
import moe.rukamori.archivetune.playback.discord.*
import moe.rukamori.archivetune.playback.engine.*
import moe.rukamori.archivetune.playback.host.*
import moe.rukamori.archivetune.playback.listeners.*
import moe.rukamori.archivetune.playback.queue.*
import moe.rukamori.archivetune.playback.service.*
import moe.rukamori.archivetune.playback.session.*
import moe.rukamori.archivetune.playback.together.*

import android.app.ActivityManager
import android.app.NotificationManager
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import android.net.ConnectivityManager
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.content.getSystemService
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Player.REPEAT_MODE_OFF
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.analytics.PlaybackStats
import androidx.media3.exoplayer.analytics.PlaybackStatsListener
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import dagger.hilt.android.AndroidEntryPoint
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.audiodsp.AudioDeck
import moe.rukamori.archivetune.audiodsp.AutomixPlan
import moe.rukamori.archivetune.audiodsp.CrossfadeConfig
import moe.rukamori.archivetune.audiodsp.CrossfadeTarget
import moe.rukamori.archivetune.audiodsp.DeckController
import moe.rukamori.archivetune.audiodsp.DjFilterAudioProcessor
import moe.rukamori.archivetune.audiodsp.DualForwardingPlayer
import moe.rukamori.archivetune.cast.CastMediaItemResolver
import moe.rukamori.archivetune.cast.CastPlaybackRepository
import moe.rukamori.archivetune.cast.CastPlaybackRepositoryLocator
import moe.rukamori.archivetune.constants.AudioQuality
import moe.rukamori.archivetune.constants.PlaybackSource
import moe.rukamori.archivetune.constants.PlayerStreamClient
import moe.rukamori.archivetune.db.MusicDatabase
import moe.rukamori.archivetune.db.entities.FormatEntity
import moe.rukamori.archivetune.db.entities.Song
import moe.rukamori.archivetune.di.DownloadCache
import moe.rukamori.archivetune.di.PlayerCache
import moe.rukamori.archivetune.extensions.currentMetadata
import moe.rukamori.archivetune.extensions.metadata
import moe.rukamori.archivetune.extensions.setOffloadEnabled
import moe.rukamori.archivetune.lyrics.LyricsHelper
import moe.rukamori.archivetune.lyrics.LyricsPreloadManager
import moe.rukamori.archivetune.innertube.YouTube
import moe.rukamori.archivetune.innertube.models.WatchEndpoint
import moe.rukamori.archivetune.models.MediaMetadata
import moe.rukamori.archivetune.models.PersistPlayerState
import moe.rukamori.archivetune.models.PersistQueue
import moe.rukamori.archivetune.playback.audio.ServiceAudioPolicyHolder
import moe.rukamori.archivetune.playback.crossfade.isFullyCached
import moe.rukamori.archivetune.playback.crossfade.kickOffTrackAnalysis
import moe.rukamori.archivetune.playback.crossfade.registerCacheListenerForKey
import moe.rukamori.archivetune.playback.crossfade.unregisterAllCacheListeners
import moe.rukamori.archivetune.playback.discord.DiscordHoldController
import moe.rukamori.archivetune.playback.discord.DiscordSyncOrchestrator
import moe.rukamori.archivetune.playback.engine.PlayerEngineHolder
import moe.rukamori.archivetune.playback.history.PlaybackHistoryStore
import moe.rukamori.archivetune.playback.host.ServiceConfigCollector
import moe.rukamori.archivetune.playback.queues.EmptyQueue
import moe.rukamori.archivetune.playback.queues.Queue
import moe.rukamori.archivetune.playback.queues.SpotifyQueue
import moe.rukamori.archivetune.playback.session.ServiceSessionHolder
import moe.rukamori.archivetune.playback.smart.TrackAnalyzer
import moe.rukamori.archivetune.spotify.SpotifyPlaceholders
import moe.rukamori.archivetune.spotify.SpotifyPlaybackResolver
import moe.rukamori.archivetune.utils.NetworkConnectivityObserver
import moe.rukamori.archivetune.utils.ProxyAuth
import moe.rukamori.archivetune.utils.SyncUtils
import moe.rukamori.archivetune.utils.YTPlayerUtils
import moe.rukamori.archivetune.utils.video.InnerTubeVideoResolver
import moe.rukamori.archivetune.utils.dataStore
import moe.rukamori.archivetune.utils.isLocalMediaId
import moe.rukamori.archivetune.utils.reportException
import moe.rukamori.archivetune.widget.LoadWidgetInsightsUseCase
import okhttp3.OkHttpClient

internal typealias PendingHistoryFinalization = moe.rukamori.archivetune.playback.history.PendingHistoryFinalization
internal typealias ImmediateHistoryResult = moe.rukamori.archivetune.playback.history.ImmediateHistoryResult

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class, UnstableApi::class)
@AndroidEntryPoint
class MusicService :
    MediaLibraryService(),
    MusicServiceLifecycle.Delegate {
    @Inject
    override lateinit var database: MusicDatabase

    @Inject
    override lateinit var lyricsHelper: LyricsHelper

    @Inject
    lateinit var syncUtils: SyncUtils

    @Inject
    lateinit var mediaLibrarySessionCallback: MediaLibrarySessionCallback

    @Inject
    internal lateinit var losslessStreamResolver: moe.rukamori.archivetune.playback.resolvers.LosslessStreamResolver

    @Inject
    internal lateinit var loadWidgetInsightsUseCase: LoadWidgetInsightsUseCase

    @Inject
    lateinit var sponsorBlockPlaybackController: moe.rukamori.archivetune.sponsorblock.SponsorBlockPlaybackController

    internal var scopeJob = Job()
    internal var scope = CoroutineScope(Dispatchers.Main + scopeJob)
    internal var ioScope = CoroutineScope(Dispatchers.IO + scopeJob)

    internal val currentPlaybackSourceFlow = MutableStateFlow(PlaybackSource.YT_MUSIC)
    override var currentPlaybackSource: PlaybackSource
        get() = currentPlaybackSourceFlow.value
        set(value) { currentPlaybackSourceFlow.value = value }

    internal val actualPlaybackSources = MutableStateFlow<Map<String, PlaybackSource>>(emptyMap())

    internal fun setActualPlaybackSource(mediaId: String, source: PlaybackSource) {
        if (mediaId.isBlank()) return
        val currentPlayingId = runCatching { player.currentMediaItem?.mediaId }.getOrNull()
        actualPlaybackSources.update { current ->
            updateActualPlaybackSources(current, mediaId, source, currentPlayingId)
        }
    }

    private var isBecomingNoisyRegistered = false
    private val becomingNoisyReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context, intent: android.content.Intent) {
            if (intent.action == android.media.AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                player.pause()
            }
        }
    }

    internal val configCollector by lazy {
        ServiceConfigCollector(
            context = this,
            scope = scope,
            database = database,
            dataStore = dataStore,
            actualPlaybackSources = actualPlaybackSources,
        )
    }

    internal val audioPolicyHolder by lazy {
        ServiceAudioPolicyHolder(
            context = this,
            scope = scope,
            ioScope = ioScope,
            dataStore = dataStore,
            onAudioOutputDeviceChanged = { onAudioOutputDeviceChanged() },
            ensureAudioEffects = { ensureAudioEffects(it) },
            desiredEqSettings = configCollector.desiredEqSettings,
        )
    }

    internal val playerEngineHolder = PlayerEngineHolder()
    internal val serviceSessionHolder = ServiceSessionHolder()

    internal var audioManager: AudioManager get() = audioPolicyHolder.audioManager; set(v) { audioPolicyHolder.audioManager = v }
    internal var audioFocusRequest: AudioFocusRequest? get() = audioPolicyHolder.audioFocusRequest; set(v) { audioPolicyHolder.audioFocusRequest = v }
    internal var lastAudioFocusState: Int get() = audioPolicyHolder.lastAudioFocusState; set(v) { audioPolicyHolder.lastAudioFocusState = v }
    internal var wasPlayingBeforeAudioFocusLoss: Boolean get() = audioPolicyHolder.wasPlayingBeforeAudioFocusLoss; set(v) { audioPolicyHolder.wasPlayingBeforeAudioFocusLoss = v }
    override var pauseOnDeviceMuteEnabled: Boolean get() = audioPolicyHolder.pauseOnDeviceMuteEnabled; set(v) { audioPolicyHolder.pauseOnDeviceMuteEnabled = v }
    override var deviceMutePlaybackRecoveryVolumePercent: Int get() = audioPolicyHolder.deviceMutePlaybackRecoveryVolumePercent; set(v) { audioPolicyHolder.deviceMutePlaybackRecoveryVolumePercent = v }
    override var wasAutoPausedByDeviceMute: Boolean get() = audioPolicyHolder.wasAutoPausedByDeviceMute; set(v) { audioPolicyHolder.wasAutoPausedByDeviceMute = v }
    internal var muteRecoveryObserver: ContentObserver? get() = audioPolicyHolder.muteRecoveryObserver; set(v) { audioPolicyHolder.muteRecoveryObserver = v }
    internal var lastDeviceMutePlaybackNoticeAtElapsedMs: Long get() = audioPolicyHolder.lastDeviceMutePlaybackNoticeAtElapsedMs; set(v) { audioPolicyHolder.lastDeviceMutePlaybackNoticeAtElapsedMs = v }
    internal var hasAudioFocus: Boolean get() = audioPolicyHolder.hasAudioFocus; set(v) { audioPolicyHolder.hasAudioFocus = v }
    internal val autoStartOnBluetoothEnabled: Boolean get() = serviceLifecycle.autoStartOnBluetoothEnabled
    private var wakeLock: PowerManager.WakeLock? = null
    internal var audioRouteRecoveryJob: Job? get() = audioPolicyHolder.audioRouteRecoveryJob; set(v) { audioPolicyHolder.audioRouteRecoveryJob = v }
    internal var audiblePlaybackRecoveryJob: Job? get() = audioPolicyHolder.audiblePlaybackRecoveryJob; set(v) { audioPolicyHolder.audiblePlaybackRecoveryJob = v }
    internal var lastAudioOutputDeviceSignature: String? get() = audioPolicyHolder.lastAudioOutputDeviceSignature; set(v) { audioPolicyHolder.lastAudioOutputDeviceSignature = v }
    internal var lastAudioRouteRecoveryRealtimeMs: Long get() = audioPolicyHolder.lastAudioRouteRecoveryRealtimeMs; set(v) { audioPolicyHolder.lastAudioRouteRecoveryRealtimeMs = v }

    internal val serviceLifecycle: MusicServiceLifecycle by lazy {
        MusicServiceLifecycle(
            scope = scope,
            ioScope = ioScope,
            delegate = this,
        )
    }
    private val binder = MusicBinder()

    // Video playback is owned by MusicService, not by the Compose screen.
    private var activeVideoPlayerInternal: ExoPlayer? = null
    private var videoAutoAdvanceEnabled = false
    private var videoAutoAdvanceJob: Job? = null
    private val videoQueue = mutableListOf<String>()
    private var videoQueueIndex = -1
    private val videoRecommendedQueue = ArrayDeque<String>()
    private val videoPlayedIds = mutableSetOf<String>()
    private var videoNextEndpoint: WatchEndpoint? = null
    private var videoNextContinuation: String? = null
    private val videoAutoAdvanceListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState != Player.STATE_ENDED || !videoAutoAdvanceEnabled) return
            val endedPlayer = activeVideoPlayerInternal ?: return
            val endedVideoId = endedPlayer.currentMediaItem?.mediaId ?: return
            if (videoAutoAdvanceJob?.isActive == true) return
            videoAutoAdvanceJob = scope.launch {
                try {
                    advanceVideoPlayback(endedPlayer, endedVideoId)
                } finally {
                    if (videoAutoAdvanceJob === currentCoroutineContext()[Job]) {
                        videoAutoAdvanceJob = null
                    }
                }
            }
        }
    }
    private var playerBeforeVideo: Player? = null
    private var metadataBeforeVideo: MediaMetadata? = null
    private var wasPlayingBeforeVideo = false
    private var crossfadeEnabledBeforeVideo = false
    private var automixEnabledBeforeVideo = false
    private var suppressAutoPlaybackBeforeVideo = false

    override val activeVideoPlayer: ExoPlayer? get() = activeVideoPlayerInternal

    override lateinit var connectivityManager: ConnectivityManager
    override lateinit var connectivityObserver: NetworkConnectivityObserver
    override val isNetworkConnected = MutableStateFlow(false)
    val waitingForNetworkConnection: MutableStateFlow<Boolean> get() = playbackRecoveryEngine.waitingForNetworkConnection
    internal var networkStallRecoveryJob: Job? get() = playbackRecoveryEngine.networkStallRecoveryJob; set(value) { playbackRecoveryEngine.networkStallRecoveryJob = value }

    override val playbackRecoveryEngine: PlaybackRecoveryEngine by lazy {
        createPlaybackRecoveryEngine()
    }

    internal val audioQuality: AudioQuality get() = configCollector.audioQuality
    internal val preferredStreamClient: PlayerStreamClient get() = configCollector.preferredStreamClient
    internal val enableMemoryCache: Boolean get() = configCollector.enableMemoryCache
    internal val losslessUrlCache get() = playerEngineHolder.losslessUrlCache
    @Volatile override var isLowDataEnabled: Boolean = true
    internal val extractorPlaybackUrlCache get() = playerEngineHolder.extractorPlaybackUrlCache
    internal val remotePlaybackTrackingUrlCache get() = playerEngineHolder.remotePlaybackTrackingUrlCache
    internal val contentLengthCache get() = playerEngineHolder.contentLengthCache
    internal fun invalidatePlaybackUrlCache(mediaId: String) = playerEngineHolder.invalidatePlaybackUrlCache(mediaId)
    internal fun invalidateLosslessUrlCache(mediaId: String) = playerEngineHolder.invalidateLosslessUrlCache(mediaId)
    internal val streamingExtractionManager get() = playerEngineHolder.streamingExtractionManager
    internal val mediaOkHttpClient: OkHttpClient get() = playerEngineHolder.mediaOkHttpClient
    internal val extractorMediaOkHttpClient: OkHttpClient get() = playerEngineHolder.extractorMediaOkHttpClient

    internal var currentQueue: Queue = EmptyQueue
    var queueTitle: String? = null

    private data class RadioReturnSnapshot(
        val items: List<MediaItem>,
        val index: Int,
        val positionMs: Long,
        val playWhenReady: Boolean,
        val repeatMode: Int,
        val shuffleEnabled: Boolean,
        val queue: Queue,
        val queueTitle: String?,
        val metadata: MediaMetadata?,
        val crossfadeEnabled: Boolean,
        val automixEnabled: Boolean,
        val suppressAutoPlayback: Boolean,
        val playbackSource: PlaybackSource,
    )

    private var radioReturnSnapshot: RadioReturnSnapshot? = null
    @Volatile
    internal var isInitializingQueue = false

    @Volatile
    override var isRestoringPersistentState = false

    @Volatile
    internal var isHydratingRestoredQueue = false
    internal val restoredQueueHydrationGeneration = AtomicLong(0L)
    internal var restoredQueueBackfillJob: Job? = null

    @Volatile
    internal var suppressAutoPlayback = false

    internal val discordHoldController = DiscordHoldController(this)
    internal val discordSyncOrchestrator by lazy { DiscordSyncOrchestrator(this, discordHoldController) }

    internal var pausedPresenceGate: PausedPresenceGate get() = discordHoldController.pausedPresenceGate; set(v) { discordHoldController.pausedPresenceGate = v }
    internal var discordServiceStopping: Boolean get() = discordSyncOrchestrator.discordServiceStopping; set(v) { discordSyncOrchestrator.discordServiceStopping = v }
    internal var lastPresenceToken: String? get() = discordSyncOrchestrator.lastPresenceToken; set(v) { discordSyncOrchestrator.lastPresenceToken = v }

    internal val playbackStreamRecoveryTracker = PlaybackStreamRecoveryTracker()
    internal val queuePersistenceStore: QueuePersistenceStore by lazy {
        createQueuePersistenceStore()
    }
    internal val historyCoordinator = moe.rukamori.archivetune.playback.history.ServicePlaybackHistoryCoordinator()

    override val currentMediaMetadata: MutableStateFlow<moe.rukamori.archivetune.models.MediaMetadata?> get() = configCollector.currentMediaMetadata
    override val queueRestoreCompleted = MutableStateFlow(false)
    val infiniteQueueLoading = MutableStateFlow(false)
    val previousQueueLoading = MutableStateFlow(false)
    internal var infiniteQueueJob: Job? = null
    override val playerInitialized = MutableStateFlow(false)
    override val currentSong: StateFlow<Song?> get() = configCollector.currentSong
    override val currentFormat: kotlinx.coroutines.flow.Flow<FormatEntity?> get() = configCollector.currentFormat

    override val normalizeFactor: MutableStateFlow<Float> get() = audioPolicyHolder.normalizeFactor
    internal val audioNormalizationFactorCache: ConcurrentHashMap<String, Float> get() = audioPolicyHolder.audioNormalizationFactorCache
    override var audioNormalizationEnabled: Boolean get() = audioPolicyHolder.audioNormalizationEnabled; set(v) { audioPolicyHolder.audioNormalizationEnabled = v }
    override var playerVolume: MutableStateFlow<Float> get() = audioPolicyHolder.playerVolume; set(v) { audioPolicyHolder.playerVolume = v }
    override val audioFocusVolumeFactor: MutableStateFlow<Float> get() = audioPolicyHolder.audioFocusVolumeFactor
    internal var effectiveVolumeRampJob: Job? get() = audioPolicyHolder.effectiveVolumeRampJob; set(v) { audioPolicyHolder.effectiveVolumeRampJob = v }
    override var crossfadeEnabled = false
    override var automixEnabled = false
    override var automixTransitionPreset = "auto"
    internal var activeAutomixPlan: AutomixPlan? = null
    override var crossfadeDurationMs = 0L
    override var crossfadeGapless = false
    internal var crossfadeTriggerJob: Job? = null
    internal var activeCrossfadeScheduledKey: Pair<String, CrossfadeTarget>? = null
    internal var crossfadeJob: Job? = null
    internal var controller: DeckController get() = playerEngineHolder.controller; set(v) { playerEngineHolder.controller = v }
    val isControllerInitialized: Boolean get() = playerEngineHolder.isControllerInitialized
    val activeDeck: AudioDeck get() = playerEngineHolder.activeDeck
    val transitionDeck: AudioDeck? get() = playerEngineHolder.transitionDeck
    override var crossfadeConfig: CrossfadeConfig = CrossfadeConfig()

    override val secondaryCrossfadePlayer: ExoPlayer? get() = playerEngineHolder.secondaryCrossfadePlayer
    internal var secondaryCrossfadeTarget: CrossfadeTarget? get() = playerEngineHolder.secondaryCrossfadeTarget; set(v) { playerEngineHolder.secondaryCrossfadeTarget = v }

    internal var secondaryPreparationFailedMediaId: String? = null
    internal var hasPreparedSecondaryPlayer: Boolean = false
    internal var isCrossfading = false
    internal var crossfadeHandoffInProgress = false
    internal var crossfadeBaseVolume = 1f
    internal var crossfadeIncomingBaseVolume = 1f
    internal var crossfadeProgress = 0f
    internal var crossfadePlaybackRequested = false
    internal val djFilterByPlayer: ConcurrentHashMap<ExoPlayer, DjFilterAudioProcessor> get() = playerEngineHolder.djFilterByPlayer
    internal var lyricsPreloadManager: LyricsPreloadManager? = null
    internal var streamPrefetcher: StreamPrefetcher? = null
    internal val placeholderLookahead by lazy { SpotifyPlaceholderLookahead(this) }
    internal lateinit var playerListeners: MusicServicePlayerListeners

    internal val secondaryCrossfadeListener: Player.Listener get() = playerListeners.secondaryCrossfadeListener

    override fun isAppInForeground(): Boolean {
        val activityManager = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val appProcesses = activityManager.runningAppProcesses ?: return false
        return appProcesses.any { processInfo ->
            processInfo.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND &&
                processInfo.processName == packageName
        }
    }

    internal fun promptLoginRecovery(
        mediaId: String,
        targetUrl: String,
    ) {
        playbackRecoveryEngine.promptLoginRecovery(mediaId, targetUrl)
    }

    lateinit var sleepTimer: AdvancedSleepTimer

    @Inject
    @PlayerCache
    lateinit var playerCache: Cache

    @Inject
    @DownloadCache
    override lateinit var downloadCache: Cache

    internal val registeredCacheKeys: MutableSet<String> get() = playbackRecoveryEngine.registeredCacheKeys

    internal val automixCacheListener: Cache.Listener by lazy {
        playbackRecoveryEngine.createAutomixCacheListener(
            tag = PlaybackConstants.TAG,
            flacCacheKeyPrefix = FLAC_CACHE_KEY_PREFIX,
        ) { cache, key, mediaId ->
            if (secondaryPreparationFailedMediaId == mediaId) {
                secondaryPreparationFailedMediaId = null
                scope.launch { scheduleCrossfade() }
            }
            if (cache !== playerCache && isFullyCached(cache, key)) {
                if (!TrackAnalyzer.hasCached(mediaId)) {
                    kickOffTrackAnalysis(mediaId)
                }
            }
        }
    }

    override var localPlayer: ExoPlayer get() = playerEngineHolder.localPlayer; internal set(value) { playerEngineHolder.localPlayer = value }
    override var player: Player get() = playerEngineHolder.player; internal set(value) { playerEngineHolder.player = value }

    internal fun transferAudioEffects(to: ExoPlayer) {
        playerEngineHolder.transferAudioEffects(to, audioEffectPlayerListener)
    }
    private lateinit var castPlaybackRepository: CastPlaybackRepository
    internal val mediaSession: MediaLibrarySession get() = serviceSessionHolder.mediaSession

    internal var isAudioEffectSessionOpened: Boolean get() = audioPolicyHolder.isAudioEffectSessionOpened; set(v) { audioPolicyHolder.isAudioEffectSessionOpened = v }
    internal var openedAudioSessionId: Int? get() = audioPolicyHolder.openedAudioSessionId; set(v) { audioPolicyHolder.openedAudioSessionId = v }
    val eqCapabilities: MutableStateFlow<EqCapabilities?> get() = audioPolicyHolder.eqCapabilities
    override val desiredEqSettings: MutableStateFlow<EqSettings> get() = audioPolicyHolder.desiredEqSettings
    internal var audioEffectsSessionId: Int? get() = audioPolicyHolder.audioEffectsSessionId; set(v) { audioPolicyHolder.audioEffectsSessionId = v }
    internal var audioEffectsInitializationJob: Job? get() = audioPolicyHolder.audioEffectsInitializationJob; set(v) { audioPolicyHolder.audioEffectsInitializationJob = v }
    internal var equalizer: Equalizer? get() = audioPolicyHolder.equalizer; set(v) { audioPolicyHolder.equalizer = v }
    internal var bassBoost: BassBoost? get() = audioPolicyHolder.bassBoost; set(v) { audioPolicyHolder.bassBoost = v }
    internal var virtualizer: Virtualizer? get() = audioPolicyHolder.virtualizer; set(v) { audioPolicyHolder.virtualizer = v }
    internal var loudnessEnhancer: LoudnessEnhancer? get() = audioPolicyHolder.loudnessEnhancer; set(v) { audioPolicyHolder.loudnessEnhancer = v }
    internal val audioEffectPlayerListener: Player.Listener get() = playerListeners.audioEffectPlayerListener

    override var scrobbleManager: moe.rukamori.archivetune.utils.ScrobbleManager? = null

    internal lateinit var widgetUpdater: MusicServiceWidgetUpdater

    val autoAddedMediaIds: MutableSet<String> = java.util.Collections.synchronizedSet(mutableSetOf())

    internal var consecutivePlaybackErr: Int get() = playbackRecoveryEngine.consecutivePlaybackErrorCount; set(value) { playbackRecoveryEngine.consecutivePlaybackErr = value }

    val maxSafeGainFactor: Float get() = audioPolicyHolder.maxSafeGainFactor

    override val togetherSessionState: MutableStateFlow<moe.rukamori.archivetune.together.TogetherSessionState> get() = configCollector.togetherSessionState
    internal var togetherServer: moe.rukamori.archivetune.together.TogetherServer? get() = configCollector.togetherServer; set(v) { configCollector.togetherServer = v }
    internal var togetherOnlineHost: moe.rukamori.archivetune.together.TogetherOnlineHost? get() = configCollector.togetherOnlineHost; set(v) { configCollector.togetherOnlineHost = v }
    internal var togetherClient: moe.rukamori.archivetune.together.TogetherClient? get() = configCollector.togetherClient; set(v) { configCollector.togetherClient = v }
    internal var togetherBroadcastJob: Job? get() = configCollector.togetherBroadcastJob; set(v) { configCollector.togetherBroadcastJob = v }
    internal var togetherOnlineConnectJob: Job? get() = configCollector.togetherOnlineConnectJob; set(v) { configCollector.togetherOnlineConnectJob = v }
    internal var togetherClientEventsJob: Job? get() = configCollector.togetherClientEventsJob; set(v) { configCollector.togetherClientEventsJob = v }
    internal var togetherHeartbeatJob: Job? get() = configCollector.togetherHeartbeatJob; set(v) { configCollector.togetherHeartbeatJob = v }
    internal var togetherClock: moe.rukamori.archivetune.together.TogetherClock? get() = configCollector.togetherClock; set(v) { configCollector.togetherClock = v }
    internal var togetherSelfParticipantId: String? get() = configCollector.togetherSelfParticipantId; set(v) { configCollector.togetherSelfParticipantId = v }
    internal var togetherAuthorityParticipantId: String? get() = configCollector.togetherAuthorityParticipantId; set(v) { configCollector.togetherAuthorityParticipantId = v }
    internal var togetherLastAppliedQueueHash: String? get() = configCollector.togetherLastAppliedQueueHash; set(v) { configCollector.togetherLastAppliedQueueHash = v }
    internal var togetherIsOnlineSession: Boolean get() = configCollector.togetherIsOnlineSession; set(v) { configCollector.togetherIsOnlineSession = v }
    internal var togetherApplyingRemote: Boolean get() = configCollector.togetherApplyingRemote; set(v) { configCollector.togetherApplyingRemote = v }
    internal var togetherSuppressEchoUntilElapsedMs: Long get() = configCollector.togetherSuppressEchoUntilElapsedMs; set(v) { configCollector.togetherSuppressEchoUntilElapsedMs = v }
    internal var togetherLastAppliedRoomStateSentAtElapsedMs: Long get() = configCollector.togetherLastAppliedRoomStateSentAtElapsedMs; set(v) { configCollector.togetherLastAppliedRoomStateSentAtElapsedMs = v }
    internal var togetherLastRemoteAppliedPlayWhenReady: Boolean? get() = configCollector.togetherLastRemoteAppliedPlayWhenReady; set(v) { configCollector.togetherLastRemoteAppliedPlayWhenReady = v }
    internal var togetherLastRemoteAppliedIndex: Int get() = configCollector.togetherLastRemoteAppliedIndex; set(v) { configCollector.togetherLastRemoteAppliedIndex = v }
    internal var togetherLastSentControlAtElapsedMs: Long get() = configCollector.togetherLastSentControlAtElapsedMs; set(v) { configCollector.togetherLastSentControlAtElapsedMs = v }
    internal var togetherLastSentControlAction: moe.rukamori.archivetune.together.ControlAction? get() = configCollector.togetherLastSentControlAction; set(v) { configCollector.togetherLastSentControlAction = v }

    internal fun isTogetherApplyingRemote(): Boolean = configCollector.isTogetherApplyingRemote()
    internal val togetherHostId: String get() = configCollector.togetherHostId

    internal fun showTogetherParticipantNotification(participantName: String, joined: Boolean) =
        serviceSessionHolder.showTogetherParticipantNotification(this, participantName, joined)

    internal suspend fun getOrCreateTogetherClientId(): String = configCollector.getOrCreateTogetherClientId()

    internal val togetherCoordinator: ServiceTogetherCoordinator by lazy {
        ServiceTogetherCoordinator(
            configCollector = configCollector,
            playerProvider = { player },
            delegate = object : ServiceTogetherCoordinator.Delegate {
                override fun getString(resId: Int): String = this@MusicService.getString(resId)
                override fun showTogetherNotice(message: String, key: String?) = this@MusicService.showTogetherNotice(message, key)
                override fun playNext(items: List<MediaItem>) = this@MusicService.playNext(items)
                override fun addToQueue(items: List<MediaItem>) = this@MusicService.addToQueue(items)
                override var suppressAutoPlayback: Boolean
                    get() = this@MusicService.suppressAutoPlayback
                    set(value) { this@MusicService.suppressAutoPlayback = value }
                override var currentQueue: Queue
                    get() = this@MusicService.currentQueue
                    set(value) { this@MusicService.currentQueue = value }
                override var queueTitle: String?
                    get() = this@MusicService.queueTitle
                    set(value) { this@MusicService.queueTitle = value }
                override fun getPendingGuestControl(): TogetherPendingGuestControl? = togetherPendingGuestControl
                override fun clearPendingGuestControl() { togetherPendingGuestControl = null }
            },
        )
    }

    internal suspend fun applyHostControl(action: moe.rukamori.archivetune.together.ControlAction) =
        togetherCoordinator.applyHostControl(action)

    internal suspend fun applyHostAddTrack(track: moe.rukamori.archivetune.together.TogetherTrack, mode: moe.rukamori.archivetune.together.AddTrackMode) =
        togetherCoordinator.applyHostAddTrack(track, mode)

    internal suspend fun buildTogetherRoomState(sessionId: String, hostId: String): moe.rukamori.archivetune.together.TogetherRoomState =
        togetherCoordinator.buildTogetherRoomState(sessionId, hostId)

    internal suspend fun applyRemoteRoomState(state: moe.rukamori.archivetune.together.TogetherRoomState, force: Boolean = false) =
        togetherCoordinator.applyRemoteRoomState(state, force)

    internal fun ensureStartedAsForeground() = serviceLifecycle.ensureStartedAsForeground()
    internal fun promoteToStartedService() = serviceLifecycle.promoteToStartedService()
    internal fun cancelIdleStop() = serviceLifecycle.cancelIdleStop()
    internal fun hasResumablePlaybackNotification(): Boolean = serviceLifecycle.hasResumablePlaybackNotification()
    internal fun scheduleStopIfIdle() = serviceLifecycle.scheduleStopIfIdle()

    override fun onCreate() {
        super.onCreate()
        SpotifyPlaceholders.isOnline = { isNetworkConnected.value }
        SpotifyPlaybackResolver.attachDatabase(database)
        val timingStartNanos = if (moe.rukamori.archivetune.BuildConfig.DEBUG) {
            val t = PlaybackTiming.nowNanos()
            PlaybackTiming.log("SERVICE_CREATE_START", startNanos = PlaybackTiming.processStartNanos.takeIf { it > 0L } ?: t)
            t
        } else 0L
        ProxyAuth.init()
        ensureScopesActive()

        try {
            MusicServiceNotification.createNotificationChannels(
                context = this,
                notificationManager = getSystemService(NotificationManager::class.java),
            )
        } catch (e: Exception) {
            reportException(e)
        }

        val localDjFilter = DjFilterAudioProcessor()
        playerListeners = createMusicServicePlayerListeners()
        localPlayer =
            ExoPlayer
                .Builder(this)
                .setMediaSourceFactory(createMediaSourceFactory())
                .setRenderersFactory(createRenderersFactory(localDjFilter))
                .setLoadControl(createPrimaryLoadControl())
                .setTrackSelector(DefaultTrackSelector(this, SafeTrackSelectionFactory()))
                .setHandleAudioBecomingNoisy(false)
                .setWakeMode(C.WAKE_MODE_NETWORK)
                .setAudioAttributes(
                    playbackAudioAttributes(),
                    false,
                ).setSeekBackIncrementMs(5000)
                .setSeekForwardIncrementMs(5000)
                .build()
                .apply {
                    addAnalyticsListener(PlaybackStatsListener(false, playerListeners))
                    addListener(playerListeners.audioEffectPlayerListener)
                    setOffloadEnabled(false)
                }
        djFilterByPlayer[localPlayer] = localDjFilter
        if (moe.rukamori.archivetune.BuildConfig.DEBUG) {
            PlaybackTiming.log("PLAYER_CREATED", startNanos = timingStartNanos)
        }
        castPlaybackRepository = CastPlaybackRepositoryLocator.get(this)
        val basePlayer =
            castPlaybackRepository
                .createPlayer(
                    context = this,
                    localPlayer = localPlayer,
                    mediaItemResolver = CastMediaItemResolver(::resolveMediaItemForCast),
                )
        val initialDualForwardingPlayer = DualForwardingPlayer(basePlayer).apply {
            canHandleNextMediaItem = { activeVideoPlayerInternal != null && videoAutoAdvanceEnabled }
            canHandlePreviousMediaItem = { activeVideoPlayerInternal != null }
            onNextMediaItemRequested = {
                skipToNextVideoFromMediaSession()
                true
            }
            onPreviousMediaItemRequested = {
                skipToPreviousVideoFromMediaSession()
                true
            }
        }
        val initialDeck = ExoDeck(player = localPlayer, djFilter = localDjFilter)
        controller =
            ExoDeckController(
                service = this,
                initialDeck = initialDeck,
                dualForwardingPlayer = initialDualForwardingPlayer,
            )
        player =
            initialDualForwardingPlayer.apply {
                addListener(playerListeners)
                sleepTimer = AdvancedSleepTimer(scope, this)
                addListener(sleepTimer)
            }
        playerInitialized.value = true
        queueManager
        widgetUpdater =
            MusicServiceWidgetUpdater(
                service = this,
                player = player,
                scope = scope,
                loadWidgetInsights = loadWidgetInsightsUseCase,
            )

        sponsorBlockPlaybackController.attach(
            player = player,
            scope = scope,
            playbackSourceProvider = { mediaId ->
                actualPlaybackSources.value[mediaId] ?: currentPlaybackSource
            },
            isTransitionActive = {
                isCrossfading || crossfadeHandoffInProgress || (isControllerInitialized && controller.transitionDeck != null)
            },
        )

        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            audioManager.setAllowedCapturePolicy(android.media.AudioAttributes.ALLOW_CAPTURE_BY_ALL)
        }
        wakeLock =
            (getSystemService(Context.POWER_SERVICE) as PowerManager)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ArchiveTune:Playback")
                .also { it.setReferenceCounted(false) }
        setupAudioFocusRequest()

        mediaLibrarySessionCallback.apply {
            toggleLike = ::toggleLike
            toggleStartRadio = ::toggleStartRadio
            toggleLibrary = ::toggleLibrary
            moveInShuffleOrder = ::moveInShuffleOrderInternal
        }
        serviceSessionHolder.buildMediaLibrarySession(
            service = this,
            player = player,
            callback = mediaLibrarySessionCallback,
            scope = scope,
        )
        setMediaNotificationProvider(
            serviceSessionHolder.createNotificationProvider(this),
        )

        player.repeatMode = REPEAT_MODE_OFF

        serviceSessionHolder.initSessionTokenAndController(this, MusicService::class.java)

        connectivityManager = getSystemService()!!
        connectivityObserver = NetworkConnectivityObserver(this)

        if (!isBecomingNoisyRegistered) {
            androidx.core.content.ContextCompat.registerReceiver(
                this,
                becomingNoisyReceiver,
                android.content.IntentFilter(android.media.AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            isBecomingNoisyRegistered = true
        }

        serviceLifecycle.onCreate()
    }
    internal fun ensureScopesActive() {
        if (!scopeJob.isActive) scopeJob = Job()
        if (!scope.isActive) scope = CoroutineScope(Dispatchers.Main + scopeJob)
        if (!ioScope.isActive) ioScope = CoroutineScope(Dispatchers.IO + scopeJob)
        startDiscordSyncWorker()
    }

    override fun cancelRestoredQueueHydration() {
        queuePersistenceStore.cancelRestoredQueueHydration()
        restoredQueueHydrationGeneration.incrementAndGet()
        restoredQueueBackfillJob?.cancel()
        restoredQueueBackfillJob = null
        isHydratingRestoredQueue = false
    }

    override fun ensurePresenceManager() = ensurePresenceManagerInternal()

    internal fun calculateAudioNormalizationFactor(format: FormatEntity?, normalizeAudio: Boolean): Float =
        moe.rukamori.archivetune.playback.audio.calculateAudioNormalizationFactor(format, normalizeAudio)

    override fun resolveAudioNormalizationFactor(mediaId: String?, format: FormatEntity?, normalizeAudio: Boolean): Float =
        moe.rukamori.archivetune.playback.audio.resolveAudioNormalizationFactor(mediaId, format, normalizeAudio)

    override fun hasBluetoothConnectPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    override fun registerBluetoothReceiver(receiver: BroadcastReceiver) {
        val filter = IntentFilter(BluetoothDevice.ACTION_ACL_CONNECTED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) registerReceiver(receiver, filter, RECEIVER_EXPORTED) else registerReceiver(receiver, filter)
    }

    override fun unregisterBluetoothReceiver(receiver: BroadcastReceiver) { runCatching { unregisterReceiver(receiver) } }

    internal fun forceRevivePlayback(): Boolean = playbackRecoveryEngine.forceRevivePlayback()
    internal fun evictMediaConnectionPools() = playerEngineHolder.evictMediaConnectionPools()

    override fun updateNotification() {
        serviceSessionHolder.updateNotification(
            context = this, player = player, mediaMetadata = currentMediaMetadata.value ?: player.currentMetadata,
            hasMetadata = currentMediaMetadata.value != null || player.currentMediaItem != null, isLiked = currentSong.value?.song?.liked == true,
        )
    }

    fun refreshPlaybackNotification() {
        serviceSessionHolder.refreshPlaybackNotification(
            context = this, player = player, mediaMetadata = currentMediaMetadata.value ?: player.currentMetadata,
            hasMetadata = currentMediaMetadata.value != null || player.currentMediaItem != null, isLiked = currentSong.value?.song?.liked == true,
            onUpdateNotification = ::onUpdateNotification,
        )
    }

    /** True only while the shared MediaSession player is playing a KeuMusic radio queue. */
    fun isRadioPlayback(): Boolean =
        player.currentMediaItem?.mediaId?.startsWith("keumusic-radio:") == true

    fun canRestoreMusicPlaybackFromRadio(): Boolean = radioReturnSnapshot != null

    /**
     * Starts a station queue through the service-owned shared player. The music timeline,
     * queue object and position are retained separately so radio navigation never mutates
     * the user's music queue.
     */
    fun startRadioPlayback(items: List<MediaItem>, startIndex: Int) {
        if (items.isEmpty()) return
        stopVideoPlayback(restoreMusic = true)
        if (!isRadioPlayback()) {
            val count = player.mediaItemCount
            if (count > 0) {
                radioReturnSnapshot = RadioReturnSnapshot(
                    items = (0 until count).map(player::getMediaItemAt),
                    index = player.currentMediaItemIndex.coerceAtLeast(0),
                    positionMs = player.currentPosition.coerceAtLeast(0L),
                    playWhenReady = player.playWhenReady,
                    repeatMode = player.repeatMode,
                    shuffleEnabled = player.shuffleModeEnabled,
                    queue = queueManager.getCurrentQueue(),
                    queueTitle = queueManager.getQueueTitle(),
                    metadata = currentMediaMetadata.value,
                    crossfadeEnabled = crossfadeEnabled,
                    automixEnabled = automixEnabled,
                    suppressAutoPlayback = suppressAutoPlayback,
                    playbackSource = currentPlaybackSource,
                )
            }
            queueManager.setExternalPlaybackQueue(EmptyQueue, "Rádio KeuMusic Top")
        }
        crossfadeEnabled = false
        automixEnabled = false
        suppressAutoPlayback = true
        currentPlaybackSource = PlaybackSource.YT_MUSIC
        player.repeatMode = REPEAT_MODE_OFF
        player.shuffleModeEnabled = false
        val selectedIndex = startIndex.coerceIn(items.indices)
        player.setMediaItems(items, selectedIndex, 0L)
        player.prepare()
        player.play()
        currentMediaMetadata.value = items[selectedIndex].metadata
        refreshPlaybackNotification()
    }

    /** Restores the exact music timeline captured when radio took over the shared player. */
    fun restoreMusicPlaybackFromRadio(): Boolean {
        val snapshot = radioReturnSnapshot ?: return false
        if (activeVideoPlayerInternal != null) stopVideoPlayback(restoreMusic = false)
        radioReturnSnapshot = null
        queueManager.setExternalPlaybackQueue(snapshot.queue, snapshot.queueTitle)
        crossfadeEnabled = snapshot.crossfadeEnabled
        automixEnabled = snapshot.automixEnabled
        suppressAutoPlayback = snapshot.suppressAutoPlayback
        currentPlaybackSource = snapshot.playbackSource
        player.setMediaItems(snapshot.items, snapshot.index.coerceIn(snapshot.items.indices), snapshot.positionMs)
        player.repeatMode = snapshot.repeatMode
        player.shuffleModeEnabled = snapshot.shuffleEnabled
        player.prepare()
        currentMediaMetadata.value = snapshot.metadata ?: snapshot.items.getOrNull(snapshot.index)?.metadata
        if (snapshot.playWhenReady) player.play() else player.pause()
        refreshPlaybackNotification()
        return true
    }

    private fun discardRadioReturnSnapshot() {
        radioReturnSnapshot?.let { snapshot ->
            crossfadeEnabled = snapshot.crossfadeEnabled
            automixEnabled = snapshot.automixEnabled
            suppressAutoPlayback = snapshot.suppressAutoPlayback
            currentPlaybackSource = snapshot.playbackSource
        }
        radioReturnSnapshot = null
    }

    /** Music queue mutations must never append music into the active radio station timeline. */
    private fun restoreMusicBeforeQueueMutation() {
        if (!isRadioPlayback()) return
        if (!restoreMusicPlaybackFromRadio()) {
            player.stop()
            player.clearMediaItems()
            currentMediaMetadata.value = null
            queueManager.setExternalPlaybackQueue(EmptyQueue, null)
        }
    }

    internal suspend fun recoverSong(mediaId: String, playbackData: YTPlayerUtils.PlaybackData? = null) =
        playbackRecoveryEngine.recoverSong(mediaId, playbackData)

    @UnstableApi
    fun startVideoPlayback(mediaSource: MediaSource, metadata: MediaMetadata): ExoPlayer =
        startVideoPlaybackInternal(mediaSource, metadata, preserveAutoAdvanceState = false)

    @UnstableApi
    private fun startVideoPlaybackInternal(
        mediaSource: MediaSource,
        metadata: MediaMetadata,
        preserveAutoAdvanceState: Boolean,
    ): ExoPlayer {
        if (!preserveAutoAdvanceState) {
            videoAutoAdvanceJob?.cancel()
            videoAutoAdvanceJob = null
            videoAutoAdvanceEnabled = true
            videoRecommendedQueue.clear()
            if (metadata.id in videoQueue) {
                videoQueueIndex = videoQueue.indexOf(metadata.id)
            } else {
                videoQueue.clear()
                videoQueueIndex = -1
                videoNextEndpoint = WatchEndpoint(videoId = metadata.id)
                videoNextContinuation = null
                videoPlayedIds.clear()
            }
            videoPlayedIds.add(metadata.id)
        }

        activeVideoPlayerInternal?.let { current ->
            if (current.currentMediaItem?.mediaId == metadata.id) return current
            stopVideoPlaybackInternal(
                restoreMusic = false,
                updateNotification = true,
                disableAutoAdvance = false,
            )
        }

        check(isControllerInitialized) { "O serviço de música ainda não terminou de inicializar." }

        // Build first: a decoder/player construction failure must not interrupt music playback.
        val returnPlayer = playerEngineHolder.activeDeck.player
        val wasPlaying = returnPlayer.isPlaying
        val previousMetadata = currentMediaMetadata.value
        val previousCrossfade = crossfadeEnabled
        val previousAutomix = automixEnabled
        val previousSuppressAutoPlayback = suppressAutoPlayback
        val videoFilter = DjFilterAudioProcessor()
        val videoPlayer = ExoPlayer.Builder(this)
            .setMediaSourceFactory(createMediaSourceFactory())
            .setRenderersFactory(createRenderersFactory(videoFilter))
            .setLoadControl(createPrimaryLoadControl())
            .setTrackSelector(DefaultTrackSelector(this, SafeTrackSelectionFactory()))
            .setHandleAudioBecomingNoisy(false)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setAudioAttributes(playbackAudioAttributes(), false)
            .setSeekBackIncrementMs(5000)
            .setSeekForwardIncrementMs(5000)
            .build()
            .apply {
                addAnalyticsListener(PlaybackStatsListener(false, playerListeners))
                setOffloadEnabled(false)
            }

        try {
            crossfadeEnabledBeforeVideo = previousCrossfade
            automixEnabledBeforeVideo = previousAutomix
            suppressAutoPlaybackBeforeVideo = previousSuppressAutoPlayback
            crossfadeEnabled = false
            automixEnabled = false
            suppressAutoPlayback = true
            controller.cancel()

            playerBeforeVideo = returnPlayer
            wasPlayingBeforeVideo = wasPlaying
            metadataBeforeVideo = previousMetadata
            returnPlayer.pause()

            djFilterByPlayer[videoPlayer] = videoFilter
            activeVideoPlayerInternal = videoPlayer
            videoPlayer.addListener(videoAutoAdvanceListener)

            // Keep the existing MediaSession delegate so notification and lock-screen controls remain intact.
            playerEngineHolder.dualForwardingPlayer.attachPlayer(videoPlayer)
            transferAudioEffects(videoPlayer)
            currentMediaMetadata.value = metadata

            ensureStartedAsForeground()
            promoteToStartedService()
            videoPlayer.setMediaSource(mediaSource)
            videoPlayer.prepare()
            videoPlayer.playWhenReady = true
            refreshPlaybackNotification()
            return videoPlayer
        } catch (error: Throwable) {
            activeVideoPlayerInternal = null
            runCatching { videoPlayer.removeListener(videoAutoAdvanceListener) }
                .onFailure { reportException(it) }
            runCatching {
                playerEngineHolder.dualForwardingPlayer.attachPlayer(returnPlayer)
            }.onFailure { reportException(it) }
            runCatching { videoPlayer.clearVideoSurface() }.onFailure { reportException(it) }
            runCatching { videoPlayer.clearMediaItems() }.onFailure { reportException(it) }
            runCatching { videoPlayer.release() }.onFailure { reportException(it) }
            djFilterByPlayer.remove(videoPlayer)

            currentMediaMetadata.value = previousMetadata
            playerBeforeVideo = null
            metadataBeforeVideo = null
            wasPlayingBeforeVideo = false
            crossfadeEnabled = previousCrossfade
            automixEnabled = previousAutomix
            suppressAutoPlayback = previousSuppressAutoPlayback
            crossfadeEnabledBeforeVideo = false
            automixEnabledBeforeVideo = false
            suppressAutoPlaybackBeforeVideo = false

            if (wasPlaying) {
                runCatching { returnPlayer.play() }.onFailure { reportException(it) }
            }
            runCatching { refreshPlaybackNotification() }.onFailure { reportException(it) }
            throw error
        }
    }

    fun stopVideoPlayback(restoreMusic: Boolean = false, updateNotification: Boolean = true) {
        stopVideoPlaybackInternal(restoreMusic, updateNotification, disableAutoAdvance = true)
    }

    private fun stopVideoPlaybackInternal(
        restoreMusic: Boolean,
        updateNotification: Boolean,
        disableAutoAdvance: Boolean,
    ) {
        if (disableAutoAdvance) {
            videoAutoAdvanceEnabled = false
            videoAutoAdvanceJob?.cancel()
            videoAutoAdvanceJob = null
            videoQueue.clear()
            videoQueueIndex = -1
            videoRecommendedQueue.clear()
            videoPlayedIds.clear()
            videoNextEndpoint = null
            videoNextContinuation = null
        }
        val videoPlayer = activeVideoPlayerInternal ?: return
        activeVideoPlayerInternal = null

        val returnPlayer = playerBeforeVideo ?: playerEngineHolder.activeDeck.player
        val resumeMusic = restoreMusic && wasPlayingBeforeVideo

        // Cleanup is best-effort, but state restoration must always run even if a player call fails.
        runCatching { videoPlayer.removeListener(videoAutoAdvanceListener) }.onFailure { reportException(it) }
        runCatching { videoPlayer.playWhenReady = false }.onFailure { reportException(it) }
        runCatching { videoPlayer.pause() }.onFailure { reportException(it) }
        runCatching { videoPlayer.removeListener(playerListeners.audioEffectPlayerListener) }
            .onFailure { reportException(it) }
        runCatching { playerEngineHolder.dualForwardingPlayer.attachPlayer(returnPlayer) }
            .onFailure { reportException(it) }
        runCatching { returnPlayer.addListener(playerListeners.audioEffectPlayerListener) }
            .onFailure { reportException(it) }

        djFilterByPlayer.remove(videoPlayer)
        runCatching { videoPlayer.clearVideoSurface() }.onFailure { reportException(it) }
        runCatching { videoPlayer.clearMediaItems() }.onFailure { reportException(it) }
        runCatching { videoPlayer.release() }.onFailure { reportException(it) }

        currentMediaMetadata.value = metadataBeforeVideo
        playerBeforeVideo = null
        metadataBeforeVideo = null
        crossfadeEnabled = crossfadeEnabledBeforeVideo
        automixEnabled = automixEnabledBeforeVideo
        suppressAutoPlayback = suppressAutoPlaybackBeforeVideo
        crossfadeEnabledBeforeVideo = false
        automixEnabledBeforeVideo = false
        suppressAutoPlaybackBeforeVideo = false
        wasPlayingBeforeVideo = false

        if (resumeMusic) {
            runCatching { returnPlayer.play() }.onFailure { reportException(it) }
            scheduleCrossfade()
        }
        if (updateNotification) {
            runCatching { refreshPlaybackNotification() }.onFailure { reportException(it) }
        }
    }

    fun setVideoQueue(videoIds: List<String>, selectedVideoId: String) {
        val validIds = videoIds
            .filter { it.matches(Regex("[A-Za-z0-9_-]{11}")) }
            .distinct()
        videoQueue.clear()
        videoQueue.addAll(validIds)
        videoQueueIndex = videoQueue.indexOf(selectedVideoId)
        videoRecommendedQueue.clear()
        videoPlayedIds.clear()
        videoPlayedIds.add(selectedVideoId)
        videoNextEndpoint = WatchEndpoint(videoId = selectedVideoId)
        videoNextContinuation = null
        videoAutoAdvanceEnabled = true
    }

    private fun skipToNextVideoFromMediaSession() {
        val active = activeVideoPlayerInternal ?: return
        val currentId = active.currentMediaItem?.mediaId ?: return
        if (videoAutoAdvanceJob?.isActive == true) return
        videoAutoAdvanceJob = scope.launch {
            try {
                advanceVideoPlayback(active, currentId)
            } finally {
                if (videoAutoAdvanceJob === currentCoroutineContext()[Job]) {
                    videoAutoAdvanceJob = null
                }
            }
        }
    }

    private fun skipToPreviousVideoFromMediaSession() {
        val active = activeVideoPlayerInternal ?: return
        val previousId = if (videoQueueIndex > 0) videoQueue[--videoQueueIndex] else null
        if (previousId == null) {
            active.seekTo(0L)
            return
        }
        videoAutoAdvanceJob?.cancel()
        videoAutoAdvanceJob = scope.launch {
            try {
                val stream = withContext(Dispatchers.IO) {
                    InnerTubeVideoResolver.resolve(videoId = previousId, preferredMaxHeight = 720)
                }
                val metadata = MediaMetadata(
                    id = stream.id,
                    title = stream.title,
                    artists = listOf(MediaMetadata.Artist(id = null, name = stream.uploader)),
                    duration = stream.durationSeconds.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                    thumbnailUrl = stream.thumbnailUrl,
                    isMusicVideo = true,
                )
                val mediaSource = createVideoMediaSource(stream, metadata)
                if (activeVideoPlayerInternal === active) {
                    videoPlayedIds.add(previousId)
                    videoNextEndpoint = WatchEndpoint(videoId = previousId)
                    videoNextContinuation = null
                    startVideoPlaybackInternal(mediaSource, metadata, preserveAutoAdvanceState = true)
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                android.util.Log.w("KeuMusicVideo", "Falha ao voltar para o vídeo anterior", error)
                activeVideoPlayerInternal?.takeIf { it === active }?.seekTo(0L)
            } finally {
                if (videoAutoAdvanceJob === currentCoroutineContext()[Job]) {
                    videoAutoAdvanceJob = null
                }
            }
        }
    }

    private suspend fun advanceVideoPlayback(endedPlayer: ExoPlayer, endedVideoId: String) {
        if (!videoAutoAdvanceEnabled || activeVideoPlayerInternal !== endedPlayer) return
        repeat(5) {
            val nextVideoId = nextVideoCandidate(endedVideoId) ?: return
            videoPlayedIds.add(nextVideoId)
            try {
                val stream = withContext(Dispatchers.IO) {
                    InnerTubeVideoResolver.resolve(videoId = nextVideoId, preferredMaxHeight = 720)
                }
                val metadata = MediaMetadata(
                    id = stream.id,
                    title = stream.title,
                    artists = listOf(MediaMetadata.Artist(id = null, name = stream.uploader)),
                    duration = stream.durationSeconds.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                    thumbnailUrl = stream.thumbnailUrl,
                    isMusicVideo = true,
                )
                val mediaSource = createVideoMediaSource(stream, metadata)
                if (!videoAutoAdvanceEnabled || activeVideoPlayerInternal !== endedPlayer) return
                startVideoPlaybackInternal(mediaSource, metadata, preserveAutoAdvanceState = true)
                android.util.Log.i("KeuMusicVideo", "Reprodução automática avançou para $nextVideoId")
                return
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                android.util.Log.w("KeuMusicVideo", "Falha ao preparar próximo vídeo $nextVideoId; tentando outro", error)
            }
        }
        android.util.Log.w("KeuMusicVideo", "Não há outro vídeo reproduzível na fila nem nas recomendações.")
    }

    private suspend fun nextVideoCandidate(currentVideoId: String): String? {
        if (videoQueueIndex in 0 until videoQueue.lastIndex) {
            val nextId = videoQueue[++videoQueueIndex]
            videoRecommendedQueue.clear()
            videoNextEndpoint = WatchEndpoint(videoId = nextId)
            videoNextContinuation = null
            return nextId
        }
        if (videoRecommendedQueue.isNotEmpty()) return videoRecommendedQueue.removeFirst()

        repeat(3) {
            val result = withContext(Dispatchers.IO) {
                YouTube.next(
                    endpoint = videoNextEndpoint ?: WatchEndpoint(videoId = currentVideoId),
                    continuation = videoNextContinuation,
                    followAutomixPreview = true,
                ).getOrThrow()
            }
            videoNextEndpoint = result.endpoint
            videoNextContinuation = result.continuation
            result.items.asSequence()
                .map { it.id }
                .filter { id ->
                    id.matches(Regex("[A-Za-z0-9_-]{11}")) &&
                        id != currentVideoId &&
                        id !in videoPlayedIds &&
                        id !in videoRecommendedQueue
                }
                .forEach(videoRecommendedQueue::addLast)
            if (videoRecommendedQueue.isNotEmpty()) return videoRecommendedQueue.removeFirst()
            if (result.continuation.isNullOrBlank()) return null
        }
        return null
    }

    @UnstableApi
    private fun createVideoMediaSource(
        stream: InnerTubeVideoResolver.ResolvedVideoStream,
        metadata: MediaMetadata,
    ): MediaSource {
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(stream.requestHeaders["User-Agent"].orEmpty())
            .setDefaultRequestProperties(stream.requestHeaders)
        val media3Metadata = androidx.media3.common.MediaMetadata.Builder()
            .setTitle(stream.title)
            .setArtist(stream.uploader)
            .setArtworkUri(stream.thumbnailUrl?.let(android.net.Uri::parse))
            .build()
        val videoItem = MediaItem.Builder()
            .setMediaId(stream.id)
            .setTag(metadata)
            .setMediaMetadata(media3Metadata)
            .setUri(stream.videoUrl)
            .setMimeType(stream.videoMimeType)
            .build()
        return when (stream.sourceType) {
            InnerTubeVideoResolver.SourceType.MERGED -> {
                val audioUrl = stream.audioUrl ?: error("O extrator não retornou a faixa de áudio.")
                val audioItem = MediaItem.Builder()
                    .setMediaId("${stream.id}:audio")
                    .setUri(audioUrl)
                    .setMimeType(stream.audioMimeType ?: "audio/mp4")
                    .build()
                val videoSource = ProgressiveMediaSource.Factory(httpFactory).createMediaSource(videoItem)
                val audioSource = ProgressiveMediaSource.Factory(httpFactory).createMediaSource(audioItem)
                MergingMediaSource(videoSource, audioSource)
            }
            InnerTubeVideoResolver.SourceType.PROGRESSIVE ->
                ProgressiveMediaSource.Factory(httpFactory).createMediaSource(videoItem)
        }
    }

    fun playQueue(queue: Queue, playWhenReady: Boolean = true) {
        stopVideoPlayback(restoreMusic = false)
        discardRadioReturnSnapshot()
        playQueueInternal(queue, playWhenReady)
    }
    fun startRadioSeamlessly() {
        stopVideoPlayback(restoreMusic = false)
        startRadioSeamlesslyInternal()
    }
    fun clearQueue() {
        stopVideoPlayback(restoreMusic = false)
        restoreMusicBeforeQueueMutation()
        clearQueueInternal()
    }
    fun onInfiniteQueueDisabled() = onInfiniteQueueDisabledInternal()
    fun onInfiniteQueueEnabled() = onInfiniteQueueEnabledInternal()
    fun requestQueuePagination() {
        playerListeners.triggerPagination(isPlaybackEnded = false)
    }
    fun requestPreviousQueuePage(): Boolean = playerListeners.triggerBackwardPagination()
    fun hasPreviousQueuePage(): Boolean {
        val queue = currentQueue as? SpotifyQueue ?: return false
        return queue.hasPreviousPage() || playerListeners.hasPendingBackwardBatch()
    }
    fun stopAndClearPlayback(clearPersistentState: Boolean = false) {
        stopVideoPlayback(restoreMusic = false)
        discardRadioReturnSnapshot()
        stopAndClearPlaybackInternal(clearPersistentState)
    }
    fun playNext(items: List<MediaItem>) {
        stopVideoPlayback(restoreMusic = false)
        restoreMusicBeforeQueueMutation()
        playNextInternal(items)
    }
    fun addToQueue(items: List<MediaItem>) {
        stopVideoPlayback(restoreMusic = false)
        restoreMusicBeforeQueueMutation()
        addToQueueInternal(items)
    }
    fun playFromVoiceSearch(query: String) {
        stopVideoPlayback(restoreMusic = false)
        restoreMusicBeforeQueueMutation()
        playFromVoiceSearchInternal(query)
    }
    internal fun toggleLibrary() = toggleLibraryInternal()
    fun toggleLike() = toggleLikeInternal()
    fun toggleStartRadio() = toggleStartRadioInternal()

    internal fun decodeBandLevelsMb(raw: String?): List<Int> = audioPolicyHolder.decodeBandLevelsMb(raw)
    internal fun encodeBandLevelsMb(levelsMb: List<Int>): String = audioPolicyHolder.encodeBandLevelsMb(levelsMb)
    fun applyEqFlatPreset() = audioPolicyHolder.applyEqFlatPreset()
    fun applySystemEqPreset(presetIndex: Int) = audioPolicyHolder.applySystemEqPreset(presetIndex) { localPlayer.audioSessionId }

    internal fun isCurrentPlaybackItemLocal(currentMediaMetadata: MediaMetadata): Boolean =
        currentSong.value?.song?.isLocal == true || currentMediaMetadata.id.trim().isLocalMediaId() || player.currentMediaItem?.localConfiguration?.uri?.shouldBypassPlayerCache() == true

    internal fun onPlayerError(error: PlaybackException): RecoveryDecision =
        if (activeVideoPlayerInternal != null) {
            // Never route a video HTTP failure into the audio-only song recovery path.
            RecoveryDecision.None
        } else {
            playbackRecoveryEngine.onPlayerError(error)
        }

    internal suspend fun handlePresenceAndListenBrainz(
        mediaId: String?, mediaMetadata: MediaMetadata?, durationMs: Long, positionMs: Long, reason: String,
    ) = handlePresenceAndListenBrainzInternal(mediaId, mediaMetadata, durationMs, positionMs, reason)

    override fun updateAudioOffload(enabled: Boolean) {
        playerEngineHolder.updateAudioOffload(enabled, crossfadeEnabled)
    }

    internal fun updateWakeLock() = serviceLifecycle.updateWakeLock()

    override fun acquireWakeLock() {
        runCatching { wakeLock?.acquire() }
    }

    override fun releaseWakeLock() {
        runCatching { wakeLock?.release() }
    }

    override fun isWakeLockHeld(): Boolean = wakeLock?.isHeld == true

    private fun createPrimaryLoadControl(): DefaultLoadControl = playerEngineHolder.createPrimaryLoadControl()

    internal fun createCrossfadeLoadControl(): DefaultLoadControl = playerEngineHolder.createCrossfadeLoadControl()

    internal fun createRenderersFactory(djFilter: DjFilterAudioProcessor) =
        playerEngineHolder.createRenderersFactory(this, djFilter)

    internal fun djFilterFor(player: ExoPlayer?): DjFilterAudioProcessor? = playerEngineHolder.djFilterFor(player)

    internal fun resetDjFilters(vararg players: ExoPlayer?) {
        playerEngineHolder.resetDjFilters(*players)
    }

    internal fun handlePlaybackStatsReady(
        eventTime: AnalyticsListener.EventTime,
        playbackStats: PlaybackStats,
    ) = PlaybackHistoryStore(this).handlePlaybackStatsReady(eventTime, playbackStats)

    internal fun currentPresenceSong(): Song? =
        resolvePresenceSong(
            dbSong = currentSong.value,
            mediaMetadata = player.currentMetadata,
            durationMs = player.duration,
        )

    internal fun createTransientSongFromMedia(media: MediaMetadata): Song =
        moe.rukamori.archivetune.playback.discord.createTransientSongFromMedia(media)

    override fun onDestroy() {
        if (isBecomingNoisyRegistered) {
            runCatching { unregisterReceiver(becomingNoisyReceiver) }
            isBecomingNoisyRegistered = false
        }
        SpotifyPlaceholders.isOnline = { true }
        sponsorBlockPlaybackController.detach()
        serviceLifecycle.onDestroy {
            super.onDestroy()
        }
    }

    override fun onBind(intent: Intent?): android.os.IBinder? =
        serviceLifecycle.onBind(intent, super.onBind(intent))

    override fun onUnbind(intent: Intent?): Boolean {
        serviceLifecycle.onUnbind(intent)
        return super.onUnbind(intent)
    }

    override fun onRebind(intent: Intent?) {
        serviceLifecycle.onRebind(intent)
        super.onRebind(intent)
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        serviceLifecycle.onTaskRemoved(rootIntent)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession =
        serviceLifecycle.onGetSession(controllerInfo)

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int =
        serviceLifecycle.onStartCommand(intent, flags, startId) {
            super.onStartCommand(intent, flags, startId)
        }

    override fun onUpdateNotification(
        session: MediaSession,
        startInForegroundRequired: Boolean,
    ) {
        serviceLifecycle.onUpdateNotification(session, startInForegroundRequired) { keepInForeground ->
            try {
                super.onUpdateNotification(session, keepInForeground)
            } catch (e: IllegalStateException) {
                reportException(e)
            } catch (e: Exception) {
                reportException(e)
            }
        }
    }

    override val dataStore: DataStore<Preferences> get() = (this as Context).dataStore

    override val serviceBinder: IBinder get() = binder

    override val mediaLibrarySession: MediaLibrarySession get() = mediaSession

    override fun computeEffectivePlayerVolume(volume: Float, factor: Float, focus: Float): Float = this.calculateEffectivePlayerVolume(volume, factor, focus)
    override fun applyEffectiveVolume(volume: Float) = this.updateEffectiveVolume(volume)
    override fun updateCurrentMediaMetadata(metadata: MediaMetadata?) { currentMediaMetadata.value = metadata }
    override fun dispatchDiscordSync(reason: String, force: Boolean) = this.requestDiscordSync(reason = reason, force = force)
    override fun handleMediaNotificationDismissedWhilePausedInBackground() {
        pausedPresenceGate = PausedPresenceGate.HiddenByNotificationDismiss
        requestDiscordSync(reason = "notification_dismissed_while_paused_background", force = true)
    }

    override fun initLyricsPreloadManager() {
        lyricsPreloadManager = LyricsPreloadManager(context = this, database = database, networkConnectivity = connectivityObserver, lyricsHelper = lyricsHelper)
    }

    override fun parseEqSettings(prefs: Preferences): EqSettings = this.readEqSettingsFromPrefs(prefs)
    override fun applyEqSettings(settings: EqSettings) = this.applyEqSettingsToEffects(settings)
    override fun onDeviceMuteChanged() = this.handleDeviceMuteStateChanged(playbackRequestedWhileMuted = false)
    override fun removeMuteRecoveryObserver() = this.unregisterMuteRecoveryObserver()
    override fun schedulePlayerCrossfade() = this.scheduleCrossfade()
    override fun cancelPlayerCrossfade(resetVolume: Boolean, resetPauseAtEnd: Boolean) = this.cancelCrossfade(resetVolume = resetVolume, resetPauseAtEnd = resetPauseAtEnd)
    override fun registerCacheListener(key: String) = this.registerCacheListenerForKey(key)
    override suspend fun performTrimPlayerCache(limitBytes: Long) = playbackRecoveryEngine.trimPlayerCacheToBytes(limitBytes)
    override fun createScrobbleManager(minSongDuration: Int, scrobbleDelayPercent: Float, scrobbleDelaySeconds: Int): moe.rukamori.archivetune.utils.ScrobbleManager =
        moe.rukamori.archivetune.utils.ScrobbleManager(ioScope, minSongDuration = minSongDuration, scrobbleDelayPercent = scrobbleDelayPercent, scrobbleDelaySeconds = scrobbleDelaySeconds)

    override suspend fun restorePersistentState() {
        val persistedQueue = readPersistentObject<PersistQueue>(QueuePersistenceStore.PERSISTENT_QUEUE_FILE)
        val persistedPlayerState = readPersistentObject<PersistPlayerState>(QueuePersistenceStore.PERSISTENT_PLAYER_STATE_FILE)
        if (persistedQueue != null || persistedPlayerState != null) isRestoringPersistentState = true
        var restoredQueue = false
        try {
            persistedQueue?.let { queue -> restorePersistentQueue(queue); restoredQueue = true }
            persistedPlayerState?.let { playerState -> restorePersistentPlayerState(playerState, restoredQueue) }
        } finally {
            isRestoringPersistentState = false
        }
    }

    override fun clearQueuePersistenceFiles() = this.clearPersistedQueueFiles()
    override suspend fun saveQueueToStorage() = this.saveQueueToDisk()
    override fun startForegroundPlaybackService(): Boolean = serviceSessionHolder.startForegroundPlaybackService(this)
    override fun stopForegroundService() = serviceSessionHolder.stopForegroundService(this)
    override fun stopSelfService() = stopSelf()
    override fun startSelfService() { runCatching { startService(Intent(this, MusicService::class.java)) }.onFailure { reportException(it) } }
    override fun registerAudioDeviceCallback() = audioPolicyHolder.registerAudioDeviceCallback(mainLooper, currentAudioOutputDeviceSignature())
    override fun unregisterAudioDeviceCallback() = audioPolicyHolder.unregisterAudioDeviceCallback()
    override fun cancelStreamPrefetch() = this.cancelPrefetch()
    override fun setDiscordServiceStopping(stopping: Boolean) { discordServiceStopping = stopping }
    override fun cancelEffectiveVolumeRamp() = audioPolicyHolder.cancelEffectiveVolumeRamp()
    override fun cancelAudioRouteRecovery() = audioPolicyHolder.cancelAudioRouteRecovery()
    override suspend fun stopTogether() = stopTogetherInternal()
    override fun abandonPlaybackAudioFocus() = this.abandonAudioFocus()
    override fun releaseServiceAudioEffects() = this.releaseAudioEffects()
    override fun releaseReserveAndTransitionDecks() = playerEngineHolder.releaseReserveAndTransitionDecks()
    override fun removeDjFilterFromLocalPlayer() = playerEngineHolder.removeDjFilterFromLocalPlayer()
    override fun removePlayerListeners() {
        localPlayer.removeListener(playerListeners.audioEffectPlayerListener)
        player.removeListener(playerListeners)
        player.removeListener(sleepTimer)
    }

    override fun releasePlayer() {
        stopVideoPlayback(restoreMusic = false, updateNotification = false)
        playerEngineHolder.releasePlayer()
    }
    override fun releaseAllCacheListeners() = this.unregisterAllCacheListeners()
    override fun cancelScopeJob() = scopeJob.cancel()
    override fun isTogetherHostSessionActive(): Boolean = configCollector.isTogetherHostSessionActive()
    override fun isTogetherSessionIdle(): Boolean = configCollector.isTogetherSessionIdle()
    override fun resetTogetherSessionState() = configCollector.resetTogetherSessionState()
    override fun isTogetherGuestSessionActive(): Boolean = this.isTogetherGuestSession()
    override fun stopAndClearPlaybackSession(clearPersistentState: Boolean) = this.stopAndClearPlayback(clearPersistentState)

    // ── Widget Support ────────────────────────────────────────────────────────────

    fun updateWidget() = widgetUpdater.update()

    inner class MusicBinder : Binder() {
        val service: MusicService get() = this@MusicService
    }
}
