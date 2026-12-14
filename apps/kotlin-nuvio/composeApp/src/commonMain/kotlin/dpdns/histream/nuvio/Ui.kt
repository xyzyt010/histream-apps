package dpdns.histream.nuvio

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private object ImageCache {
    val map = mutableMapOf<String, ImageBitmap?>()
}

@Composable
fun AsyncImage(url: String?, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Crop) {
    var bmp by remember(url) { mutableStateOf(ImageCache.map[url]) }
    LaunchedEffect(url) {
        if (url != null && bmp == null) {
            val decoded = withContext(Dispatchers.Default) {
                runCatching {
                    val resp = httpRequest("GET", url)
                    if (resp.status in 200..299) decodeImage(resp.body) else null
                }.getOrNull()
            }
            ImageCache.map[url] = decoded
            bmp = decoded
        }
    }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant)) {
        bmp?.let { Image(it, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = contentScale) }
    }
}

@Composable
fun PosterCard(
    item: MediaItem,
    onOpen: (MediaItem) -> Unit,
    onPlay: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 132.dp,
) {
    var hovered by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier.then(if (width >= 500.dp) Modifier.fillMaxWidth() else Modifier.width(width))
            .hoverable(interaction, enabled = true)
            .clickable(interactionSource = interaction, indication = null) { onOpen(item) },
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(PosterShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            AsyncImage(imgUrl(item.posterPath, "w500"), Modifier.fillMaxSize())
            item.rating?.let { r ->
                Surface(
                    shape = RoundedCornerShape(6.dp), color = Color.Black.copy(alpha = 0.72f),
                    modifier = Modifier.padding(8.dp).align(Alignment.TopStart),
                ) {
                    Row(Modifier.padding(start = 4.dp, end = 7.dp, top = 3.dp, bottom = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        PlatformRatingIcon("tmdb", 15.dp)
                        Spacer(Modifier.width(4.dp))
                        Text("${(r * 10).toInt()}%", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            if (hovered) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)).clickable { onPlay(item) }, contentAlignment = Alignment.Center) {
                    Surface(shape = CircleShape, color = Color.White.copy(alpha = 0.92f), modifier = Modifier.size(52.dp)) {
                        Box(contentAlignment = Alignment.Center) { Text("▶", color = Color.Black, fontSize = 20.sp) }
                    }
                }
            }
            // progress (continue watching)
            if (item.duration != null && item.duration!! > 0 && item.progress != null) {
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(4.dp).background(Color.White.copy(alpha = 0.25f))) {
                    val pct = (item.progress!! / item.duration!!).toFloat().coerceIn(0f, 1f)
                    Box(Modifier.fillMaxHeight().fillMaxWidth(pct).background(Color.White))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(item.title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 16.sp)
        if (item.year.isNotEmpty() || item.season != null) {
            Text(
                buildString {
                    append(item.year)
                    if (item.season != null) append(if (isNotEmpty()) " · " else "").append("S${item.season} E${item.episode ?: 1}")
                },
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    LaunchedEffect(interaction) {
        interaction.interactions.collect { hovered = it is androidx.compose.foundation.interaction.HoverInteraction.Enter || (it !is androidx.compose.foundation.interaction.HoverInteraction.Exit && hovered) }
    }
}

@Composable
fun SectionRow(
    title: String, source: String, items: List<MediaItem>,
    onOpen: (MediaItem) -> Unit, onPlay: (MediaItem) -> Unit,
) {
    if (items.isEmpty()) return
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            if (source.isNotEmpty()) {
                Spacer(Modifier.width(10.dp))
                Text(source.uppercase(), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary.copy(alpha = 0.75f), letterSpacing = 1.2.sp)
            }
        }
        androidx.compose.foundation.lazy.LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(items) { item -> PosterCard(item, onOpen, onPlay) }
        }
    }
}

@Composable
fun RatingChip(r: RatingScore) {
    val borderColor = when {
        r.score == null -> MaterialTheme.colorScheme.outline
        r.score >= 75 -> Color(0xFF6DBB00)
        r.score >= 50 -> Color(0xFFF5A623)
        else -> Color(0xFFE63946)
    }
    val inner: @Composable () -> Unit = {
        Row(
            Modifier
                .clip(RoundedCornerShape(9.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(horizontal = 4.dp, vertical = 0.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(3.dp).height(26.dp).clip(RoundedCornerShape(2.dp)).background(borderColor))
            Spacer(Modifier.width(8.dp))
            if (r.icon != null) {
                PlatformRatingIcon(r.icon, 20.dp)
            } else {
                Box(Modifier.size(20.dp).clip(RoundedCornerShape(5.dp)).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                    Text(r.label.take(1), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimary)
                }
            }
            Spacer(Modifier.width(8.dp))
            Text(r.label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(6.dp))
            Text(r.display, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            if (r.votes.isNotEmpty()) {
                Spacer(Modifier.width(5.dp))
                Text("${r.votes} votes", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(8.dp))
        }
    }
    if (r.url != null) {
        Box(Modifier.clickable { openExternal(r.url) }) { inner() }
    } else inner()
}

/** MDBList ratings row for the detail screen (one aggregator call, official icons). */
@Composable
fun RatingsPanel(backend: String, http: CookieHttp, store: KeyValueStore, mediaType: String, tmdbId: Int, imdbId: String?, tmdbRating: Double?) {
    var ratings by remember(mediaType, tmdbId) { mutableStateOf<List<RatingScore>?>(null) }
    var error by remember(mediaType, tmdbId) { mutableStateOf<String?>(null) }
    val hasKey = !store.get("mdblist_key").isNullOrBlank()
    LaunchedEffect(mediaType, tmdbId, imdbId, hasKey) {
        if (!hasKey) return@LaunchedEffect
        try {
            ratings = fetchRatings(backend, http, store, mediaType, tmdbId, imdbId)
        } catch (e: Exception) {
            error = e.message
        }
    }
    Column(Modifier.padding(top = 10.dp)) {
        if (ratings != null && ratings!!.isNotEmpty()) {
            androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ratings!!) { r -> RatingChip(r) }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Ratings via MDBList — tap any score to open it at the source.",
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.clickable { openExternal("https://mdblist.com") },
            )
        } else {
            // Fallback: TMDB + IMDb chips with icons (no key needed).
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (tmdbRating != null) {
                    RatingChip(RatingScore("tmdb", "TMDB", "tmdb", "${(tmdbRating * 10).toInt()}%", tmdbRating * 10, "", "https://www.themoviedb.org/${if (mediaType == "tv") "tv" else "movie"}/$tmdbId"))
                }
                if (!imdbId.isNullOrEmpty()) {
                    RatingChip(RatingScore("imdb", "IMDb", "imdb", imdbId ?: "", null, "", "https://www.imdb.com/title/$imdbId"))
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                (if (error != null) "$error Add a free MDBList key in Profile to also show Rotten Tomatoes, Metacritic, Letterboxd, Trakt & RogerEbert.com scores."
                 else "Add a free MDBList key in Profile to also show Rotten Tomatoes, Metacritic, Letterboxd, Trakt & RogerEbert.com scores."),
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun PlayPill(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Button(
        onClick = onClick, modifier = modifier.height(52.dp),
        shape = PillShape,
        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
        contentPadding = PaddingValues(horizontal = 26.dp),
    ) {
        Text("▶", fontSize = 16.sp)
        Spacer(Modifier.width(10.dp))
        Text(text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun GhostPill(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick, modifier = modifier.height(52.dp), shape = PillShape,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onBackground),
        contentPadding = PaddingValues(horizontal = 22.dp),
    ) {
        Text(text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun LoadingBox(label: String = "Loading…") {
    Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(14.dp))
            Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

fun fmtRuntime(min: Int?): String = when {
    min == null || min <= 0 -> ""
    min >= 60 -> "${min / 60}h ${min % 60}m"
    else -> "${min}m"
}

fun fmtLeft(sec: Double?): String {
    if (sec == null || sec <= 0) return ""
    val s = sec.toLong()
    return if (s > 3600) "${s / 3600}h ${(s % 3600) / 60}m left" else "${s / 60}m left"
}
