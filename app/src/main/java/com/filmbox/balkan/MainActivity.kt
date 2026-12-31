package com.filmbox.balkan

import android.net.Uri
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.DisposableEffect
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

private val Ink = Color(0xFF090B12)
private val Panel = Color(0xFF171B27)
private val Accent = Color(0xFFE8B44A)

data class ArchiveMovie(
    val identifier: String,
    val title: String,
    val year: String,
    val description: String,
    val subjects: List<String>,
    val posterUrl: String
) {
    val poster: String get() = posterUrl
}

data class WatchProvider(val name: String, val logoUrl: String, val link: String, val type: String)

private const val TMDB_API_KEY = "d4d0014ba3f81c9a8365e69cdff33d8b"

private suspend fun archiveSearch(query: String): List<ArchiveMovie> = withContext(Dispatchers.IO) {
    val endpoint = if (query.isBlank()) "movie/popular" else "search/movie"
    val params = if (query.isBlank()) "api_key=$TMDB_API_KEY&language=bs-BA&page=1" else
        "api_key=$TMDB_API_KEY&language=bs-BA&query=${URLEncoder.encode(query.trim(), "UTF-8")}&include_adult=false&page=1"
    val url = URL("https://api.themoviedb.org/3/$endpoint?$params")
    val connection = (url.openConnection() as HttpURLConnection).apply {
        connectTimeout = 15000
        readTimeout = 20000
        setRequestProperty("Accept", "application/json")
    }
    try {
        val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        val docs = json.optJSONArray("results") ?: return@withContext emptyList()
        buildList {
            for (i in 0 until docs.length()) {
                val item = docs.optJSONObject(i) ?: continue
                val id = item.optInt("id")
                if (id <= 0) continue
                val posterPath = item.optString("poster_path")
                val poster = if (posterPath.isNotBlank() && posterPath != "null")
                    "https://image.tmdb.org/t/p/w500$posterPath"
                    else "https://placehold.co/500x750/171B27/E8B44A?text=FilmBox"
                add(
                    ArchiveMovie(
                        identifier = id.toString(),
                        title = item.optString("title", "Nepoznat naslov"),
                        year = item.optString("release_date", "").take(4),
                        description = item.optString("overview", ""),
                        subjects = emptyList(),
                        posterUrl = poster
                    )
                )
            }
        }
    } finally {
        connection.disconnect()
    }
}

private suspend fun watchProviders(identifier: String): List<WatchProvider> = withContext(Dispatchers.IO) {
    val url = URL("https://api.themoviedb.org/3/movie/$identifier/watch/providers?api_key=$TMDB_API_KEY")
    val connection = (url.openConnection() as HttpURLConnection).apply {
        connectTimeout = 15000
        readTimeout = 20000
        setRequestProperty("Accept", "application/json")
    }
    try {
        val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        val country = json.optJSONObject("results")?.optJSONObject("BA")
            ?: json.optJSONObject("results")?.optJSONObject("DE")
            ?: return@withContext emptyList()
        val link = country.optString("link", "")
        val groups = listOf("flatrate" to "Pretplata", "rent" to "Iznajmljivanje", "buy" to "Kupovina")
        buildList {
            for ((key, label) in groups) {
                val entries = country.optJSONArray(key) ?: continue
                for (i in 0 until entries.length()) {
                    val item = entries.optJSONObject(i) ?: continue
                    val logo = item.optString("logo_path", "")
                    add(WatchProvider(item.optString("provider_name"), if (logo.isBlank()) "" else "https://image.tmdb.org/t/p/w185$logo", link, label))
                }
            }
        }.distinctBy { it.name }
    } finally {
        connection.disconnect()
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { FilmBoxApp() }
    }
}

@Composable
fun FilmBoxApp() {
    var query by remember { mutableStateOf("") }
    var submittedQuery by remember { mutableStateOf("") }
    var movies by remember { mutableStateOf<List<ArchiveMovie>>(emptyList()) }
    var selectedMovie by remember { mutableStateOf<ArchiveMovie?>(null) }
    var testPlayerOpen by remember { mutableStateOf(false) }
    var providers by remember { mutableStateOf<List<WatchProvider>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var detailLoading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun loadCatalog(search: String) {
        submittedQuery = search
        loading = true
        error = null
        scope.launch {
            try {
                movies = archiveSearch(search)
                if (movies.isEmpty()) error = "Nema pronađenih naslova. Pokušaj drugu pretragu."
            } catch (e: Exception) {
                error = "Katalog trenutno nije dostupan. Provjeri internet i pokušaj ponovo."
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(Unit) { loadCatalog("") }

    MaterialTheme(colorScheme = darkColorScheme(
        background = Ink, surface = Panel, primary = Accent, onPrimary = Ink
    )) {
        Surface(modifier = Modifier.fillMaxSize(), color = Ink) {
            when {
                testPlayerOpen -> {
                    TestPlayerScreen(onBack = { testPlayerOpen = false })
                }
                selectedMovie != null -> {
                    MovieDetail(
                        movie = selectedMovie!!,
                        providers = providers,
                        loading = detailLoading,
                        onBack = { selectedMovie = null; providers = emptyList() },
                        onPlay = { provider ->
                            if (provider.link.isNotBlank()) {
                                // Provider links are opened from the detail screen.
                            }
                        }
                    )
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 28.dp)
                    ) {
                        item {
                            Column(
                                modifier = Modifier.fillMaxWidth()
                                    .background(Brush.verticalGradient(listOf(Color(0xFF252B3B), Ink)))
                                    .padding(start = 22.dp, end = 22.dp, top = 52.dp, bottom = 26.dp)
                            ) {
                                Text("FILMBOX", color = Accent, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 4.sp)
                                Spacer(Modifier.height(10.dp))
                                Text("Tvoj svijet\nfilmova.", color = Color.White, fontSize = 34.sp, lineHeight = 39.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(8.dp))
                                Text("Filmovi dostupni za gledanje na jednom mjestu.", color = Color.LightGray, fontSize = 14.sp)
                                Spacer(Modifier.height(18.dp))
                                Button(onClick = { testPlayerOpen = true }) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("TESTIRAJ VIDEO PLAYER")
                                }
                            }
                        }
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = query,
                                    onValueChange = { query = it },
                                    modifier = Modifier.weight(1f),
                                    placeholder = { Text("Pretraži filmove...") },
                                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Pretraga") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = Accent, unfocusedBorderColor = Color(0xFF343A49),
                                        focusedTextColor = Color.White, unfocusedTextColor = Color.White
                                    )
                                )
                                Spacer(Modifier.width(8.dp))
                                IconButton(onClick = { loadCatalog(query) }) {
                                    Icon(Icons.Default.Search, contentDescription = "Pokreni pretragu", tint = Accent)
                                }
                            }
                        }
                        item {
                            Text(
                                if (submittedQuery.isBlank()) "Katalog filmova" else "Rezultati pretrage",
                                color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(start = 20.dp, top = 14.dp, bottom = 10.dp)
                            )
                        }
                        if (loading) {
                            item { Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Accent) } }
                        }
                        if (error != null) {
                            item {
                                Column(Modifier.fillMaxWidth().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(error!!, color = Color.LightGray)
                                    Spacer(Modifier.height(12.dp))
                                    Button(onClick = { loadCatalog(query) }) { Text("Pokušaj ponovo") }
                                }
                            }
                        }
                        items(movies, key = { it.identifier }) { movie ->
                            MovieRow(movie) {
                                selectedMovie = movie
                                detailLoading = true
                                scope.launch {
                                    try { providers = watchProviders(movie.identifier) }
                                    catch (_: Exception) { providers = emptyList() }
                                    finally { detailLoading = false }
                                }
                            }
                        }
                        item {
                            Text(
                                "Katalog i filmski podaci: TMDB. FilmBox Balkan nije povezan s TMDB-om.",
                                color = Color.Gray, fontSize = 10.sp,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MovieRow(movie: ArchiveMovie, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp)
            .background(Panel, RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AsyncImage(
            model = movie.poster, contentDescription = "Poster: ${movie.title}",
            modifier = Modifier.size(width = 76.dp, height = 104.dp),
            contentScale = androidx.compose.ui.layout.ContentScale.Crop
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(movie.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(5.dp))
            Text(listOf(movie.year, movie.subjects.firstOrNull()).filterNotNull().filter { it.isNotBlank() }.joinToString(" • "), color = Accent, fontSize = 12.sp)
            Spacer(Modifier.height(7.dp))
            Text(movie.description.ifBlank { "Otvori detalje i provjeri gdje je film dostupan za gledanje." }, color = Color.LightGray, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Text("›", color = Accent, fontSize = 28.sp)
    }
}

@Composable
private fun MovieDetail(
    movie: ArchiveMovie,
    providers: List<WatchProvider>,
    loading: Boolean,
    onBack: () -> Unit,
    onPlay: (WatchProvider) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    Column(Modifier.fillMaxSize().padding(22.dp)) {
        TextButton(onClick = onBack) { Text("← Nazad na katalog", color = Accent) }
        Spacer(Modifier.height(18.dp))
        AsyncImage(
            model = movie.poster, contentDescription = "Poster: ${movie.title}",
            modifier = Modifier.fillMaxWidth().height(300.dp).background(Panel, RoundedCornerShape(20.dp)),
            contentScale = androidx.compose.ui.layout.ContentScale.Fit
        )
        Spacer(Modifier.height(22.dp))
        Text(movie.title, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Text(movie.year, color = Accent, modifier = Modifier.padding(top = 8.dp))
        Spacer(Modifier.height(16.dp))
        Text(movie.description.ifBlank { "Opis nije dostupan." }, color = Color.LightGray, fontSize = 16.sp, lineHeight = 24.sp)
        Spacer(Modifier.height(20.dp))
        Text("Gdje gledati", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        when {
            loading -> CircularProgressIndicator(color = Accent)
            providers.isNotEmpty() -> {
                providers.forEach { provider ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 5.dp).background(Panel, RoundedCornerShape(12.dp))
                            .clickable {
                                if (provider.link.isNotBlank()) {
                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(provider.link))) }
                                }
                            }.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (provider.logoUrl.isNotBlank()) AsyncImage(
                            model = provider.logoUrl, contentDescription = provider.name,
                            modifier = Modifier.size(42.dp), contentScale = androidx.compose.ui.layout.ContentScale.Fit
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(provider.name, color = Color.White, fontWeight = FontWeight.Bold)
                            Text(provider.type, color = Accent, fontSize = 12.sp)
                        }
                    }
                }
                Text("Dostupnost i ponude zavise od države i mogu se promijeniti.", color = Color.Gray, fontSize = 11.sp)
            }
            else -> Text(
                "Trenutno nema potvrđenog streaming izvora za ovaj naslov u podržanim regijama. FilmBox neće pokretati lažni video.",
                color = Color.LightGray, fontSize = 14.sp, lineHeight = 21.sp
            )
        }
    }
}


@Composable
private fun TestPlayerScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(
                MediaItem.fromUri(
                    "https://storage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4"
                )
            )
            prepare()
            playWhenReady = false
        }
    }

    DisposableEffect(player) {
        onDispose { player.release() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Ink)
            .padding(18.dp)
    ) {
        TextButton(onClick = onBack) {
            Text("← Nazad", color = Accent)
        }
        Spacer(Modifier.height(12.dp))
        Text(
            "TEST VIDEO PLAYERA",
            color = Color.White,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Javni testni video Big Buck Bunny. Ovo služi samo za provjeru reprodukcije, kontrola i kompatibilnosti playera.",
            color = Color.LightGray,
            fontSize = 13.sp,
            lineHeight = 19.sp
        )
        Spacer(Modifier.height(18.dp))
        AndroidView(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(Color.Black),
            factory = { viewContext ->
                PlayerView(viewContext).apply {
                    this.player = player
                    useController = true
                    controllerAutoShow = true
                }
            },
            update = { it.player = player }
        )
        Spacer(Modifier.height(12.dp))
        Text(
            "Ako se video pokrene i možeš ga pauzirati/premotavati, osnovni player radi. To još nije povezivanje kataloga s izvorima filmova.",
            color = Color.Gray,
            fontSize = 12.sp,
            lineHeight = 18.sp
        )
    }
}
