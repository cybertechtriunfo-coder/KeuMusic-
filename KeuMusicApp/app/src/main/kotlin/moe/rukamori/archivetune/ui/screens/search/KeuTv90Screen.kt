/*
 * KeuMusic | KeuTV90
 * Opens KeuTV90 in the device's external browser.
 */
package moe.rukamori.archivetune.ui.screens.search

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController

private const val KEUTV90_URL = "https://keutv90.pages.dev/"

@Composable
fun KeuTv90Screen(navController: NavController) {
    val context = LocalContext.current

    fun openKeuTv90() {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(KEUTV90_URL)).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
        }
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            // Keep the screen available so the user can retry if no browser is installed.
        }
    }

    // Opening the KeuTV90 tab launches the site in the phone's browser.
    LaunchedEffect(Unit) {
        openKeuTv90()
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("KeuTV90 foi aberto no navegador.", style = MaterialTheme.typography.titleMedium)
        Text(
            "Se o navegador não abriu automaticamente, toque abaixo para tentar novamente.",
            modifier = Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.bodyMedium,
        )
        OutlinedButton(
            onClick = { openKeuTv90() },
            modifier = Modifier.padding(top = 16.dp),
        ) {
            Text("Abrir KeuTV90")
        }
    }
}
