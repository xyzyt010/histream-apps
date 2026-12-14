package dpdns.histream.nuvio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

sealed interface Screen {
    data object Home : Screen
    data object Search : Screen
    data object Library : Screen
    data object Profile : Screen
    data class Detail(val type: String, val id: Int) : Screen
}

data class PlayerSession(
    val item: MediaItem,
    val title: String,
    val mode: String, // "embed" | "direct"
    val server: EmbedServer? = null,
    val directUrl: String? = null,
    val season: Int = 1,
    val episode: Int = 1,
)

class NavActions(
    val openItem: (MediaItem) -> Unit,
    val playItem: (MediaItem, Int, Int) -> Unit,
    val playWithServer: (MediaItem, EmbedServer, Int, Int) -> Unit,
    val playDirect: (String, String, MediaItem?) -> Unit,
)

@Composable
fun HistreamApp() {
    HistreamTheme {
        val store = remember { createStore() }
        val http = remember(store) { CookieHttp(store) }
        val api = remember(http, store) { HistreamApi(http, store) }
        var screen by remember { mutableStateOf<Screen>(Screen.Home) }
        var player by remember { mutableStateOf<PlayerSession?>(null) }
        var preferredServer by remember { mutableStateOf(store.get("preferred_server") ?: "videasy") }
        var addons by remember { mutableStateOf(loadAddons(store)) }
        var backendTick by remember { mutableIntStateOf(0) }
        var watchlistKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
        val scope = rememberCoroutineScope()

        fun refreshWatchlist() {
            scope.launch {
                runCatching { api.watchlist() }.getOrNull()?.let { wl ->
                    watchlistKeys = wl.map { "${it.id}:${it.mediaType}" }.toSet()
                }
            }
        }
        LaunchedEffect(backendTick) { refreshWatchlist() }

        fun setPreferred(key: String) {
            preferredServer = key
            store.put("preferred_server", key)
        }

        val actions = remember {
            NavActions(
                openItem = { item ->
                    when {
                        item.id != 0 -> screen = Screen.Detail(item.mediaType, item.id)
                        item.externalId.startsWith("tt") -> scope.launch {
                            val type = if (item.mediaType == "tv") "series" else "movie"
                            val meta = addonMeta(http, CINEMETA_BASE, type, item.externalId)
                            val tmdbId = meta?.get("moviedb_id")?.toString()?.filter { it.isDigit() }?.toIntOrNull()
                            if (tmdbId != null) screen = Screen.Detail(item.mediaType, tmdbId)
                        }
                    }
                },
                playItem = { item, s, e ->
                    val srv = SERVERS.firstOrNull { it.key == preferredServer && it.key != "self-hosted" } ?: SERVERS[0]
                    player = PlayerSession(item, item.title, "embed", srv, null, s, e)
                },
                playWithServer = { item, server, s, e ->
                    player = PlayerSession(item, item.title, "embed", server, null, s, e)
                },
                playDirect = { url, title, item ->
                    player = PlayerSession(
                        item ?: MediaItem(0, "movie", title), title, "direct", null,
                        if (url.startsWith("http")) url else api.backend.trimEnd('/') + url,
                    )
                },
            )
        }
        // preferredServer changes must reach actions.playItem
        val actions2 = remember(actions, preferredServer) {
            NavActions(
                openItem = actions.openItem,
                playItem = { item, s, e ->
                    val srv = SERVERS.firstOrNull { it.key == preferredServer && it.key != "self-hosted" } ?: SERVERS[0]
                    player = PlayerSession(item, item.title, "embed", srv, null, s, e)
                },
                playWithServer = actions.playWithServer,
                playDirect = actions.playDirect,
            )
        }

        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f)) {
                    when (val scr = screen) {
                        is Screen.Home -> HomeScreen(api, http, addons, backendTick, actions2)
                        is Screen.Detail -> DetailScreen(api, http, store, addons, scr.type, scr.id, preferredServer, ::setPreferred, actions2, watchlistKeys.contains("${scr.id}:${scr.type}")) {
                            refreshWatchlist()
                        }
                        is Screen.Search -> SearchScreen(api, actions2)
                        is Screen.Library -> LibraryScreen(api, actions2, backendTick)
                        is Screen.Profile -> ProfileScreen(api, http, store, addons, { newAddons ->
                            addons = newAddons; saveAddons(store, newAddons)
                        }, preferredServer, ::setPreferred, backendTick) { backendTick++ }
                    }
                }
                BottomNav(screen) { screen = it }
            }
            player?.let { session ->
                PlayerScreen(api, session, preferredServer, ::setPreferred) { player = null }
            }
        }
    }
}

// ---- floating pill bottom nav (Nuvio phone pattern) --------------------------
@Composable
private fun BottomNav(current: Screen, onSelect: (Screen) -> Unit) {
    Box(Modifier.fillMaxWidth().padding(bottom = 18.dp), contentAlignment = Alignment.Center) {
        Surface(
            shape = RoundedCornerShape(50.dp),
            color = Color(0xFF1C1C1E).copy(alpha = 0.92f),
            shadowElevation = 12.dp,
            border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
            modifier = Modifier.widthIn(max = 460.dp),
        ) {
            Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                NavItem("Home", NavKind.Home, current is Screen.Home) { onSelect(Screen.Home) }
                NavItem("Search", NavKind.Search, current is Screen.Search) { onSelect(Screen.Search) }
                NavItem("Library", NavKind.Library, current is Screen.Library) { onSelect(Screen.Library) }
                NavItem("Profile", NavKind.Profile, current is Screen.Profile) { onSelect(Screen.Profile) }
            }
        }
    }
}

enum class NavKind { Home, Search, Library, Profile }

@Composable
private fun NavItem(label: String, kind: NavKind, selected: Boolean, onClick: () -> Unit) {
    val tint = if (selected) Color.White else Color(0xFF969CA3)
    Column(
        Modifier
            .clip(RoundedCornerShape(50.dp))
            .background(if (selected) Color.White.copy(alpha = 0.14f) else Color.Transparent)
            .clickable { onClick() }
            .padding(horizontal = 22.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        NavIcon(kind, tint)
        Spacer(Modifier.height(3.dp))
        Text(label, fontSize = 11.sp, color = tint, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
    }
}

@Composable
private fun NavIcon(kind: NavKind, tint: Color) {
    Canvas(Modifier.size(24.dp)) {
        val w = size.width; val h = size.height; val sw = 2.dp.toPx()
        when (kind) {
            NavKind.Home -> {
                val p = Path().apply {
                    moveTo(w * 0.15f, h * 0.52f); lineTo(w * 0.5f, h * 0.18f); lineTo(w * 0.85f, h * 0.52f)
                    moveTo(w * 0.24f, h * 0.46f); lineTo(w * 0.24f, h * 0.84f); lineTo(w * 0.76f, h * 0.84f); lineTo(w * 0.76f, h * 0.46f)
                }
                drawPath(p, tint, style = Stroke(sw))
            }
            NavKind.Search -> {
                drawCircle(tint, radius = w * 0.28f, center = Offset(w * 0.42f, h * 0.42f), style = Stroke(sw))
                drawLine(tint, Offset(w * 0.62f, h * 0.62f), Offset(w * 0.84f, h * 0.84f), sw)
            }
            NavKind.Library -> {
                drawRoundRect(tint, topLeft = Offset(w * 0.16f, h * 0.18f), size = Size(w * 0.20f, h * 0.64f), cornerRadius = CornerRadius(3.dp.toPx()), style = Stroke(sw))
                drawRoundRect(tint, topLeft = Offset(w * 0.44f, h * 0.18f), size = Size(w * 0.20f, h * 0.64f), cornerRadius = CornerRadius(3.dp.toPx()), style = Stroke(sw))
                drawLine(tint, Offset(w * 0.72f, h * 0.30f), Offset(w * 0.84f, h * 0.30f), sw)
                drawLine(tint, Offset(w * 0.72f, h * 0.48f), Offset(w * 0.84f, h * 0.48f), sw)
                drawLine(tint, Offset(w * 0.72f, h * 0.66f), Offset(w * 0.84f, h * 0.66f), sw)
            }
            NavKind.Profile -> {
                drawCircle(tint, radius = w * 0.17f, center = Offset(w * 0.5f, h * 0.36f), style = Stroke(sw))
                drawArc(tint, startAngle = 200f, sweepAngle = 140f, useCenter = false, topLeft = Offset(w * 0.20f, h * 0.48f), size = Size(w * 0.60f, h * 0.52f), style = Stroke(sw))
            }
        }
    }
}

// ---- Home ---------------------------------------------------------------------
@Composable
private fun HomeScreen(api: HistreamApi, http: CookieHttp, addons: List<AddonState>, backendTick: Int, actions: NavActions) {
    var heroItems by remember(backendTick) { mutableStateOf<List<MediaItem>>(emptyList()) }
    var rows by remember(backendTick) { mutableStateOf<List<Triple<String, String, List<MediaItem>>>>(emptyList()) }
    var continueItems by remember(backendTick) { mutableStateOf<List<MediaItem>>(emptyList()) }
    var addonRows by remember(backendTick, addons) { mutableStateOf<List<Triple<String, String, List<MediaItem>>>>(emptyList()) }
    var loading by remember(backendTick) { mutableStateOf(true) }
    var error by remember(backendTick) { mutableStateOf<String?>(null) }

    LaunchedEffect(backendTick, addons) {
        loading = true; error = null
        try {
            val results = awaitAll(
                async { api.trending("all") },
                async { api.popular("movie") },
                async { api.topRated("tv") },
                async { api.nowPlaying() },
                async { api.onTheAir() },
                async { api.history() },
            )
            val trending = results[0]; val popularM = results[1]; val topTv = results[2]
            val nowP = results[3]; val onAir = results[4]; val hist = results[5]
            heroItems = trending.filter { it.backdropPath != null }.take(6)
            continueItems = hist
            rows = listOf(
                Triple("Trending Now", "TMDB · histream", trending),
                Triple("Popular Movies", "TMDB", popularM),
                Triple("Top Rated Series", "TMDB", topTv),
                Triple("Now Playing", "TMDB", nowP),
                Triple("On The Air", "TMDB", onAir),
            )
        } catch (e: Exception) {
            error = e.message
        }
        loading = false
        // Stremio-style board: addon catalogs as rows (first 2 enabled addons × 2 catalogs).
        val out = mutableListOf<Triple<String, String, List<MediaItem>>>()
        for (a in addons.filter { it.enabled }) {
            try {
                val m = fetchManifest(http, a.url)
                for (cat in m.catalogs.take(2)) {
                    val items = addonCatalog(http, a.url, cat)
                    if (items.isNotEmpty()) out += Triple(cat.name.ifEmpty { "Catalog" }, m.name.ifEmpty { "Addon" }, items)
                }
            } catch (e: Exception) { }
            if (out.size >= 2) break
        }
        addonRows = out
    }

    if (loading) { LoadingBox("Loading your board…"); return }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        if (heroItems.isNotEmpty()) {
            val pagerState = rememberPagerState(pageCount = { heroItems.size })
            LaunchedEffect(heroItems.size) {
                while (heroItems.size > 1) {
                    delay(8000)
                    val next = (pagerState.currentPage + 1) % heroItems.size
                    runCatching { pagerState.animateScrollToPage(next) }
                }
            }
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val heroH = (maxWidth * 0.62f).coerceIn(340.dp, 560.dp)
                Box(Modifier.fillMaxWidth().height(heroH)) {
                    HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
                        val item = heroItems[page]
                        AsyncImage(imgUrl(item.backdropPath, "w1280"), Modifier.fillMaxSize(), ContentScale.Crop)
                    }
                    // scrims
                    Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color(0xFF0D0D0D).copy(alpha = 0.92f), Color.Transparent))))
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xFF0D0D0D).copy(alpha = 0.55f), MaterialTheme.colorScheme.background))))
                    Column(Modifier.align(Alignment.BottomStart).padding(24.dp).widthIn(max = 720.dp)) {
                        Text("TRENDING · ${if (heroItems[pagerState.currentPage].mediaType == "tv") "SERIES" else "MOVIE"}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFCBBcff), letterSpacing = 2.sp)
                        Text(
                            heroItems[pagerState.currentPage].title, fontSize = 44.sp, fontWeight = FontWeight.ExtraBold,
                            lineHeight = 48.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (heroItems[pagerState.currentPage].year.isNotEmpty()) Text(heroItems[pagerState.currentPage].year, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            heroItems[pagerState.currentPage].rating?.let { r ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    PlatformRatingIcon("tmdb", 17.dp)
                                    Spacer(Modifier.width(5.dp))
                                    Text("${(r * 10).toInt()}%", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        if (heroItems[pagerState.currentPage].overview.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Text(heroItems[pagerState.currentPage].overview, fontSize = 14.sp, color = Color(0xFFD7D4EA), maxLines = 3, overflow = TextOverflow.Ellipsis, lineHeight = 20.sp)
                        }
                        Spacer(Modifier.height(16.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            PlayPill("Play") { actions.playItem(heroItems[pagerState.currentPage], heroItems[pagerState.currentPage].season ?: 1, heroItems[pagerState.currentPage].episode ?: 1) }
                            GhostPill("Details") { actions.openItem(heroItems[pagerState.currentPage]) }
                        }
                    }
                    // elongating dots
                    Row(Modifier.align(Alignment.BottomEnd).padding(24.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        heroItems.forEachIndexed { idx, _ ->
                            val active = idx == pagerState.currentPage
                            Box(Modifier.height(8.dp).width(if (active) 32.dp else 8.dp).clip(RoundedCornerShape(50.dp)).background(if (active) Color.White else Color.White.copy(alpha = 0.35f)))
                        }
                    }
                }
            }
        }
        if (error != null) {
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.error.copy(alpha = 0.18f), modifier = Modifier.padding(20.dp)) {
                Text("Couldn’t reach the histream backend ($error).\nCheck Profile → Backend, then reopen Home.", Modifier.padding(16.dp), fontSize = 14.sp)
            }
        }
        if (continueItems.isNotEmpty()) {
            SectionRow("Continue Watching", "histream", continueItems, actions.openItem) { actions.playItem(it, it.season ?: 1, it.episode ?: 1) }
        }
        rows.forEach { (t, s, items) -> SectionRow(t, s, items, actions.openItem) { actions.playItem(it, 1, 1) } }
        addonRows.forEach { (t, s, items) -> SectionRow(t, s, items, actions.openItem) { actions.playItem(it, 1, 1) } }
        Spacer(Modifier.height(24.dp))
        Text(
            "histream — Nuvio-style edition · same library as histream.dpdns.org & simplex.yellod.dpdns.org · no media hosted here",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 20.dp),
        )
        Spacer(Modifier.height(110.dp))
    }
}
