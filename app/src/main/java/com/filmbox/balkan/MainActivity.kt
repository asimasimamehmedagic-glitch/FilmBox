package com.filmbox.balkan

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
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Ink = Color(0xFF090B12)
private val Panel = Color(0xFF171B27)
private val Accent = Color(0xFFE8B44A)

data class Movie(
    val title: String,
    val year: Int,
    val genre: String,
    val description: String
)

private val sampleMovies = listOf(
    Movie("The Last Horizon", 2025, "SF", "A crew discovers a signal beyond the edge of known space."),
    Movie("Crna rijeka", 2024, "Triler", "Misterija u malom gradu otkriva davno skrivenu tajnu."),
    Movie("The Silent Code", 2023, "Akcija", "A former agent is pulled into one final mission."),
    Movie("Ljeto bez kraja", 2022, "Drama", "Two strangers meet during an unforgettable summer."),
    Movie("Shadow Protocol", 2025, "Akcija", "A race against time begins after a global security breach.")
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { FilmBoxApp() }
    }
}

@Composable
fun FilmBoxApp() {
    var query by remember { mutableStateOf("") }
    var selectedGenre by remember { mutableStateOf("Sve") }
    var selectedMovie by remember { mutableStateOf<Movie?>(null) }
    val genres = listOf("Sve", "Akcija", "Drama", "Triler", "SF")
    val filtered = sampleMovies.filter {
        (selectedGenre == "Sve" || it.genre == selectedGenre) &&
            it.title.contains(query, ignoreCase = true)
    }

    MaterialTheme(colorScheme = darkColorScheme(
        background = Ink,
        surface = Panel,
        primary = Accent,
        onPrimary = Ink
    )) {
        Surface(modifier = Modifier.fillMaxSize(), color = Ink) {
            if (selectedMovie == null) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 28.dp)
                ) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Brush.verticalGradient(listOf(Color(0xFF252B3B), Ink)))
                                .padding(start = 22.dp, end = 22.dp, top = 52.dp, bottom = 26.dp)
                        ) {
                            Text("FILMBOX", color = Accent, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 4.sp)
                            Spacer(Modifier.height(10.dp))
                            Text("Tvoj svijet\nfilmova.", color = Color.White, fontSize = 34.sp, lineHeight = 39.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(8.dp))
                            Text("Filmovi i serije na jednom mjestu.", color = Color.LightGray, fontSize = 14.sp)
                        }
                    }
                    item {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp),
                            placeholder = { Text("Pretraži filmove...") },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Pretraga") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Accent,
                                unfocusedBorderColor = Color(0xFF343A49),
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White
                            )
                        )
                    }
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            genres.forEach { genre ->
                                FilterChip(
                                    selected = selectedGenre == genre,
                                    onClick = { selectedGenre = genre },
                                    label = { Text(genre) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = Accent,
                                        selectedLabelColor = Ink,
                                        labelColor = Color.LightGray
                                    )
                                )
                            }
                        }
                    }
                    item {
                        Text(
                            "Izdvojeni naslovi",
                            color = Color.White,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(start = 20.dp, top = 18.dp, bottom = 10.dp)
                        )
                    }
                    items(filtered) { movie ->
                        MovieRow(movie = movie, onClick = { selectedMovie = movie })
                    }
                    if (filtered.isEmpty()) {
                        item {
                            Text("Nema rezultata za ovu pretragu.", color = Color.LightGray, modifier = Modifier.padding(22.dp))
                        }
                    }
                    item {
                        Text(
                            "FilmBox Balkan • Početna verzija",
                            color = Color.Gray,
                            fontSize = 11.sp,
                            modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
            } else {
                val movie = selectedMovie!!
                Column(modifier = Modifier.fillMaxSize().padding(22.dp)) {
                    TextButton(onClick = { selectedMovie = null }) { Text("← Nazad na katalog", color = Accent) }
                    Spacer(Modifier.height(30.dp))
                    Box(
                        modifier = Modifier.fillMaxWidth().height(230.dp)
                            .background(Brush.linearGradient(listOf(Color(0xFF38445C), Color(0xFF151A27))), RoundedCornerShape(20.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("FILMBOX", color = Accent, fontSize = 22.sp, fontWeight = FontWeight.Black, letterSpacing = 5.sp)
                    }
                    Spacer(Modifier.height(22.dp))
                    Text(movie.title, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                    Text("${movie.year}  •  ${movie.genre}", color = Accent, modifier = Modifier.padding(top = 8.dp))
                    Spacer(Modifier.height(16.dp))
                    Text(movie.description, color = Color.LightGray, fontSize = 16.sp, lineHeight = 24.sp)
                    Spacer(Modifier.height(26.dp))
                    Button(onClick = { }, enabled = false, modifier = Modifier.fillMaxWidth()) {
                        Text("REPRODUKCIJA — USKORO")
                    }
                }
            }
        }
    }
}

@Composable
private fun MovieRow(movie: Movie, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 6.dp)
            .background(Panel, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(width = 76.dp, height = 96.dp)
                .background(Brush.linearGradient(listOf(Color(0xFF39445B), Color(0xFF202635))), RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text("FB", color = Accent, fontWeight = FontWeight.Black, fontSize = 22.sp)
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(movie.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Spacer(Modifier.height(5.dp))
            Text("${movie.year}  •  ${movie.genre}", color = Accent, fontSize = 12.sp)
            Spacer(Modifier.height(7.dp))
            Text(movie.description, color = Color.LightGray, fontSize = 12.sp, maxLines = 2)
        }
        Text("›", color = Accent, fontSize = 28.sp)
    }
}
