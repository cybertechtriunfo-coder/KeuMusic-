/*
 * KeuMusic | Rádio KeuMusic Top
 * Radio Browser public directory integration.
 */
package moe.rukamori.archivetune.ui.screens.radio

import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.ui.main.LocalPlayerConnection
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MediaMetadata.MEDIA_TYPE_MUSIC
import androidx.media3.common.Player
import org.json.JSONArray
import moe.rukamori.archivetune.models.MediaMetadata as KeuMediaMetadata
import java.net.HttpURLConnection
import java.net.URL
import java.text.Normalizer

private data class RadioStation(
    val id: String,
    val name: String,
    val stream: String,
    val logo: String?,
    val state: String,
    val city: String?,
    val genre: String,
    val clicks: Long,
)

private val brazilStates = listOf(
    "Todos os estados", "Acre", "Alagoas", "Amapá", "Amazonas", "Bahia", "Ceará",
    "Distrito Federal", "Espírito Santo", "Goiás", "Maranhão", "Mato Grosso",
    "Mato Grosso do Sul", "Minas Gerais", "Pará", "Paraíba", "Paraná",
    "Pernambuco", "Piauí", "Rio de Janeiro", "Rio Grande do Norte",
    "Rio Grande do Sul", "Rondônia", "Roraima", "Santa Catarina", "São Paulo",
    "Sergipe", "Tocantins"
)

private val goiasCities = listOf(
    "Todas as cidades", "Goiânia", "Aparecida de Goiânia", "Trindade", "Anápolis"
)

private fun normalizedRadioName(value: String): String =
    Normalizer.normalize(value.lowercase(), Normalizer.Form.NFD)
        .replace("\\p{Mn}+".toRegex(), "")
        .replace("[^a-z0-9 ]".toRegex(), " ")
        .replace("\\s+".toRegex(), " ")
        .trim()

private fun radioCity(name: String): String? {
    val value = normalizedRadioName(name)
    return when {
        listOf("trindade fm", "boas novas trindade", "trindade mania", "pop brasil fm", "mova fm trindade", "paulista fm", "de olho no social", "mais oeste", "metamorfose fm", "89 fm a radio rock", "89 fm radio rock").any { value.contains(it) } -> "Trindade"
        listOf("nova bethel", "planalto fm", "primavera fm", "astral mix", "celestial gospel", "cristiano neves", "rap 62", "jesus e o caminho", "nova radio progresso", "cidade polo", "garavelo", "alianca divina", "canal felicidade", "radio aparecida", "roveg").any { value.contains(it) } -> "Aparecida de Goiânia"
        listOf("105 7 fm", "105.7 fm", "96 fm", "amor fm", "gazeta anapolis", "imprensa anapolis", "radio imprensa", "mais 87 9", "manchester fm", "nova fm anapolis", "rede aleluia anapolis", "sao francisco", "voz do coracao imaculado", "cerrado mix", "kairos de anapolis", "jovem news").any { value.contains(it) } -> "Anápolis"
        listOf("interativa", "terra fm", "alpha fm", "positiva", "bandnews", "vinha fm", "jovem pan", "cbn", "bandeirantes", "sucesso fm", "executiva", "paz fm", "99 5 fm", "brahma fm", "bons ventos", "fonte fm", "difusora goiania", "rbc fm", "sara brasil", "metropolitana fm", "moov fm", "mix fm goiania", "serra dourada").any { value.contains(it) } -> "Goiânia"
        else -> null
    }
}

@Composable
fun RadioTopShortcut(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).height(100.dp),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Box(
            Modifier.fillMaxSize().background(
                Brush.linearGradient(listOf(Color(0xFF063D4B), Color(0xFF087E91), Color(0xFF172A55)))
            )
        ) {
            Box(
                Modifier.align(Alignment.TopEnd)
                    .padding(top = 10.dp, end = 12.dp)
                    .size(80.dp)
                    .clip(RoundedCornerShape(16.dp))
            ) {
                Image(
                    painter = painterResource(R.drawable.radio_keumusic_top_logo_image),
                    contentDescription = "Rádio KeuMusic Top",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
            Box(
                Modifier.fillMaxSize().background(
                    Brush.horizontalGradient(
                        listOf(Color.Black.copy(alpha = 0.38f), Color.Black.copy(alpha = 0.18f), Color.Transparent)
                    )
                )
            )
            Column(Modifier.align(Alignment.BottomStart).padding(start = 16.dp, end = 92.dp, bottom = 14.dp)) {
                Text("RÁDIO KEUMUSIC TOP", color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Emissoras do Brasil • Ao vivo", color = Color.White.copy(alpha = .9f), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun KeuTubShortcut(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).height(100.dp),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Box(
            Modifier.fillMaxSize().background(
                Brush.linearGradient(listOf(Color(0xFF3B145D), Color(0xFFB51F54), Color(0xFF25164F)))
            )
        ) {
            Box(
                Modifier.align(Alignment.TopEnd)
                    .padding(top = 10.dp, end = 12.dp)
                    .size(80.dp)
                    .clip(RoundedCornerShape(16.dp))
            ) {
                Image(
                    painter = painterResource(R.drawable.keutube_logo_image),
                    contentDescription = "KeuTube",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
            Box(
                Modifier.fillMaxSize().background(
                    Brush.horizontalGradient(
                        listOf(Color.Black.copy(alpha = 0.38f), Color.Black.copy(alpha = 0.18f), Color.Transparent)
                    )
                )
            )
            Column(Modifier.align(Alignment.BottomStart).padding(start = 16.dp, end = 92.dp, bottom = 14.dp)) {
                Text("KeuTube", color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Vídeos do YouTube • Pesquise e assista", color = Color.White.copy(alpha = .9f), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 14.sp)
            }
        }
    }
}


@Composable
fun KeuTv90Shortcut(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).height(100.dp),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Box(Modifier.fillMaxSize().background(
            Brush.linearGradient(listOf(Color(0xFF17212B), Color(0xFF38556A), Color(0xFF111827)))
        )) {
            Box(Modifier.align(Alignment.TopEnd).padding(top = 10.dp, end = 12.dp).size(80.dp).clip(RoundedCornerShape(16.dp))) {
                Image(
                    painter = painterResource(R.drawable.keutv90_logo_image),
                    contentDescription = "KeuTV90",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                )
            }
            Box(Modifier.fillMaxSize().background(
                Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.42f), Color.Black.copy(alpha = 0.16f), Color.Transparent))
            ))
            Column(Modifier.align(Alignment.BottomStart).padding(start = 16.dp, end = 92.dp, bottom = 14.dp)) {
                Text("KeuTV90", color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Canais de TV • Clássicos dos anos 90", color = Color.White.copy(alpha = .9f), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 14.sp)
            }
        }
    }
}

@Composable
private fun RadioKeuMusicTopMark(modifier: Modifier = Modifier) {
    Image(painter = painterResource(R.drawable.radio_keumusic_top_logo_image), contentDescription = "Rádio KeuMusic Top", modifier = modifier, contentScale = ContentScale.Fit)
}

@Composable
fun RadioTopScreen(navController: NavController, autoPlayFirstStation: Boolean = false, autoPlayQuery: String? = null) {
    val playerConnection = LocalPlayerConnection.current
    val player = playerConnection?.player
    val scope = rememberCoroutineScope()
    var stations by remember { mutableStateOf<List<RadioStation>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var selectedState by remember { mutableStateOf("Todos os estados") }
    var selectedCity by remember { mutableStateOf("Todas as cidades") }
    var cityMenu by remember { mutableStateOf(false) }
    var stateMenu by remember { mutableStateOf(false) }
    var popularOnly by remember { mutableStateOf(true) }
    var searchQuery by remember(autoPlayQuery) { mutableStateOf(autoPlayQuery.orEmpty()) }
    var selectedStation by remember { mutableStateOf<RadioStation?>(null) }
    var isPlaying by remember { mutableStateOf(player?.isPlaying == true) }
    var autoPlayStarted by remember { mutableStateOf(false) }

    DisposableEffect(player, stations) {
        if (player == null) return@DisposableEffect onDispose { }
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) { isPlaying = playing }
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val mediaId = mediaItem?.mediaId.orEmpty()
                selectedStation = if (mediaId.startsWith("keumusic-radio:")) {
                    val id = mediaId.removePrefix("keumusic-radio:")
                    stations.firstOrNull { it.id == id }
                } else {
                    null
                }
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    suspend fun loadStations() {
        loading = true
        error = null
        try {
            stations = withContext(Dispatchers.IO) {
                val url = URL("https://de1.api.radio-browser.info/json/stations/bycountrycodeexact/BR?limit=5000&order=clickcount&reverse=true&hidebroken=true")
                val connection = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 12000
                    readTimeout = 15000
                    setRequestProperty("User-Agent", "KeuMusic/1.0")
                }
                try {
                    val json = JSONArray(connection.inputStream.bufferedReader().use { it.readText() })
                    buildList {
                        for (i in 0 until json.length()) {
                            val item = json.optJSONObject(i) ?: continue
                            val stream = item.optString("url_resolved").ifBlank { item.optString("url") }
                            val name = item.optString("name").trim()
                            if (name.isBlank() || !(stream.startsWith("http://") || stream.startsWith("https://"))) continue
                            add(RadioStation(
                                id = item.optString("stationuuid").ifBlank { stream },
                                name = name,
                                stream = stream,
                                logo = item.optString("favicon").takeIf { it.startsWith("http") },
                                state = item.optString("state").trim(),
                                city = radioCity(name),
                                genre = item.optString("tags").split(",").firstOrNull()?.trim().orEmpty(),
                                clicks = item.optLong("clickcount"),
                            ))
                        }
                    }.distinctBy { it.id }
                } finally { connection.disconnect() }
            }
        } catch (t: Throwable) {
            error = t.message ?: "Não foi possível carregar as rádios agora."
        } finally { loading = false }
    }

    LaunchedEffect(Unit) { loadStations() }

    LaunchedEffect(player, stations) {
        val mediaId = player?.currentMediaItem?.mediaId.orEmpty()
        if (mediaId.startsWith("keumusic-radio:")) {
            val id = mediaId.removePrefix("keumusic-radio:")
            selectedStation = stations.firstOrNull { it.id == id }
        }
    }

    val filtered = remember(stations, selectedState, selectedCity, popularOnly, searchQuery) {
        stations.filter { station ->
            (selectedState == "Todos os estados" || normalizedRadioName(station.state).contains(normalizedRadioName(selectedState)) || (selectedState == "Goiás" && station.city != null)) &&
                (selectedCity == "Todas as cidades" || station.city == selectedCity) &&
                (searchQuery.isBlank() || station.name.contains(searchQuery.trim(), true))
        }.let { list ->
            if (popularOnly) list.sortedByDescending { it.clicks } else list.sortedBy { it.name.lowercase() }
        }
    }

    fun playStation(station: RadioStation) {
        val queue = filtered.map { radio ->
            val artistLabel = listOf(radio.city ?: radio.state, radio.genre)
                .filter { it.isNotBlank() }
                .joinToString(" • ")
                .ifBlank { "Rádio ao vivo" }
            MediaItem.Builder()
                .setMediaId("keumusic-radio:${radio.id}")
                .setUri(radio.stream)
                .setTag(
                    KeuMediaMetadata(
                        id = "keumusic-radio:${radio.id}",
                        title = radio.name,
                        artists = listOf(KeuMediaMetadata.Artist(id = null, name = artistLabel)),
                        duration = 0,
                        thumbnailUrl = radio.logo,
                    ),
                )
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(radio.name)
                        .setSubtitle(artistLabel)
                        .setArtist(artistLabel)
                        .setArtworkUri(radio.logo?.let(Uri::parse))
                        .setIsPlayable(true)
                        .setMediaType(MEDIA_TYPE_MUSIC)
                        .build(),
                )
                .build()
        }
        val index = filtered.indexOfFirst { it.id == station.id }.coerceAtLeast(0)
        playerConnection?.startRadioPlayback(queue, index)
        selectedStation = station
        isPlaying = true
    }

    LaunchedEffect(autoPlayFirstStation, loading, filtered) {
        if (autoPlayFirstStation && !loading && !autoPlayStarted && filtered.isNotEmpty()) {
            autoPlayStarted = true
            playStation(filtered.first())
        }
    }

        Column(
            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 14.dp),
            ) {
                OutlinedButton(onClick = { navController.navigateUp() }) { Text("Voltar") }
                Text("Rádio KeuMusic Top", Modifier.weight(1f).padding(start = 12.dp),
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            selectedStation?.let { station ->
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "${if (isPlaying) "TOCANDO AGORA" else "PAUSADA"} • ${station.name}",
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (playerConnection?.canRestoreMusicPlaybackFromRadio() == true) {
                            OutlinedButton(onClick = {
                                playerConnection.restoreMusicPlaybackFromRadio()
                                selectedStation = null
                            }) { Text("Voltar à música") }
                        }
                    }
                }
            }
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                leadingIcon = { Text("⌕", fontSize = 24.sp, color = MaterialTheme.colorScheme.primary) },
                placeholder = { Text("Pesquisar rádio pelo nome") },
                shape = RoundedCornerShape(18.dp),
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    OutlinedButton(onClick = { stateMenu = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(selectedState, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    DropdownMenu(expanded = stateMenu, onDismissRequest = { stateMenu = false }) {
                        brazilStates.forEach { state ->
                            DropdownMenuItem(text = { Text(state) }, onClick = { selectedState = state; selectedCity = "Todas as cidades"; stateMenu = false })
                        }
                    }
                }
                Button(onClick = { popularOnly = true }) { Text("Mais ouvidas") }
                OutlinedButton(onClick = { popularOnly = false }) { Text("Todas") }
            }
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = { cityMenu = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Cidade: $selectedCity", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                DropdownMenu(expanded = cityMenu, onDismissRequest = { cityMenu = false }) {
                    goiasCities.forEach { city ->
                        DropdownMenuItem(text = { Text(city) }, onClick = {
                            selectedCity = city
                            selectedState = if (city == "Todas as cidades") "Todos os estados" else "Goiás"
                            cityMenu = false
                        })
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            when {
                loading -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                error != null -> Column(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
                    Button(onClick = { scope.launch { loadStations() } }) { Text("Tentar novamente") }
                }
                filtered.isEmpty() -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Text(if (searchQuery.isBlank()) "Nenhuma emissora encontrada para este estado." else "Nenhuma rádio encontrada com esse nome.")
                }
                else -> LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(filtered, key = { it.id }) { station ->
                        Card(
                            modifier = Modifier.fillMaxWidth().clickable { playStation(station) },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            shape = RoundedCornerShape(22.dp),
                        ) {
                            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (!station.logo.isNullOrBlank()) {
                                    AsyncImage(
                                        model = station.logo,
                                        contentDescription = "Logo de ${station.name}",
                                        modifier = Modifier.size(54.dp).clip(RoundedCornerShape(13.dp)),
                                    )
                                } else {
                                    Box(
                                        Modifier.size(54.dp).clip(RoundedCornerShape(13.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant),
                                        contentAlignment = Alignment.Center,
                                    ) { RadioKeuMusicTopMark(modifier = Modifier.size(54.dp)) }
                                }
                                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                    Text(station.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(listOf(station.city ?: station.state, station.genre).filter { it.isNotBlank() }.joinToString(" • ").ifBlank { "Brasil" },
                                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                }
                                Text("AO VIVO", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
}
