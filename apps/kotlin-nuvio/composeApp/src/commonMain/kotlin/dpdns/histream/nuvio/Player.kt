package dpdns.histream.nuvio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/**
 * YouTube-style player page (Android-first):
 *  1. 16:9 iframe pinned at the top (fullscreen button → landscape)
 *  2. Title | meta | TMDB score
 *  3. Server dropdown + Open externally (below the player)
 *  4. Overview, Episodes, Cast, More Like This — all on the same page
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    api: HistreamApi,
    session: PlayerSession,
    preferredServerKey: String,
    onPreferredServer: (String) -> Unit,
    onOpenItem: (MediaItem) -> Unit,
    onOpenPerson: (Int) -> Unit,
    onClose: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var currentKey by remember(session) { mutableStateOf(session.server?.key ?: preferredServerKey) }
    var directUrl by remember(session) { mutableStateOf(session.directUrl) }
    var resolving by remember(session) { mutableStateOf(session.server?.key == "self-hosted") }
    var resolveError by remember(session) { mutableStateOf<String?>(null) }
    var showServers by remember { mutableStateOf(false) }
    var fullscreen by remember { mutableStateOf(false) }
    var season by remember(session) { mutableIntStateOf(session.season) }
    var episode by remember(session) { mutableIntStateOf(session.episode) }
    var detail by remember(session.item.id) { mutableStateOf<DetailInfo?>(null) }
    var episodes by remember(session.item.id) { mutableStateOf<List<Episode>>(emptyList()) }
    var seasonSel by remember(session) { mutableIntStateOf(session.season) }
    var overviewExpanded by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()
    val webUrl = directUrl ?: ""

    fun resolveServer(server: EmbedServer, s: Int = season, e: Int = episode) {
        currentKey = server.key
        onPreferredServer(server.key)
        showServers = false
        if (server.key == "self-hosted") {
            resolving = true; resolveError = null
            scope.launch {
                val found = runCatching { api.checkSelfHosted(session.item.title, session.item.id, session.item.mediaType) }.getOrNull()
                if (found != null) directUrl = found.streamUrl
                else { resolveError = "Not in your Simplex library yet."; directUrl = null }
                resolving = false
            }
        } else {
            directUrl = serverUrl(server, session.item.mediaType, session.item.id, s, e, session.item.title, session.item.year, api.backend).ifBlank { null }
        }
    }

    fun switchEpisode(s: Int, e: Int) {
        season = s; episode = e; seasonSel = s
        val srv = SERVERS.firstOrNull { it.key == currentKey } ?: SERVERS.first()
        resolveServer(srv, s, e)
        scope.launch {
            runCatching { api.postHistory(session.item.copy(progress = 5.0), s, e) }
            scrollState.animateScrollTo(0)
        }
    }

    LaunchedEffect(session) {
        val srv = session.server ?: SERVERS.firstOrNull { it.key == currentKey }
        if (srv != null) resolveServer(srv, session.season, session.episode)
        scope.launch {
            runCatching {
                api.postHistory(
                    session.item.copy(progress = 5.0),
                    session.season.takeIf { session.item.mediaType == "tv" },
                    session.episode.takeIf { session.item.mediaType == "tv" },
                )
            }
        }
    }

    LaunchedEffect(session.item.id) {
        if (session.item.id != 0) {
            detail = runCatching { api.detail(session.item.mediaType, session.item.id) }.getOrNull()
        }
    }
    LaunchedEffect(detail?.id, seasonSel) {
        val d = detail ?: return@LaunchedEffect
        if (d.mediaType == "tv" && d.seasons.isNotEmpty()) {
            episodes = runCatching { api.season(d.id, seasonSel) }.getOrDefault(emptyList())
        }
    }

    DisposableEffect(fullscreen) {
        setPlayerFullscreen(fullscreen)
        onDispose { setPlayerFullscreen(false) }
    }

    if (fullscreen) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            if (webUrl.isNotBlank()) PlatformWebPlayer(webUrl, Modifier.fillMaxSize())
            else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(resolveError ?: "Nothing to play", color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp)
            }
            Surface(
                shape = CircleShape, color = Color.Black.copy(alpha = 0.55f),
                modifier = Modifier.align(Alignment.TopStart).statusBarsPadding().padding(12.dp).size(42.dp).clickable { fullscreen = false },
            ) { Box(contentAlignment = Alignment.Center) { BackChevron(Color.White) } }
            Surface(
                shape = RoundedCornerShape(10.dp), color = Color.Black.copy(alpha = 0.6f),
                modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(14.dp).clickable { fullscreen = false },
            ) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    ShrinkIcon(Color.White)
                    Spacer(Modifier.width(7.dp))
                    Text("Exit fullscreen", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                }
            }
        }
        return
    }

    val server = SERVERS.firstOrNull { it.key == currentKey }
    val d = detail
    val item = session.item

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(Modifier.fillMaxSize().verticalScroll(scrollState)) {
            // ---- 1. Player at the top (16:9), YouTube-style ----
            Box(
                Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black)
            ) {
                when {
                    resolving -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = Color.White)
                            Spacer(Modifier.height(10.dp))
                            Text("Checking your Simplex library…", color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp)
                        }
                    }
                    webUrl.isNotBlank() -> PlatformWebPlayer(webUrl, Modifier.fillMaxSize())
                    else -> Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                        Text(resolveError ?: "This server has no stream for this title. Pick another server below.", color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp)
                    }
                }
                Surface(
                    shape = CircleShape, color = Color.Black.copy(alpha = 0.55f),
                    modifier = Modifier.align(Alignment.TopStart).statusBarsPadding().padding(10.dp).size(40.dp).clickable { onClose() },
                ) { Box(contentAlignment = Alignment.Center) { BackChevron(Color.White) } }
                if (webUrl.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp), color = Color.Black.copy(alpha = 0.62f),
                        modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp).clickable { fullscreen = true },
                    ) {
                        Row(Modifier.padding(horizontal = 11.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            ExpandIcon(Color.White)
                            Spacer(Modifier.width(6.dp))
                            Text("Fullscreen", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                        }
                    }
                }
            }

            // ---- 2. Title + meta (pipes, never dots) ----
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
                Text(d?.title?.ifBlank { session.title } ?: session.title, fontSize = 19.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(7.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    var firstMeta = true
                    val yearTxt = d?.year?.takeIf { it.isNotBlank() } ?: item.year.takeIf { it.isNotBlank() }
                    if (yearTxt != null) { if (!firstMeta) MetaSep(); firstMeta = false; MetaText(yearTxt) }
                    if (d?.certification?.isNotBlank() == true) { if (!firstMeta) MetaSep(); firstMeta = false; CertBadge(d.certification) }
                    if (item.mediaType == "tv") {
                        if (!firstMeta) MetaSep(); firstMeta = false
                        MetaText(
                            if (d?.numberOfSeasons?.let { it > 0 } == true) "${d.numberOfSeasons} Season${if (d.numberOfSeasons == 1) "" else "s"} | S$season E$episode"
                            else "S$season E$episode"
                        )
                    } else if (d?.runtime?.let { it > 0 } == true) {
                        if (!firstMeta) MetaSep(); firstMeta = false; MetaText(fmtRuntime(d.runtime))
                    }
                    Spacer(Modifier.weight(1f))
                    TmdbScore(d?.voteAverage ?: item.rating)
                }

                // ---- 3. Server dropdown + actions (below the player) ----
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        shape = PillShape, color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.clickable { showServers = true },
                    ) {
                        Row(Modifier.padding(horizontal = 16.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(server?.name ?: "Server", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            if (!server?.quality.isNullOrBlank()) {
                                Spacer(Modifier.width(7.dp))
                                Text(server!!.quality, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Spacer(Modifier.width(7.dp))
                            Text("⌄", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (webUrl.isNotBlank()) {
                        Surface(
                            shape = PillShape, color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.clickable { openExternal(webUrl) },
                        ) {
                            Text("Open externally ↗", Modifier.padding(horizontal = 16.dp, vertical = 11.dp), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                Text("Server", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))

                // ---- Overview ----
                if (!d?.overview.isNullOrBlank()) {
                    Spacer(Modifier.height(14.dp))
                    Text(
                        d!!.overview, fontSize = 14.sp, lineHeight = 20.sp,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.92f),
                        maxLines = if (overviewExpanded) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable { overviewExpanded = !overviewExpanded },
                    )
                    if (!overviewExpanded) {
                        Text("Read more", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.clickable { overviewExpanded = true }.padding(top = 4.dp))
                    }
                }
                if (!d?.genres.isNullOrEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        d!!.genres.take(4).forEach { g ->
                            Surface(shape = PillShape, color = MaterialTheme.colorScheme.surface) {
                                Text(g.name, Modifier.padding(horizontal = 12.dp, vertical = 7.dp), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            // ---- 4. Episodes (tap to switch the player) ----
            if (d?.mediaType == "tv" && d.seasons.isNotEmpty()) {
                SectionHeader("Episodes")
                if (d.seasons.size > 1) {
                    LazyRow(
                        Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(d.seasons) { s ->
                            val sel = s == seasonSel
                            Surface(
                                shape = PillShape,
                                color = if (sel) Color(0xFFF5F7F8) else MaterialTheme.colorScheme.surface,
                                modifier = Modifier.clickable { seasonSel = s },
                            ) {
                                Text("Season $s", Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                                    fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                                    color = if (sel) Color.Black else MaterialTheme.colorScheme.onBackground)
                            }
                        }
                    }
                }
                if (episodes.isEmpty()) {
                    LoadingBox("Loading episodes…")
                } else {
                    episodes.forEach { ep ->
                        val current = seasonSel == season && ep.number == episode
                        PlayerEpisodeRow(ep, current) { switchEpisode(seasonSel, ep.number) }
                    }
                }
            }

            // ---- 5. Cast ----
            if (!d?.cast.isNullOrEmpty()) {
                SectionHeader("Cast")
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    items(d!!.cast) { c -> CastCard(c, onOpen = { onOpenPerson(c.id) }) }
                }
            }

            // ---- 6. Recommendations ----
            if (!d?.similar.isNullOrEmpty()) {
                SectionRow(
                    title = "More Like This",
                    items = d!!.similar,
                    onOpen = onOpenItem,
                    onPlay = { onOpenItem(it) },
                )
            }

            Spacer(Modifier.height(12.dp))
            Text("Playing on ${server?.name ?: "Simplex"} | Simplex catalogue", fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp))
            Spacer(Modifier.height(28.dp))
        }
    }

    if (showServers) {
        ModalBottomSheet(onDismissRequest = { showServers = false }, containerColor = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                Text("Choose server", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(
                    if (session.isAnime) "Anime servers first for this title | Simplex catalogue" else "Simplex catalogue | tap a server to switch instantly",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 520.dp).padding(bottom = 24.dp)) {
                    val ordered = serversFor(item.mediaType, session.isAnime)
                    items(ordered, key = { it.key }) { srv ->
                        val selected = srv.key == currentKey
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) Color.White.copy(alpha = 0.13f) else Color.White.copy(alpha = 0.05f),
                            border = if (selected) androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.5f)) else null,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable { resolveServer(srv) },
                        ) {
                            Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(srv.name, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                        if (srv.animeOnly) {
                                            Spacer(Modifier.width(8.dp))
                                            Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFF8E24AA)) {
                                                Text("ANIME", Modifier.padding(horizontal = 6.dp, vertical = 2.dp), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                            }
                                        }
                                        if (srv.key == "home-server" || srv.key == "self-hosted") {
                                            Spacer(Modifier.width(8.dp))
                                            Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFF303030)) {
                                                Text("YOUR LIBRARY", Modifier.padding(horizontal = 6.dp, vertical = 2.dp), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.85f))
                                            }
                                        }
                                    }
                                    if (srv.description.isNotBlank()) {
                                        Spacer(Modifier.height(2.dp))
                                        Text(srv.description, fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                if (selected) {
                                    Text("✓", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                } else {
                                    Surface(shape = RoundedCornerShape(6.dp), color = Color.White.copy(alpha = 0.12f)) {
                                        Text(srv.quality, Modifier.padding(horizontal = 7.dp, vertical = 3.dp), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.85f))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerEpisodeRow(ep: Episode, current: Boolean, onPlay: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 7.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (current) Color.White.copy(alpha = 0.09f) else Color.Transparent)
            .then(if (current) Modifier.border(1.dp, Color.White.copy(alpha = 0.45f), RoundedCornerShape(12.dp)) else Modifier)
            .clickable { onPlay() }
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(150.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
            AsyncImage(imgUrl(ep.stillPath, "w500"), Modifier.fillMaxSize(), ContentScale.Crop)
            Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.55f), modifier = Modifier.align(Alignment.Center).size(36.dp)) {
                Box(contentAlignment = Alignment.Center) { PlayTriangle(12.dp, Color.White) }
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (current) {
                    Text("Now playing", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.9f))
                    Spacer(Modifier.width(8.dp))
                }
                Text("E${ep.number}", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(8.dp))
                Text(ep.name.ifBlank { "Episode ${ep.number}" }, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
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
                Spacer(Modifier.height(3.dp))
                Text(ep.overview, fontSize = 12.sp, lineHeight = 17.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun ExpandIcon(color: Color) {
    Canvas(Modifier.size(16.dp)) {
        val w = size.width; val h = size.height; val sw = 1.8.dp.toPx(); val a = w * 0.34f
        drawLine(color, Offset(w * 0.12f, h * 0.36f), Offset(w * 0.12f, h * 0.12f), sw)
        drawLine(color, Offset(w * 0.12f, h * 0.12f), Offset(w * 0.36f, h * 0.12f), sw)
        drawLine(color, Offset(w * 0.64f, h * 0.12f), Offset(w * 0.88f, h * 0.12f), sw)
        drawLine(color, Offset(w * 0.88f, h * 0.12f), Offset(w * 0.88f, h * 0.36f), sw)
        drawLine(color, Offset(w * 0.88f, h * 0.64f), Offset(w * 0.88f, h * 0.88f), sw)
        drawLine(color, Offset(w * 0.88f, h * 0.88f), Offset(w * 0.64f, h * 0.88f), sw)
        drawLine(color, Offset(w * 0.36f, h * 0.88f), Offset(w * 0.12f, h * 0.88f), sw)
        drawLine(color, Offset(w * 0.12f, h * 0.88f), Offset(w * 0.12f, h * 0.64f), sw)
        @Suppress("UNUSED_EXPRESSION") a
    }
}

@Composable
private fun ShrinkIcon(color: Color) {
    Canvas(Modifier.size(16.dp)) {
        val w = size.width; val h = size.height; val sw = 1.8.dp.toPx()
        drawLine(color, Offset(w * 0.36f, h * 0.12f), Offset(w * 0.12f, h * 0.12f), sw)
        drawLine(color, Offset(w * 0.12f, h * 0.12f), Offset(w * 0.12f, h * 0.36f), sw)
        drawLine(color, Offset(w * 0.64f, h * 0.88f), Offset(w * 0.88f, h * 0.88f), sw)
        drawLine(color, Offset(w * 0.88f, h * 0.88f), Offset(w * 0.88f, h * 0.64f), sw)
    }
}
