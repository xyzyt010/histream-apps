package dpdns.histream.nuvio

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

@Composable
fun ServerDropdown(servers: List<EmbedServer>, selected: EmbedServer, onSelect: (EmbedServer) -> Unit, modifier: Modifier = Modifier) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(
            onClick = { expanded = true }, shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().height(54.dp),
            colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Text(
                "${if (selected.unreliable) "⚠ " else ""}${selected.name} · ${selected.quality}",
                fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.weight(1f),
            )
            Text("▾", fontSize = 18.sp)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            servers.forEach { s ->
                DropdownMenuItem(
                    text = { Text("${if (s.unreliable) "⚠ " else ""}${s.name} · ${s.quality}") },
                    onClick = { onSelect(s); expanded = false },
                )
            }
        }
    }
}

@Composable
fun DetailScreen(
    api: HistreamApi,
    http: CookieHttp,
    store: KeyValueStore,
    addons: List<AddonState>,
    type: String,
    id: Int,
    preferredServer: String,
    setPreferredServer: (String) -> Unit,
    actions: NavActions,
    inWatchlist: Boolean,
    onWatchlistChanged: () -> Unit,
) {
    var detail by remember(type, id) { mutableStateOf<DetailInfo?>(null) }
    var error by remember(type, id) { mutableStateOf<String?>(null) }
    var seasonN by remember(type, id) { mutableIntStateOf(1) }
    var episodeN by remember(type, id) { mutableIntStateOf(1) }
    var episodes by remember(type, id) { mutableStateOf<List<Episode>>(emptyList()) }
    var serverKey by remember(type, id) { mutableStateOf(preferredServer) }
    var selfHosted by remember(type, id) { mutableStateOf<SelfHosted?>(null) }
    var streams by remember(type, id) { mutableStateOf<List<AddonStream>>(emptyList()) }
    var streamsLoading by remember(type, id) { mutableStateOf(false) }
    var streamsDone by remember(type, id) { mutableStateOf(false) }
    var addonFilter by remember(type, id) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(type, id) {
        try {
            val d = api.detail(type, id)
            detail = d
            if (d.seasons.isNotEmpty()) seasonN = d.seasons.first()
            val histItem = MediaItem(d.id, d.mediaType, d.title, d.posterPath, d.backdropPath, d.year, d.voteAverage, d.overview)
            scope.launch { runCatching { api.postHistory(histItem.copy(progress = 5.0)) } }
            if (d.title.isNotEmpty()) {
                selfHosted = runCatching { api.checkSelfHosted(d.title, id, type) }.getOrNull()
            }
            // Addon streams (next to the server dropdown).
            streamsLoading = true
            val out = mutableListOf<AddonStream>()
            for (a in addons.filter { it.enabled }) {
                try {
                    val m = fetchManifest(http, a.url)
                    if (!manifestHasStream(m)) continue // e.g. Cinemeta: catalogs/meta only
                    val item2 = MediaItem(d.id, d.mediaType, d.title, d.posterPath, d.backdropPath, d.year, d.voteAverage, d.overview)
                    val rid = resolveAddonId(http, m, item2, d.imdbId) ?: continue
                    val sid = if (type == "tv") "$rid:$seasonN:$episodeN" else rid
                    out += addonStreams(http, a.url, if (type == "tv") "series" else "movie", sid, m.name.ifEmpty { a.url })
                } catch (e: Exception) { }
            }
            streams = out
            streamsLoading = false
            streamsDone = true
        } catch (e: Exception) {
            error = e.message
        }
    }

    LaunchedEffect(type, id, seasonN) {
        if (type == "tv") {
            episodes = runCatching { api.season(id, seasonN) }.getOrDefault(emptyList())
        }
    }

    val d = detail
    if (error != null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Couldn’t load this title: $error", color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(24.dp))
        }
        return
    }
    if (d == null) { LoadingBox("Loading details…"); return }

    val server = SERVERS.firstOrNull { it.key == serverKey } ?: SERVERS.first { it.key == "videasy" }
    val item = MediaItem(d.id, d.mediaType, d.title, d.posterPath, d.backdropPath, d.year, d.voteAverage, d.overview)
    val shownStreams = if (addonFilter == null) streams else streams.filter { it.addonName == addonFilter }
    val addonNames = streams.map { it.addonName }.distinct()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        // ---- hero -------------------------------------------------------------
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val screenW = maxWidth
            val heroH = (maxWidth * 1.05f).coerceIn(420.dp, 600.dp)
            Box(Modifier.fillMaxWidth().height(heroH)) {
                AsyncImage(imgUrl(d.backdropPath, "w1280"), Modifier.fillMaxSize(), ContentScale.Crop)
                Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color(0xFF0D0D0D).copy(alpha = 0.94f), Color.Transparent))))
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xFF0D0D0D).copy(alpha = 0.45f), MaterialTheme.colorScheme.background))))
                Row(
                    Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(24.dp),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    if (screenW > 560.dp && d.posterPath != null) {
                        AsyncImage(
                            imgUrl(d.posterPath, "w500"),
                            Modifier.width(170.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(12.dp)),
                        )
                    }
                    Column(Modifier.weight(1f).widthIn(max = 760.dp)) {
                        Text(
                            "${if (type == "tv") "SERIES" else "MOVIE"} · TMDB ${d.id}${d.imdbId?.let { " · $it" } ?: ""}",
                            fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFCBBcff), letterSpacing = 2.sp,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(d.title, fontSize = 42.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 46.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                            if (d.year.isNotEmpty()) Text(d.year, fontWeight = FontWeight.SemiBold)
                            d.runtime?.let { if (it > 0) Text(fmtRuntime(it)) }
                            d.voteAverage?.let {
                                Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFFF5A623).copy(alpha = 0.18f)) {
                                    Text("★ ${"%.1f".format(it)} (${d.voteCount ?: 0})", color = Color(0xFFFFD28A), fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                }
                            }
                            d.genres.take(4).forEach { g ->
                                Surface(shape = RoundedCornerShape(6.dp), color = Color.White.copy(alpha = 0.12f)) {
                                    Text(g, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                }
                            }
                        }
                        RatingsPanel(api.backend, http, store, type, d.id, d.imdbId, d.voteAverage)
                        if (d.tagline.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Text("“${d.tagline}”", fontStyle = androidx.compose.ui.text.font.FontStyle.Italic, color = Color(0xFFCBBcff))
                        }
                        if (d.overview.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            Text(d.overview, fontSize = 15.sp, lineHeight = 22.sp, color = Color(0xFFD9D6EC), maxLines = 5, overflow = TextOverflow.Ellipsis)
                        }
                        Spacer(Modifier.height(18.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            PlayPill("Play · ${server.name}") {
                                setPreferredServer(serverKey)
                                if (server.key == "self-hosted" && selfHosted != null) {
                                    actions.playDirect(selfHosted!!.streamUrl, selfHosted!!.fileName, item)
                                } else {
                                    actions.playWithServer(item, server, seasonN, episodeN)
                                }
                            }
                            // save / library circle
                            Box(
                                Modifier.size(52.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.10f))
                                    .border(1.dp, Color.White.copy(alpha = 0.20f), CircleShape)
                                    .clickable {
                                        scope.launch {
                                            runCatching { api.setWatchlist(item, inWatchlist) }
                                            onWatchlistChanged()
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(if (inWatchlist) "✓" else "+", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                            }
                            d.trailerKey?.let { key ->
                                GhostPill("Trailer") { openExternal("https://www.youtube.com/watch?v=$key") }
                            }
                        }
                    }
                }
            }
        }

        // ---- episodes -----------------------------------------------------------
        if (type == "tv") {
            Text("Episodes", fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 24.dp, top = 26.dp, bottom = 4.dp))
            Text("Pick season & episode — servers and addons follow.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 24.dp))
            Spacer(Modifier.height(12.dp))
            var seasonExpanded by remember { mutableStateOf(false) }
            Box(Modifier.padding(horizontal = 24.dp)) {
                OutlinedButton(onClick = { seasonExpanded = true }, shape = RoundedCornerShape(10.dp)) {
                    Text("Season $seasonN ▾", fontWeight = FontWeight.Bold)
                }
                DropdownMenu(expanded = seasonExpanded, onDismissRequest = { seasonExpanded = false }) {
                    d.seasons.forEach { sNum ->
                        DropdownMenuItem(text = { Text("Season $sNum") }, onClick = { seasonN = sNum; episodeN = 1; seasonExpanded = false })
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            LazyRow(contentPadding = PaddingValues(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(episodes) { ep ->
                    val selected = ep.number == episodeN
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) Color.White else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.clickable { episodeN = ep.number },
                    ) {
                        Text(
                            "E${ep.number}${if (ep.name.isNotEmpty()) " · ${ep.name.take(36)}" else ""}",
                            fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            color = if (selected) Color.Black else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        )
                    }
                }
            }
            episodes.firstOrNull { it.number == episodeN }?.overview?.takeIf { it.isNotEmpty() }?.let { ov ->
                Text(ov, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp))
            }
        }

        // ---- streams: server dropdown + addon streams, one section -------------
        Text("Streams", fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 24.dp, top = 30.dp))
        Text("Embed servers (dropdown) + your addons, one list. Tap a stream to play.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 24.dp, top = 2.dp))
        Spacer(Modifier.height(14.dp))
        Row(Modifier.padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f).widthIn(max = 440.dp)) {
                ServerDropdown(serversFor(type), server, { picked ->
                    serverKey = picked.key; setPreferredServer(picked.key)
                }, Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)) {
                        Text(server.name, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFCBBcff), modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp))
                    }
                    Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                        Text(server.quality, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp))
                    }
                    Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                        Text(server.kind, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp))
                    }
                    if (server.unreliable) {
                        Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFFF5A623).copy(alpha = 0.20f)) {
                            Text("⚠ unreliable", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFFD28A), modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp))
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(server.description, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 19.sp)
                if (server.key == "self-hosted") {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        selfHosted?.let { "Found in your library: ${it.fileName}" } ?: "Not in the self-hosted library for this title yet.",
                        fontSize = 13.sp, color = if (selfHosted != null) Color(0xFF9BE24A) else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PlayPill("Play") {
                        if (server.key == "self-hosted" && selfHosted != null) actions.playDirect(selfHosted!!.streamUrl, selfHosted!!.fileName, item)
                        else actions.playWithServer(item, server, seasonN, episodeN)
                    }
                    val embed = serverUrl(server, type, d.id, seasonN, episodeN, d.title, d.year, api.backend)
                    if (embed.isNotEmpty()) GhostPill("Open server ↗") { openExternal(embed) }
                }
            }
            Column(Modifier.weight(1.2f)) {
                if (addonNames.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChipPill("All addons", addonFilter == null) { addonFilter = null }
                        }
                        items(addonNames) { name ->
                            FilterChipPill(name, addonFilter == name) { addonFilter = name }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
                when {
                    streamsLoading -> Text("Asking your addons for streams…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    shownStreams.isEmpty() -> Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface, border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                        Column(Modifier.padding(18.dp)) {
                            Text("No addon streams", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "No enabled addon returned a stream for this title/episode. Cinemeta is a catalog/metadata addon (no streams) — install a stream addon in Profile → Addons (e.g. Torrentio or Comet). Embed servers always work.",
                                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 19.sp,
                            )
                        }
                    }
                    else -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        shownStreams.forEach { s -> StreamCard(s) { label ->
                            when {
                                s.url != null -> actions.playDirect(s.url, label, item)
                                s.infoHash != null -> openExternal("magnet:?xt=urn:btih:${s.infoHash}")
                                s.externalUrl != null -> openExternal(s.externalUrl)
                            }
                        } }
                    }
                }
            }
        }

        // ---- cast -----------------------------------------------------------------
        if (d.cast.isNotEmpty()) {
            Text("Cast", fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 24.dp, top = 32.dp, bottom = 10.dp))
            LazyRow(contentPadding = PaddingValues(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                items(d.cast) { c ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(96.dp)) {
                        AsyncImage(imgUrl(c.profilePath, "w185"), Modifier.size(86.dp).clip(CircleShape))
                        Spacer(Modifier.height(8.dp))
                        Text(c.name, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(c.character, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                }
            }
        }
        Spacer(Modifier.height(110.dp))
    }
}

@Composable
private fun FilterChipPill(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) Color.White else MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.clickable { onClick() },
    ) {
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (selected) Color.Black else MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp))
    }
}

@Composable
private fun StreamCard(s: AddonStream, onPlay: (String) -> Unit) {
    val label = listOf(s.name, s.title).filter { it.isNotEmpty() }.joinToString("\n")
    Surface(
        shape = RoundedCornerShape(12.dp), color = Color.White.copy(alpha = 0.05f),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth().clickable { onPlay(label.ifEmpty { s.addonName }) },
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(46.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF7B5BF5).copy(alpha = 0.35f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(when { s.infoHash != null -> "🧲"; s.externalUrl != null -> "↗"; else -> "▶" }, fontSize = 18.sp)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(label.ifEmpty { s.addonName }, fontSize = 14.sp, fontWeight = FontWeight.Bold, lineHeight = 19.sp)
                Spacer(Modifier.height(3.dp))
                Text(
                    buildString {
                        append(s.addonName)
                        if (s.description.isNotEmpty()) append(" · ${s.description}")
                        if (s.infoHash != null) append(" · torrent — tap opens magnet")
                        if (s.externalUrl != null) append(" · external service")
                    },
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 17.sp,
                )
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(shape = RoundedCornerShape(6.dp), color = if (s.url != null) Color(0xFF6DBB00).copy(alpha = 0.22f) else Color(0xFF7B5BF5).copy(alpha = 0.28f)) {
                    Text(qualityOf(s), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (s.url != null) Color(0xFFB9EC8A) else Color(0xFFD6CCFF), modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                }
                if (s.url != null) {
                    Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFFF5A623).copy(alpha = 0.20f)) {
                        Text("Direct Play", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFFD28A), modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                    }
                }
            }
        }
    }
}

