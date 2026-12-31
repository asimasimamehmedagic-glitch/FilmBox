package com.filmbox.balkan

import android.net.Uri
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
import androidx.compose.foundation.Image
import coil.compose.AsyncImage
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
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
    val subjects: List<String>
) {
    val poster: String get() = "https://archive.org/services/img/$identifier"
}

data class ArchiveMedia(val name: String, val url: String, val isSubtitle: Boolean)

private suspend fun archiveSearch(query: String): List<ArchiveMovie> = withContext(Dispatchers.IO) {
    val terms = query.trim().takeIf { it.isNotEmpty() }?.let {
        " AND title:\"$it\""
    } ?: ""
    val q = "mediatype:movies AND (collection:feature_films OR collection:opensource_movies)$terms"
    val encoded = URLEncoder.encode(q, "UTF-8")
    val url = URL("https://archive.org/advancedsearch.php?q=$encoded&fl[]=identifier&fl[]=title&fl[]=year&fl[]=description&fl[]=subject&rows=60&page=1&sort[]=downloads+desc&output=json")
    val connection = (url.openConnection() as HttpURLConnection).apply {
        connectTimeout = 15000
        readTimeout = 20000
        setRequestProperty("User-Agent", "FilmBoxBalkan/1.0")
    }
    try {
        val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        val docs = json.getJSONObject("response").getJSONArray("docs")
        buildList {
            for (i in 0 until docs.length()) {
                val item = docs.optJSONObject(i) ?: continue
                val id = item.optString("identifier")
                if (id.isBlank()) continue
                val subjectValue = item.opt("subject")
                val subjects = when (subjectValue) {
                    is org.json.JSONArray -> (0 until subjectValue.length()).map { subjectValue.optString(it) }
                    is String -> listOf(subjectValue)
                    else -> emptyList()
                }
                add(
                    ArchiveMovie(
                        identifier = id,
                        title = item.optString("title", id).ifBlank { id },
                        year = item.optString("year", "").take(4),
                        description = item.optString("description", "").replace(Regex("<[^>]*>"), " ").take(420),
                        subjects = subjects
                    )
                )
            }
        }
    } finally {
        connection.disconnect()
    }
}

private suspend fun archiveMedia(identifier: String): List<ArchiveMedia> = withContext(Dispatchers.IO) {
    val url = URL("https://archive.org/metadata/$identifier")
    val connection = (url.openConnection() as HttpURLConnection).apply {
        connectTimeout = 15000
        readTimeout = 20000
    }
    try {
        val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        val files = json.optJSONArray("files") ?: return@withContext emptyList()
        val media = mutableListOf<ArchiveMedia>()
        for (i in 0 until files.length()) {
            val file = files.optJSONObject(i) ?: continue
            val name = file.optString("name")
            val lower = name.lowercase()
            val isSubtitle = lower.endsWith(".srt") || lower.endsWith(".vtt")
            val isVideo = lower.endsWith(".mp4") || lower.endsWith(".m4v") || lower.endsWith(".webm")
            if (!isSubtitle && !isVideo) continue
            val encodedName = URLEncoder.encode(name, "UTF-8").replace("+", "%20")
            media.add(
                ArchiveMedia(
                    name = name,
                    url = "https://archive.org/download/$identifier/$encodedName",
                    isSubtitle = isSubtitle
                )
            )
        }
        media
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
    var media by remember { mutableStateOf<List<ArchiveMedia>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var detailLoading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var playerUrl by remember { mutableStateOf<String?>(null) }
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
                playerUrl != null -> {
                    PlayerScreen(
                        videoUrl = playerUrl!!,
                        subtitle = media.firstOrNull { it.isSubtitle },
                        title = selectedMovie?.title ?: "FilmBox",
                        onBack = { playerUrl = null }
                    )
                }
                selectedMovie != null -> {
                    MovieDetail(
                        movie = selectedMovie!!,
                        media = media,
                        loading = detailLoading,
                        onBack = { selectedMovie = null; media = emptyList() },
                        onPlay = { video -> playerUrl = video.url }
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
                                Text("Tvoj svijet\\nfilmova.", color = Color.White, fontSize = 34.sp, lineHeight = 39.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(8.dp))
                                Text("Filmovi dostupni za gledanje na jednom mjestu.", color = Color.LightGray, fontSize = 14.sp)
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
                                    try { media = archiveMedia(movie.identifier) }
                                    catch (_: Exception) { media = emptyList() }
                                    finally { detailLoading = false }
                                }
                            }
                        }
                        item {
                            Text(
                                "Izvor kataloga: Internet Archive • Dostupnost i prava zavise od pojedinačnog naslova.",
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
            Text(movie.description.ifBlank { "Otvori detalje za dostupne video i titl datoteke." }, color = Color.LightGray, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Text("›", color = Accent, fontSize = 28.sp)
    }
}

@Composable
private fun MovieDetail(
    movie: ArchiveMovie,
    media: List<ArchiveMedia>,
    loading: Boolean,
    onBack: () -> Unit,
    onPlay: (ArchiveMedia) -> Unit
) {
    val video = media.firstOrNull { !it.isSubtitle }
    val subtitle = media.firstOrNull { it.isSubtitle }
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
        when {
            loading -> CircularProgressIndicator(color = Accent)
            video != null -> {
                Button(onClick = { onPlay(video) }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("REPRODUKUJ")
                }
                Text(
                    if (subtitle != null) "Dostupan je i titl: ${subtitle.name}" else "Za ovaj fajl nije pronađen zaseban titl.",
                    color = Color.LightGray, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp)
                )
            }
            else -> Text("Za ovaj naslov nije pronađen kompatibilan video fajl.", color = Color.LightGray)
        }
    }
}

@Composable
private fun PlayerScreen(videoUrl: String, subtitle: ArchiveMedia?, title: String, onBack: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val player = remember(videoUrl) {
        ExoPlayer.Builder(context).build().apply {
            val builder = MediaItem.Builder().setUri(Uri.parse(videoUrl))
            if (subtitle != null) {
                val mime = if (subtitle.name.lowercase().endsWith(".vtt")) MimeTypes.TEXT_VTT else MimeTypes.APPLICATION_SUBRIP
                val config = MediaItem.SubtitleConfiguration.Builder(Uri.parse(subtitle.url))
                    .setMimeType(mime).setLanguage("und").setSelectionFlags(C.SELECTION_FLAG_DEFAULT).build()
                builder.setSubtitleConfigurations(listOf(config))
            }
            setMediaItem(builder.build())
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    Column(Modifier.fillMaxSize().background(Color.Black)) {
        TextButton(onClick = onBack) {
            Icon(Icons.Default.ArrowBack, contentDescription = null, tint = Accent)
            Spacer(Modifier.width(8.dp))
            Text("Nazad", color = Accent)
        }
        Text(title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
        AndroidView(
            factory = { PlayerView(it).apply { this.player = player; useController = true } },
            update = { it.player = player },
            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f)
        )
        Text(
            "Titlovi se prikazuju ako su dostupni uz izabrani video fajl.",
            color = Color.LightGray, fontSize = 12.sp, modifier = Modifier.padding(16.dp)
        )
    }
}
