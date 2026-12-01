/*
 * KeuMusic (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune

import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.navigation.NavHostController
import dagger.hilt.android.AndroidEntryPoint
import moe.rukamori.archivetune.db.MusicDatabase
import moe.rukamori.archivetune.onboarding.OnboardingViewModel
import moe.rukamori.archivetune.download.DownloadUtil
import moe.rukamori.archivetune.playback.PlayerConnection
import moe.rukamori.archivetune.playback.host.PlayerConnectionHolder
import moe.rukamori.archivetune.playback.service.MusicServiceBinding
import moe.rukamori.archivetune.ui.PlayerViewModel
import moe.rukamori.archivetune.ui.main.setupMainActivity
import moe.rukamori.archivetune.ui.navigation.MainIntentRouter
import moe.rukamori.archivetune.ui.system.SystemBarController
import moe.rukamori.archivetune.utils.SyncUtils
import javax.inject.Inject
import kotlinx.coroutines.delay

@Suppress("DEPRECATION")
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject
    lateinit var database: MusicDatabase

    @Inject
    lateinit var downloadUtil: DownloadUtil

    @Inject
    lateinit var syncUtils: SyncUtils

    @Inject
    lateinit var playerConnectionHolder: PlayerConnectionHolder

    private val musicServiceBinding = MusicServiceBinding(this)
    private val intentRouter = MainIntentRouter(this, musicServiceBinding)

    init {
        musicServiceBinding.intentRouter = intentRouter
    }

    private lateinit var navController: NavHostController

    private var pendingIntent: Intent?
        get() = intentRouter.pendingIntent
        set(value) { intentRouter.pendingIntent = value }

    private var pendingBackupRestoreUri: Uri?
        get() = intentRouter.pendingBackupRestoreUri
        set(value) { intentRouter.pendingBackupRestoreUri = value }

    private var aodModeLaunchRequestCount: Int
        get() = intentRouter.aodModeLaunchRequestCount
        set(value) { intentRouter.aodModeLaunchRequestCount = value }

    private val playerConnection: PlayerConnection?
        get() = musicServiceBinding.playerConnection

    private val systemBarController = SystemBarController(this)
    private var isOnboardingCompleted by mutableStateOf<Boolean?>(null)
    private var isReady by mutableStateOf(false)
    private var orientationPulse by mutableIntStateOf(0)
    private var lastKnownOrientation: Int = Configuration.ORIENTATION_UNDEFINED
    internal val playerViewModel: PlayerViewModel by viewModels()
    private val onboardingViewModel: OnboardingViewModel by viewModels()

    override fun onStart() {
        super.onStart()
        musicServiceBinding.onStart()
    }

    override fun onStop() {
        musicServiceBinding.onStop()
        super.onStop()
    }

    override fun onDestroy() {
        super.onDestroy()
        musicServiceBinding.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && systemBarController.immersiveStatusBarsHidden) {
            systemBarController.setStatusBarsHidden(true)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (::navController.isInitialized) {
            handleIntent(intent, navController)
        } else {
            pendingIntent = intent
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (lastKnownOrientation != Configuration.ORIENTATION_UNDEFINED &&
            newConfig.orientation != lastKnownOrientation
        ) {
            orientationPulse++
        }
        lastKnownOrientation = newConfig.orientation
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        lastKnownOrientation = resources.configuration.orientation
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        setupMainActivity(
            activity = this@MainActivity,
            splashScreen = splashScreen,
            isReady = { isReady },
            isOnboardingCompleted = { isOnboardingCompleted },
            onOnboardingCompleted = { isOnboardingCompleted = it },
        )
        setContent {
            Box(modifier = Modifier.fillMaxSize()) {
                YumaApp(
                activity = this@MainActivity,
                database = database,
                downloadUtil = downloadUtil,
                syncUtils = syncUtils,
                playerConnection = playerConnection,
                systemBarController = systemBarController,
                playerViewModel = playerViewModel,
                onboardingViewModel = onboardingViewModel,
                pendingIntent = pendingIntent,
                onClearPendingIntent = { pendingIntent = null },
                pendingBackupRestoreUri = pendingBackupRestoreUri,
                onClearPendingBackupRestoreUri = { pendingBackupRestoreUri = null },
                aodModeLaunchRequestCount = aodModeLaunchRequestCount,
                onResetAodLaunchRequestCount = { aodModeLaunchRequestCount = 0 },
                onNavControllerCreated = { navController = it },
                onHandleIntent = { intent, controller -> handleIntent(intent, controller) },
                isOnboardingCompleted = isOnboardingCompleted,
                isReady = isReady,
                onReadyChange = { isReady = it },
                )
                RotationLightningEffect(pulse = orientationPulse)
            }
        }
    }

    private fun handleIntent(intent: Intent?, navController: NavHostController) {
        intentRouter.handleIntent(intent, navController)
    }
}


@androidx.compose.runtime.Composable
private fun RotationLightningEffect(pulse: Int) {
    var visible by androidx.compose.runtime.remember(pulse) {
        androidx.compose.runtime.mutableStateOf(pulse > 0)
    }
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 280),
        label = "rotationLightning",
    )
    LaunchedEffect(pulse) {
        if (pulse > 0) {
            visible = true
            delay(80)
            visible = false
        }
    }
    if (pulse > 0 && alpha > 0f) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width * 0.5f
            val cy = size.height * 0.5f
            val bolt = Path().apply {
                moveTo(cx + size.width * 0.055f, cy - size.height * 0.20f)
                lineTo(cx - size.width * 0.018f, cy - size.height * 0.025f)
                lineTo(cx + size.width * 0.028f, cy - size.height * 0.025f)
                lineTo(cx - size.width * 0.060f, cy + size.height * 0.19f)
                lineTo(cx - size.width * 0.010f, cy + size.height * 0.035f)
                lineTo(cx - size.width * 0.042f, cy + size.height * 0.035f)
            }
            drawPath(
                path = bolt,
                color = Color(0xFF00D9FF).copy(alpha = alpha * 0.24f),
                style = Stroke(width = size.minDimension * 0.045f, cap = StrokeCap.Round),
            )
            drawPath(
                path = bolt,
                color = Color(0xFFD8FAFF).copy(alpha = alpha),
                style = Stroke(width = size.minDimension * 0.009f, cap = StrokeCap.Round),
            )
        }
    }
}
