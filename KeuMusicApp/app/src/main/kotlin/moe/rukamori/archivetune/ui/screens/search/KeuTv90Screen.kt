/*
 * KeuMusic (2026) | Modified work by MuwMix
 * KEUFLIX | Filmes, séries e canais
 * GPL-3.0 License
 */
package moe.rukamori.archivetune.ui.screens.search

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.Intent
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.net.Uri
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.navigation.NavController
import moe.rukamori.archivetune.R

private const val KEUFLIX_HOME_URL = "https://saimo-tv.com.br/"
private const val KEUFLIX_SETUP_URL = "https://saimo-tv.com.br/ajustes#minhas-listas"
private const val KEUFLIX_MOVIES_LIST = "https://filmes-saimo.pages.dev/"
private const val KEUFLIX_CHANNELS_LIST = "https://canais-saimo.pages.dev/"
private const val KEUFLIX_PREFS = "keuflix_saimo_setup"
private const val KEUFLIX_WHITE_LABEL_SCRIPT = """
(function () {
  const brand = /sa[ií]mo(?:\\s*tv)?/gi;
  function cleanBranding() {
    try {
      const walker = document.createTreeWalker(document.body || document.documentElement, NodeFilter.SHOW_TEXT);
      const nodes = [];
      while (walker.nextNode()) nodes.push(walker.currentNode);
      nodes.forEach(node => {
        if (brand.test(node.nodeValue || "")) {
          brand.lastIndex = 0;
          node.nodeValue = (node.nodeValue || "").replace(brand, "");
        }
        brand.lastIndex = 0;
      });
      document.querySelectorAll('img[alt], img[title], img[src]').forEach(img => {
        const label = [img.alt, img.title, img.getAttribute('src')].join(' ');
        if (/sa[ií]mo(?:\\s*tv)?/i.test(label)) img.style.setProperty('display', 'none', 'important');
      });
    } catch (_) {}
  }
  cleanBranding();
  if (!window.__keuflixBrandObserver) {
    window.__keuflixBrandObserver = new MutationObserver(cleanBranding);
    window.__keuflixBrandObserver.observe(document.documentElement, {subtree:true, childList:true, characterData:true});
  }
})();
""".trimIndent()


private val KeuFlixRed = Color(0xFFE50914)
private val KeuFlixBlack = Color(0xFF080808)
private val KeuFlixPanel = Color(0xFF191919)

@Composable
fun KeuTv90Screen(navController: NavController) {
    val context = LocalContext.current
    val prefs = remember(context) {
        context.getSharedPreferences(KEUFLIX_PREFS, Context.MODE_PRIVATE)
    }
    val keuFlixLogo = remember(context) {
        runCatching {
            val encoded = context.resources.openRawResource(R.raw.keuflix_logo_base64)
                .bufferedReader().use { it.readText() }
            val bytes = Base64.decode(encoded, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }.getOrNull()
    }
    var setupComplete by rememberSaveable {
        mutableStateOf(prefs.getBoolean("setup_complete", false))
    }
    var showListGuide by rememberSaveable { mutableStateOf(!setupComplete) }
    var showSaimoSettings by rememberSaveable { mutableStateOf(false) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    var canGoBack by remember { mutableStateOf(false) }
    var pageTitle by remember { mutableStateOf("Filmes, séries e canais") }
    var copiedLabel by rememberSaveable { mutableStateOf<String?>(null) }
    var fullScreenView by remember { mutableStateOf<View?>(null) }
    var fullScreenCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    fun exitFullScreen() {
        val callback = fullScreenCallback
        fullScreenCallback = null
        fullScreenView = null
        callback?.onCustomViewHidden()
    }

    fun copyLink(label: String, link: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(label, link))
        copiedLabel = label
        Toast.makeText(context, "Link copiado! Toque em “CLIQUE AQUI PARA ADICIONAR A LISTA” e cole na categoria correta.", Toast.LENGTH_LONG).show()
    }

    BackHandler(enabled = fullScreenView != null) { exitFullScreen() }
    BackHandler(enabled = fullScreenView == null && showSaimoSettings && canGoBack) {
        webView?.goBack()
    }
    BackHandler(enabled = fullScreenView == null && showSaimoSettings && !canGoBack) {
        showSaimoSettings = false
        showListGuide = true
    }
    BackHandler(enabled = fullScreenView == null && !showSaimoSettings && !showListGuide && canGoBack) {
        webView?.goBack()
    }

    Column(
        modifier = Modifier.fillMaxSize().background(KeuFlixBlack),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 30.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = {
                    when {
                        fullScreenView != null -> exitFullScreen()
                        showSaimoSettings -> {
                            showSaimoSettings = false
                            showListGuide = true
                        }
                        showListGuide && setupComplete -> showListGuide = false
                        else -> navController.navigateUp()
                    }
                },
            ) { Text("Voltar") }
            if (keuFlixLogo != null) {
                Image(bitmap = keuFlixLogo, contentDescription = "Logo KEUFLIX", modifier = Modifier.size(48.dp))
            }
            Column(Modifier.weight(1f)) {
                Text("KEUFLIX", color = KeuFlixRed, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)
                Text(
                    if (showSaimoSettings) "Configuração das listas"
                    else if (showListGuide) "Ativação única das listas"
                    else pageTitle,
                    color = Color.LightGray,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                )
            }
            if (!showListGuide && !showSaimoSettings) {
                OutlinedButton(onClick = { showListGuide = true }) { Text("Listas") }
            }
        }

        when {
            showListGuide -> {
                Column(
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (keuFlixLogo != null) {
                        Image(bitmap = keuFlixLogo, contentDescription = "Logo KEUFLIX", modifier = Modifier.size(132.dp))
                        Spacer(Modifier.height(8.dp))
                    }
                    Text(
                        "Sua central de entretenimento",
                        color = Color.White,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Copie cada endereço abaixo e cole na categoria correspondente em Minhas Listas. Faça isso somente na primeira configuração.",
                        color = Color(0xFFBDBDBD),
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(22.dp))
                    KeuFlixListCard(
                        title = "FILMES E SÉRIES",
                        subtitle = "Copie este link e cole na categoria de filmes e séries.",
                        link = KEUFLIX_MOVIES_LIST,
                        copied = copiedLabel == "KEUFLIX • Filmes e séries",
                        onCopy = { copyLink("KEUFLIX • Filmes e séries", KEUFLIX_MOVIES_LIST) },
                    )
                    Spacer(Modifier.height(14.dp))
                    KeuFlixListCard(
                        title = "CANAIS",
                        subtitle = "Copie este link e cole na categoria de canais de TV.",
                        link = KEUFLIX_CHANNELS_LIST,
                        copied = copiedLabel == "KEUFLIX • Canais",
                        onCopy = { copyLink("KEUFLIX • Canais", KEUFLIX_CHANNELS_LIST) },
                    )
                    Spacer(Modifier.height(22.dp))
                    Button(
                        onClick = {
                            showSaimoSettings = true
                            showListGuide = false
                        },
                        modifier = Modifier.fillMaxWidth().height(54.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = KeuFlixRed, contentColor = Color.White),
                    ) { Text("CLIQUE AQUI PARA ADICIONAR A LISTA", fontWeight = FontWeight.Bold) }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Depois de adicionar as duas listas, volte ao KEUFLIX para continuar.",
                        color = Color(0xFF929292),
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(14.dp))
                    if (setupComplete) {
                        OutlinedButton(
                            onClick = { showListGuide = false },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Continuar para o KEUFLIX") }
                    }
                }
            }
            showSaimoSettings -> {
                AndroidView(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    factory = {
                        WebView(context).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.databaseEnabled = true
                            settings.loadsImagesAutomatically = true
                            settings.mediaPlaybackRequiresUserGesture = false
                            settings.javaScriptCanOpenWindowsAutomatically = true
                            settings.setSupportMultipleWindows(false)
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                            settings.cacheMode = android.webkit.WebSettings.LOAD_DEFAULT
                            android.webkit.CookieManager.getInstance().apply {
                                setAcceptCookie(true)
                                setAcceptThirdPartyCookies(this@apply, true)
                            }
                            setLayerType(View.LAYER_TYPE_HARDWARE, null)
                            webChromeClient = object : WebChromeClient() {
                                override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                                    fullScreenCallback?.onCustomViewHidden()
                                    (view.parent as? ViewGroup)?.removeView(view)
                                    fullScreenView = view
                                    fullScreenCallback = callback
                                }
                                override fun onHideCustomView() { exitFullScreen() }
                            }
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = false
                                override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                                    canGoBack = view.canGoBack()
                                }
                                override fun onPageFinished(view: WebView, url: String?) {
                                    canGoBack = view.canGoBack()
                                    pageTitle = view.title?.takeIf { it.isNotBlank() } ?: "KEUFLIX"
                                    view.evaluateJavascript(KEUFLIX_WHITE_LABEL_SCRIPT, null)
                                }
                            }
                            loadUrl(KEUFLIX_SETUP_URL)
                            webView = this
                        }
                    },
                    update = { webView = it },
                )
                Button(
                    onClick = {
                        prefs.edit().putBoolean("setup_complete", true).apply()
                        setupComplete = true
                        showSaimoSettings = false
                        showListGuide = false
                    },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp).height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = KeuFlixRed, contentColor = Color.White),
                ) { Text("JÁ CONFIGUREI — ENTRAR NO KEUFLIX", fontWeight = FontWeight.Bold) }
            }
            else -> {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = {
                        WebView(context).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.databaseEnabled = true
                            settings.loadsImagesAutomatically = true
                            settings.mediaPlaybackRequiresUserGesture = false
                            settings.javaScriptCanOpenWindowsAutomatically = true
                            settings.setSupportMultipleWindows(false)
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                            settings.cacheMode = android.webkit.WebSettings.LOAD_DEFAULT
                            android.webkit.CookieManager.getInstance().apply {
                                setAcceptCookie(true)
                                setAcceptThirdPartyCookies(this@apply, true)
                            }
                            setLayerType(View.LAYER_TYPE_HARDWARE, null)
                            webChromeClient = object : WebChromeClient() {
                                override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                                    fullScreenCallback?.onCustomViewHidden()
                                    (view.parent as? ViewGroup)?.removeView(view)
                                    fullScreenView = view
                                    fullScreenCallback = callback
                                }
                                override fun onHideCustomView() { exitFullScreen() }
                            }
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = false
                                override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                                    canGoBack = view.canGoBack()
                                }
                                override fun onPageFinished(view: WebView, url: String?) {
                                    canGoBack = view.canGoBack()
                                    pageTitle = view.title?.takeIf { it.isNotBlank() } ?: "KEUFLIX"
                                    view.evaluateJavascript(KEUFLIX_WHITE_LABEL_SCRIPT, null)
                                }
                            }
                            loadUrl(KEUFLIX_HOME_URL)
                            webView = this
                        }
                    },
                    update = { webView = it },
                )
            }
        }
    }

    if (fullScreenView != null) {
        Dialog(
            onDismissRequest = { exitFullScreen() },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) {
            val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
            DisposableEffect(dialogWindow) {
                val controller = dialogWindow?.let { WindowCompat.getInsetsController(it, it.decorView) }
                controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller?.hide(WindowInsetsCompat.Type.systemBars())
                onDispose { controller?.show(WindowInsetsCompat.Type.systemBars()) }
            }
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { FrameLayout(context) },
                    update = { container ->
                        val videoView = fullScreenView
                        if (container.childCount != 1 || container.getChildAt(0) !== videoView) {
                            container.removeAllViews()
                            (videoView?.parent as? ViewGroup)?.removeView(videoView)
                            if (videoView != null) {
                                container.addView(videoView, FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                ))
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

@Composable
private fun KeuFlixListCard(
    title: String,
    subtitle: String,
    link: String,
    copied: Boolean,
    onCopy: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = KeuFlixPanel,
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(title, color = KeuFlixRed, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black)
            Spacer(Modifier.height(6.dp))
            Text(subtitle, color = Color(0xFFDDDDDD), style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(10.dp))
            Text(link, color = Color.White, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(12.dp))
            OutlinedButton(onClick = onCopy, modifier = Modifier.fillMaxWidth()) {
                Text(if (copied) "COPIADO ✓" else "COPIAR LINK")
            }
        }
    }
}
