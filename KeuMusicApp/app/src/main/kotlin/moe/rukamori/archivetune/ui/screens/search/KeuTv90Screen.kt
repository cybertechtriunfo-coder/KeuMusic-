/*
 * KeuMusic | KeuTV90
 * Retro television channels opened inside KeuMusic.
 */
package moe.rukamori.archivetune.ui.screens.search

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.graphics.Bitmap
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.window.DialogProperties
import androidx.navigation.NavController

private const val KEUTV90_URL = "https://keutv90.pages.dev/"

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun KeuTv90Screen(navController: NavController) {
    val context = LocalContext.current
    var webView by remember { mutableStateOf<WebView?>(null) }
    var canGoBack by remember { mutableStateOf(false) }
    var pageTitle by remember { mutableStateOf("KeuTV90 • Clássicos dos anos 90") }
    var loadError by remember { mutableStateOf<String?>(null) }
    var fullScreenView by remember { mutableStateOf<View?>(null) }
    var fullScreenCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    fun exitFullScreen() {
        val callback = fullScreenCallback
        fullScreenCallback = null
        fullScreenView = null
        callback?.onCustomViewHidden()
    }

    BackHandler(enabled = fullScreenView != null) {
        exitFullScreen()
    }

    BackHandler(enabled = fullScreenView == null && canGoBack) {
        webView?.goBack()
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 30.dp, start = 12.dp, end = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(onClick = {
                if (fullScreenView != null) exitFullScreen()
                else if (webView?.canGoBack() == true) webView?.goBack()
                else navController.navigateUp()
            }) {
                Text("Voltar")
            }
            Column(Modifier.weight(1f)) {
                Text("KeuTV90", style = MaterialTheme.typography.titleMedium)
                Text(pageTitle, style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
        }

        Box(modifier = Modifier.weight(1f)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = {
                WebView(context).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    setLayerType(View.LAYER_TYPE_HARDWARE, null)
                    isVerticalScrollBarEnabled = false
                    isHorizontalScrollBarEnabled = false
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.loadsImagesAutomatically = true
                    settings.mediaPlaybackRequiresUserGesture = false
                    settings.javaScriptCanOpenWindowsAutomatically = true
                    settings.setSupportMultipleWindows(false)
                    settings.cacheMode = android.webkit.WebSettings.LOAD_DEFAULT
                    webChromeClient = object : WebChromeClient() {
                        override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                            fullScreenCallback?.onCustomViewHidden()
                            (view.parent as? ViewGroup)?.removeView(view)
                            fullScreenView = view
                            fullScreenCallback = callback
                        }

                        override fun onHideCustomView() {
                            val callback = fullScreenCallback
                            fullScreenCallback = null
                            fullScreenView = null
                            callback?.onCustomViewHidden()
                        }
                    }
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                            return false
                        }

                        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                            loadError = null
                            canGoBack = view.canGoBack()
                        }

                        override fun onPageFinished(view: WebView, url: String?) {
                            canGoBack = view.canGoBack()
                            pageTitle = view.title?.takeIf { it.isNotBlank() } ?: "Canais clássicos"
                        }

                        override fun onReceivedError(
                            view: WebView,
                            request: WebResourceRequest,
                            error: android.webkit.WebResourceError,
                        ) {
                            if (request.isForMainFrame) {
                                loadError = "Não foi possível carregar o KeuTV90. Verifique sua conexão e tente novamente."
                            }
                        }

                        override fun onReceivedHttpError(
                            view: WebView,
                            request: WebResourceRequest,
                            errorResponse: android.webkit.WebResourceResponse,
                        ) {
                            if (request.isForMainFrame && errorResponse.statusCode >= 400) {
                                loadError = "O site respondeu com erro HTTP " + errorResponse.statusCode + ". Tente novamente ou abra no navegador."
                            }
                        }
                    }
                    // Load exactly once; never restart navigation during Compose recomposition.
                    loadUrl(KEUTV90_URL)
                    webView = this
                }
            },
            update = { view ->
                webView = view
            },
        )

        if (loadError != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.97f))
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("KeuTV90 não abriu", style = MaterialTheme.typography.titleMedium)
                Text(loadError.orEmpty(), style = MaterialTheme.typography.bodyMedium)
                OutlinedButton(onClick = {
                    loadError = null
                    webView?.reload() ?: webView?.loadUrl(KEUTV90_URL)
                }) {
                    Text("Tentar novamente")
                }
                OutlinedButton(onClick = {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(KEUTV90_URL)))
                    }
                }) {
                    Text("Abrir no navegador")
                }
            }
        }
        }
    }

    if (fullScreenView != null) {
        Dialog(
            onDismissRequest = { exitFullScreen() },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
        ) {
            val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
            DisposableEffect(dialogWindow) {
                val controller = dialogWindow?.let {
                    WindowCompat.getInsetsController(it, it.decorView)
                }
                controller?.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller?.hide(WindowInsetsCompat.Type.systemBars())
                onDispose {
                    controller?.show(WindowInsetsCompat.Type.systemBars())
                }
            }
            Box(
                modifier = Modifier.fillMaxSize().background(Color.Black),
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { FrameLayout(context) },
                    update = { container ->
                        val videoView = fullScreenView
                        if (container.childCount != 1 || container.getChildAt(0) !== videoView) {
                            container.removeAllViews()
                            (videoView?.parent as? ViewGroup)?.removeView(videoView)
                            if (videoView != null) {
                                container.addView(
                                    videoView,
                                    FrameLayout.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                    ),
                                )
                            }
                        }
                    },
                )
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            fullScreenCallback?.onCustomViewHidden()
            fullScreenCallback = null
            fullScreenView = null
            webView?.stopLoading()
            webView?.webChromeClient = null
            webView?.destroy()
            webView = null
        }
    }
}
