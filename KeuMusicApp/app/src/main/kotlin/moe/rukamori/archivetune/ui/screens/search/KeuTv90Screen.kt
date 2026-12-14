/*
 * KeuMusic | KeuTV90
 * Opens KeuTV90 directly in the device's default browser.
 */
package moe.rukamori.archivetune.ui.screens.search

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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController

private const val KEUTV90_URL = "https://keutv90.pages.dev/"

@Composable
fun KeuTv90Screen(navController: NavController) {
    val context = LocalContext.current
    var launchError by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(KEUTV90_URL)))
        }.onFailure {
            launchError = true
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("KeuTV90", style = MaterialTheme.typography.headlineSmall)
        Text(
            if (launchError) "Não foi possível abrir o navegador. Toque abaixo para tentar novamente."
            else "O KeuTV90 está sendo aberto no navegador.",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 8.dp, bottom = 16.dp),
        )
        OutlinedButton(onClick = {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(KEUTV90_URL)))
            }.onFailure {
                launchError = true
            }
        }) {
            Text("Abrir KeuTV90 no navegador")
        }
        OutlinedButton(onClick = { navController.navigateUp() }) {
            Text("Voltar ao KeuMusic")
        }
    }
}
