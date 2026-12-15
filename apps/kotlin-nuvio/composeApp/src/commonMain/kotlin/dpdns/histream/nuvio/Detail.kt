package dpdns.histream.nuvio

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll

@Composable
fun DetailScreen(
    api: HistreamApi,
    type: String,
    id: Int,
    inWatchlist: Boolean,
    onBack: () -> Unit,
    onOpenItem: (MediaItem) -> Unit,
    onOpenPerson: (Int) -> Unit,
    onOpenGenre: (String, Int, String) -> Unit,
    onPlay: (MediaItem, Int, Int, Boolean) -> Unit,
    onToggleWatchlist: (MediaItem) -> Unit,
    onScrolled: (Boolean) -> Unit = {},
) {
    var detail by remember(type, id) { mutableStateOf<DetailInfo?>(null) }
    var error by remember(type, id) { mutableStateOf<String?>(null) }
    var episodes by remember(type, id) { mutableStateOf<List<Episode>>(emptyList()) }
    var selectedSeason by remember(type, id) { mutableIntStateOf(1) }
    var collectionParts by remember(type, id) { mutableStateOf<List<MediaItem>>(emptyList()) }
    var overviewExpanded by remember(type, id) { mutableStateOf(false) }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    ReportDockScrollList(listState, onScrolled)

    LaunchedEffect(type, id) {
        try {
            val d = api.detail(type, id)
            detail = d
            if (d.seasons.isNotEmpty()) selectedSeason = d.seasons.first()
            val jobs = mutableListOf<kotlinx.coroutines.Deferred<Unit>>()
            // episodes + collection load alongside detail
        } catch (e: Exception) {
            error = e.message
        }
    }
    val d = detail
    LaunchedEffect(d?.id, selectedSeason) {
        if (d != null && d.mediaType == "tv" && d.seasons.isNotEmpty()) {
            episodes = runCatching { api.season(d.id, selectedSeason) }.getOrDefault(emptyList())
        }
    }
    LaunchedEffect(d?.collectionId) {
        val cid = d?.collectionId ?: return@LaunchedEffect
        collectionParts = runCatching { api.collection(cid) }.getOrDefault(emptyList())
    }

    if (error != null && d == null) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            BackRow("Details", onBack)
            EmptyState("Couldn’t load this title", error ?: "Unknown error")
        }
        return
    }
    if (d == null) {
        Column(Modifier.fillMaxSize()) {
            BackRow("Details", onBack)
            LoadingBox("Loading details…")
        }
        return
    }

    val item = MediaItem(d.id, d.mediaType, d.title, d.posterPath, d.backdropPath, d.year, d.voteAverage, d.overview)
    val firstSeason = d.seasons.firstOrNull() ?: 1

    LazyColumn(Modifier.fillMaxSize(), state = listState) {
        item {
            // ---- Hero: tall backdrop, centred TMDB logo, genres line (Nuvio detail hero) ----
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val heroH = if (maxWidth > 840.dp) 380.dp else (maxWidth * 1.33f).coerceIn(420.dp, 760.dp)
                Box(Modifier.fillMaxWidth().height(heroH)) {
                    AsyncImage(imgUrl(d.backdropPath ?: d.posterPath, "w1280"), Modifier.fillMaxSize(), ContentScale.Crop)
                    Box(
                        Modifier.fillMaxSize().background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color(0xFF0D0D0D).copy(alpha = 0.14f), Color(0xFF0D0D0D).copy(alpha = 0.62f), MaterialTheme.colorScheme.background),
                                startY = 0f, endY = Float.POSITIVE_INFINITY,
                            )
                        )
                    )
                    // back button
                    Surface(
                        shape = CircleShape, color = Color.Black.copy(alpha = 0.45f),
                        modifier = Modifier.align(Alignment.TopStart).padding(start = 12.dp, top = 12.dp).size(40.dp).clickable { onBack() },
                    ) {
                        Box(contentAlignment = Alignment.Center) { BackChevron(Color.White) }
                    }
                    Column(
                        Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 24.dp, vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        LogoArtwork(d.logoPath, d.title, Modifier.widthIn(max = 560.dp).fillMaxWidth(0.62f), height = 80.dp)
                        if (d.genres.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                d.genres.take(3).joinToString("  |  ") { it.name },
                                fontSize = 14.sp, color = Color.White.copy(alpha = 0.85f), maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        item {
            // ---- Actions: full-width inverted Play pill + circular secondary actions ----
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PlayPill(if (d.mediaType == "tv") "Play S$firstSeason E1" else "Play", Modifier.weight(1f)) {
                    onPlay(item, firstSeason, 1, d.isAnime)
                }
                CircleAction(if (inWatchlist) "✓" else "+", inWatchlist) { onToggleWatchlist(item) }
                if (!d.trailerKey.isNullOrBlank()) {
                    CircleAction("▶", false) { openExternal("https://www.youtube.com/watch?v=${d.trailerKey}") }
                }
            }
        }

        item {
            // ---- Overview meta ----
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                FlowRowMeta(d)
                if (d.tagline.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text("“${d.tagline}”", fontSize = 14.sp, fontStyle = FontStyle.Italic, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (d.overview.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        d.overview, fontSize = 14.sp, lineHeight = 20.sp,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.92f),
                        maxLines = if (overviewExpanded) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable { overviewExpanded = !overviewExpanded },
                    )
                    if (!overviewExpanded) {
                        Text("Read more", fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.clickable { overviewExpanded = true }.padding(top = 4.dp))
                    }
                }
                if (d.genres.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(d.genres) { g -> GenreChip(g.name) { onOpenGenre(d.mediaType, g.id, g.name) } }
                    }
                }
                val directorLine = when {
                    d.director.isNotBlank() -> "Director" to d.director
                    d.creators.isNotEmpty() -> "Created by" to d.creators.joinToString(", ")
                    else -> null
                }
                if (directorLine != null) {
                    Spacer(Modifier.height(14.dp))
                    Row {
                        Text(directorLine.first, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(110.dp))
                        Text(directorLine.second, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        if (d.mediaType == "tv" && d.seasons.isNotEmpty()) {
            item {
                SectionHeader("Episodes")
                if (d.seasons.size > 1) {
                    LazyRow(
                        Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(d.seasons) { s ->
                            val sel = s == selectedSeason
                            Surface(
                                shape = PillShape,
                                color = if (sel) Color(0xFFF5F7F8) else MaterialTheme.colorScheme.surface,
                                modifier = Modifier.clickable { selectedSeason = s },
                            ) {
                                Text("Season $s", Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                                    fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                                    color = if (sel) Color.Black else MaterialTheme.colorScheme.onBackground)
                            }
                        }
                    }
                }
            }
            if (episodes.isEmpty()) {
                item { LoadingBox("Loading episodes…") }
            } else {
                items(episodes, key = { it.number }) { ep ->
                    EpisodeRow(ep) { onPlay(item, selectedSeason, ep.number, d.isAnime) }
                }
            }
        }

        if (d.cast.isNotEmpty()) {
            item { SectionHeader("Cast") }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    items(d.cast) { c -> CastCard(c, onOpen = { onOpenPerson(c.id) }) }
                }
            }
        }

        if (collectionParts.isNotEmpty()) {
            item {
                SectionRow(
                    title = d.collectionName.ifBlank { "Collection" },
                    items = collectionParts.filter { it.id != d.id },
                    onOpen = onOpenItem,
                    onPlay = { onPlay(it, 1, 1, false) },
                )
            }
        }

        if (d.similar.isNotEmpty()) {
            item {
                SectionRow(
                    title = "More Like This",
                    items = d.similar,
                    onOpen = onOpenItem,
                    onPlay = { onPlay(it, it.season ?: 1, it.episode ?: 1, false) },
                )
            }
        }

        item {
            // ---- Details facts ----
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                SectionHeader("Details")
                val facts = mutableListOf<Pair<String, String>>()
                if (d.mediaType == "tv") {
                    if (d.numberOfSeasons > 0) facts += "Seasons" to d.numberOfSeasons.toString()
                    if (d.numberOfEpisodes > 0) facts += "Episodes" to d.numberOfEpisodes.toString()
                }
                if (d.runtime != null && d.runtime > 0 && d.mediaType == "movie") facts += "Runtime" to fmtRuntime(d.runtime)
                if (d.originalLanguage.isNotBlank()) facts += "Original language" to d.originalLanguage.uppercase()
                if (d.originCountry.isNotEmpty()) facts += "Origin" to d.originCountry.joinToString(", ")
                if (d.spokenLanguages.isNotEmpty()) facts += "Spoken languages" to d.spokenLanguages.joinToString(", ")
                if (!d.imdbId.isNullOrBlank()) facts += "IMDb" to d.imdbId!!
                facts.forEach { (k, v) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp)) {
                        Text(k, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(170.dp))
                        Text(v, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    }
                }
                Spacer(Modifier.height(120.dp))
            }
        }
    }
}

@Composable
private fun FlowRowMeta(d: DetailInfo) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (d.year.isNotBlank()) MetaText(d.year)
        if (d.mediaType == "tv") {
            val dur = when {
                d.numberOfSeasons > 0 -> "${d.numberOfSeasons} Season${if (d.numberOfSeasons == 1) "" else "s"}"
                d.runtime != null && d.runtime > 0 -> fmtRuntime(d.runtime)
                else -> ""
            }
            if (dur.isNotBlank()) { MetaSep(); MetaText(dur) }
        } else if (d.runtime != null && d.runtime > 0) {
            MetaSep(); MetaText(fmtRuntime(d.runtime))
        }
        if (d.certification.isNotBlank()) { MetaSep(); CertBadge(d.certification) }
        Spacer(Modifier.weight(1f))
        TmdbScore(d.voteAverage)
    }
}

@Composable
private fun EpisodeRow(ep: Episode, onPlay: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clickable { onPlay() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(168.dp).aspectRatio(16f / 9f).clip(PosterShape).background(MaterialTheme.colorScheme.surfaceVariant)) {
            AsyncImage(imgUrl(ep.stillPath, "w500"), Modifier.fillMaxSize(), ContentScale.Crop)
            Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.55f), modifier = Modifier.align(Alignment.Center).size(40.dp)) {
                Box(contentAlignment = Alignment.Center) { PlayTriangle(14.dp, Color.White) }
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${ep.number}", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(8.dp))
                Text(ep.name.ifBlank { "Episode ${ep.number}" }, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            }
            val bits = listOfNotNull(
                ep.airDate.takeIf { it.isNotBlank() },
                ep.runtime?.let { fmtRuntime(it) },
                ep.voteAverage?.let { fmtScore(it) },
            ).joinToString(" | ")
            if (bits.isNotBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(bits, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (ep.overview.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(ep.overview, fontSize = 13.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun BackRow(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surface, modifier = Modifier.size(40.dp).clickable { onBack() }) {
            Box(contentAlignment = Alignment.Center) { BackChevron(MaterialTheme.colorScheme.onBackground) }
        }
        Spacer(Modifier.width(10.dp))
        Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun BackChevron(color: Color) {
    androidx.compose.foundation.Canvas(Modifier.size(20.dp)) {
        val w = size.width; val h = size.height; val sw = 2.dp.toPx()
        drawLine(color, androidx.compose.ui.geometry.Offset(w * 0.62f, h * 0.22f), androidx.compose.ui.geometry.Offset(w * 0.36f, h * 0.5f), sw)
        drawLine(color, androidx.compose.ui.geometry.Offset(w * 0.36f, h * 0.5f), androidx.compose.ui.geometry.Offset(w * 0.62f, h * 0.78f), sw)
    }
}
