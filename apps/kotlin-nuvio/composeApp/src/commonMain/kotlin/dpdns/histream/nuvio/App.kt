package dpdns.histream.nuvio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
    data class Person(val id: Int) : Screen
    data class GenreBrowse(val type: String, val genreId: Int, val genreName: String) : Screen
    data class Browse(val title: String, val loader: String, val type: String = "movie") : Screen
}

data class PlayerSession(
    val item: MediaItem,
    val title: String,
    val mode: String, // "embed" | "direct"
    val server: EmbedServer? = null,
    val directUrl: String? = null,
    val season: Int = 1,
    val episode: Int = 1,
    val isAnime: Boolean = false,
)

class NavActions(
    val openItem: (MediaItem) -> Unit,
    val openPerson: (Int) -> Unit,
    val openGenre: (String, Int, String) -> Unit,
    val openBrowse: (String, String, String) -> Unit,
    val playItem: (MediaItem, Int, Int, Boolean) -> Unit,
    val playWithServer: (MediaItem, EmbedServer, Int, Int, Boolean) -> Unit,
    val playDirect: (String, String, MediaItem?) -> Unit,
)

@Composable
fun SimplexNuvioApp() {
    SimplexNuvioTheme {
        val store = remember { createStore() }
        val http = remember(store) { CookieHttp(store) }
        val api = remember(http, store) { HistreamApi(http, store) }
        var backStack by remember { mutableStateOf<List<Screen>>(listOf(Screen.Home)) }
        val screen = backStack.last()
        var player by remember { mutableStateOf<PlayerSession?>(null) }
        var preferredServer by remember { mutableStateOf(store.get("preferred_server") ?: "vidy") }
        var dataTick by remember { mutableIntStateOf(0) }
        var watchlistKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
        var dockCollapsed by remember { mutableStateOf(initialOpen == "collapsed") }
        val dockForced = remember { initialOpen == "collapsed" }
        fun reportDock(scrolled: Boolean) { if (!dockForced) dockCollapsed = scrolled }
        val scope = rememberCoroutineScope()

        fun push(s: Screen) { backStack = backStack + s }
        fun pop() { if (backStack.size > 1) backStack = backStack.dropLast(1) }
        fun goRoot(s: Screen) { backStack = listOf(s) }

        fun refreshWatchlist() {
            scope.launch {
                runCatching { api.watchlist() }.getOrNull()?.let { wl ->
                    watchlistKeys = wl.map { "${it.id}:${it.mediaType}" }.toSet()
                }
            }
        }
        LaunchedEffect(dataTick) { refreshWatchlist() }

        LaunchedEffect(Unit) {
            val parts = initialOpen.split(":")
            when {
                parts.size == 2 && (parts[0] == "movie" || parts[0] == "tv") ->
                    parts[1].toIntOrNull()?.let { push(Screen.Detail(parts[0], it)) }
                parts.size == 2 && parts[0] == "person" ->
                    parts[1].toIntOrNull()?.let { push(Screen.Person(it)) }
                parts.size == 5 && parts[0] == "player" -> {
                    val pid = parts[2].toIntOrNull()
                    val ps = parts[3].toIntOrNull() ?: 1
                    val pe = parts[4].toIntOrNull() ?: 1
                    if (pid != null) {
                        val srv = SERVERS.firstOrNull { it.key == preferredServer && it.key != "self-hosted" } ?: SERVERS.first()
                        player = PlayerSession(MediaItem(pid, parts[1], ""), "", "embed", srv, null, ps, pe, false)
                    }
                }
                parts[0] == "search" -> goRoot(Screen.Search)
                parts[0] == "library" -> goRoot(Screen.Library)
                parts[0] == "profile" -> goRoot(Screen.Profile)
            }
        }

        fun setPreferred(key: String) {
            preferredServer = key
            store.put("preferred_server", key)
        }

        val actions = remember(preferredServer) {
            NavActions(
                openItem = { item ->
                    when {
                        item.mediaType == "person" && item.id != 0 -> push(Screen.Person(item.id))
                        item.id != 0 -> push(Screen.Detail(item.mediaType, item.id))
                    }
                },
                openPerson = { pid -> if (pid != 0) push(Screen.Person(pid)) },
                openGenre = { type, gid, name -> push(Screen.GenreBrowse(type, gid, name)) },
                openBrowse = { title, loader, type -> push(Screen.Browse(title, loader, type)) },
                playItem = { item, s, e, anime ->
                    val srv = SERVERS.firstOrNull { it.key == preferredServer && it.key != "self-hosted" }
                        ?: serversFor(item.mediaType, anime).firstOrNull { it.key != "self-hosted" }
                        ?: SERVERS.first()
                    player = PlayerSession(item, item.title, "embed", srv, null, s, e, anime)
                },
                playWithServer = { item, server, s, e, anime ->
                    player = PlayerSession(item, item.title, "embed", server, null, s, e, anime)
                },
                playDirect = { url, title, item ->
                    player = PlayerSession(
                        item ?: MediaItem(0, "movie", title), title, "direct", null,
                        if (url.startsWith("http")) url else api.backend.trimEnd('/') + url,
                    )
                },
            )
        }

        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                Box(Modifier.weight(1f)) {
                    when (val scr = screen) {
                        is Screen.Home -> HomeScreen(api, dataTick, actions) { reportDock(it) }
                        is Screen.Detail -> DetailScreen(
                            api, scr.type, scr.id,
                            inWatchlist = watchlistKeys.contains("${scr.id}:${scr.type}"),
                            onBack = ::pop,
                            onOpenItem = actions.openItem,
                            onOpenPerson = actions.openPerson,
                            onOpenGenre = actions.openGenre,
                            onPlay = { item, s, e, anime -> actions.playItem(item, s, e, anime) },
                            onScrolled = { reportDock(it) },
                            onToggleWatchlist = { item ->
                                val saved = watchlistKeys.contains("${item.id}:${item.mediaType}")
                                scope.launch {
                                    api.setWatchlist(item, remove = saved)
                                    refreshWatchlist()
                                }
                            },
                        )
                        is Screen.Person -> PersonScreen(
                            api, scr.id,
                            onBack = ::pop,
                            onOpenItem = actions.openItem,
                            onPlay = { item, s, e, anime -> actions.playItem(item, s, e, anime) },
                            onScrolled = { reportDock(it) },
                        )
                        is Screen.Search -> SearchScreen(api, actions) { reportDock(it) }
                        is Screen.Library -> LibraryScreen(api, actions, dataTick) { reportDock(it) }
                        is Screen.GenreBrowse -> DiscoverScreen(api, scr.type, scr.genreId, scr.genreName, ::pop, actions) { reportDock(it) }
                        is Screen.Browse -> BrowseScreen(api, scr.title, scr.loader, scr.type, ::pop, actions) { reportDock(it) }
                        is Screen.Profile -> ProfileScreen(api, store, preferredServer, ::setPreferred, { dataTick++ }) { reportDock(it) }
                    }
                }
                BottomNav(screen, dockCollapsed) { target ->
                    goRoot(
                        when (target) {
                            Screen.Search -> Screen.Search
                            Screen.Library -> Screen.Library
                            Screen.Profile -> Screen.Profile
                            else -> Screen.Home
                        }
                    )
                }
            }
            player?.let { session ->
                PlayerScreen(
                    api, session, preferredServer, ::setPreferred,
                    onOpenItem = { player = null; actions.openItem(it) },
                    onOpenPerson = { player = null; push(Screen.Person(it)) },
                ) { player = null }
            }
        }
    }
}

// ---- floating pill bottom nav — morphs like real Nuvio ------------------------
// At rest (top of page): wide pill, icons + labels, selected tab in a tall pill
// (Profile shows an avatar circle). While scrolling down it shrinks to an
// icons-only pill and labels fade out; scrolling back to top expands it again.
@Composable
private fun BottomNav(current: Screen, collapsed: Boolean, onSelect: (Screen) -> Unit) {
    val labelFraction by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (collapsed) 0f else 1f,
        animationSpec = androidx.compose.animation.core.tween(280),
        label = "dockLabels",
    )
    val sideInset by androidx.compose.animation.core.animateDpAsState(
        targetValue = if (collapsed) 74.dp else 14.dp,
        animationSpec = androidx.compose.animation.core.tween(280),
        label = "dockInset",
    )
    Box(
        Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp, top = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(50.dp),
            color = Color(0xFF1C1C1E).copy(alpha = 0.94f),
            shadowElevation = 12.dp,
            border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
            modifier = Modifier.padding(horizontal = sideInset).widthIn(max = 520.dp).fillMaxWidth(),
        ) {
            Row(
                Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                NavItem("Home", NavKind.Home, current is Screen.Home || current is Screen.Detail || current is Screen.Person || current is Screen.Browse || current is Screen.GenreBrowse, labelFraction, Modifier.weight(1f)) { onSelect(Screen.Home) }
                NavItem("Search", NavKind.Search, current is Screen.Search, labelFraction, Modifier.weight(1f)) { onSelect(Screen.Search) }
                NavItem("Library", NavKind.Library, current is Screen.Library, labelFraction, Modifier.weight(1f)) { onSelect(Screen.Library) }
                NavItem("Profile", NavKind.Profile, current is Screen.Profile, labelFraction, Modifier.weight(1f)) { onSelect(Screen.Profile) }
            }
        }
    }
}

enum class NavKind { Home, Search, Library, Profile }

@Composable
private fun NavItem(label: String, kind: NavKind, selected: Boolean, labelFraction: Float, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val tint = if (selected) Color.White else Color(0xFF969CA3)
    val fraction = labelFraction.coerceIn(0f, 1f)
    Column(
        modifier
            .clip(RoundedCornerShape(50.dp))
            .background(if (selected) Color.White.copy(alpha = 0.14f) else Color.Transparent)
            .clickable { onClick() }
            .padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (kind == NavKind.Profile && selected) {
            // Avatar circle (Nuvio shows the profile photo here when selected).
            Box(Modifier.size(30.dp).clip(CircleShape).background(Color(0xFFF5F7F8)), contentAlignment = Alignment.Center) {
                NavIcon(kind, Color(0xFF1C1C1E), iconSize = 20.dp)
            }
        } else {
            NavIcon(kind, tint, iconSize = (24f + 4f * fraction).dp)
        }
        if (fraction > 0.05f) {
            Box(Modifier.height((19f * fraction).dp), contentAlignment = Alignment.Center) {
                Text(
                    label, fontSize = 11.sp,
                    color = tint.copy(alpha = fraction),
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun NavIcon(kind: NavKind, tint: Color, iconSize: androidx.compose.ui.unit.Dp = 24.dp) {
    Canvas(Modifier.size(iconSize)) {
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
                drawLine(tint, Offset(w * 0.22f, h * 0.18f), Offset(w * 0.22f, h * 0.82f), sw)
                drawLine(tint, Offset(w * 0.42f, h * 0.18f), Offset(w * 0.42f, h * 0.82f), sw)
                drawLine(tint, Offset(w * 0.62f, h * 0.30f), Offset(w * 0.84f, h * 0.30f), sw)
                drawLine(tint, Offset(w * 0.62f, h * 0.48f), Offset(w * 0.84f, h * 0.48f), sw)
                drawLine(tint, Offset(w * 0.62f, h * 0.66f), Offset(w * 0.84f, h * 0.66f), sw)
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
private fun HomeScreen(api: HistreamApi, tick: Int, actions: NavActions, onScrolled: (Boolean) -> Unit) {
    var heroItems by remember(tick) { mutableStateOf<List<MediaItem>>(emptyList()) }
    var heroMeta by remember(tick) { mutableStateOf<Map<String, HeroMeta>>(emptyMap()) }
    var rows by remember(tick) { mutableStateOf<List<Triple<String, String, List<MediaItem>>>>(emptyList()) }
    var continueItems by remember(tick) { mutableStateOf<List<MediaItem>>(emptyList()) }
    var loading by remember(tick) { mutableStateOf(true) }
    var error by remember(tick) { mutableStateOf<String?>(null) }
    val homeScroll = rememberScrollState()
    ReportDockScroll(homeScroll, onScrolled)

    LaunchedEffect(tick) {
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
            val trending = results[0]
            heroItems = trending.filter { it.backdropPath != null && it.id != 0 }.take(6)
            continueItems = results[5]
            rows = listOf(
                Triple("Trending Now", "trending", trending),
                Triple("Popular Movies", "popular_movie", results[1]),
                Triple("Top Rated Series", "top_rated_tv", results[2]),
                Triple("Now Playing", "now_playing", results[3]),
                Triple("On The Air", "on_the_air", results[4]),
            )
            heroMeta = runCatching { api.heroMeta(heroItems) }.getOrDefault(emptyMap())
        } catch (e: Exception) {
            error = e.message
        }
        loading = false
    }

    if (loading) { LoadingBox("Loading your board…"); return }

    Column(Modifier.fillMaxSize().verticalScroll(homeScroll)) {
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
                val isPhone = maxWidth < 600.dp
                val heroH = when {
                    maxWidth >= 1200.dp -> (maxWidth * 0.42f).coerceIn(360.dp, 440.dp)
                    maxWidth >= 840.dp -> (maxWidth * 0.46f).coerceIn(340.dp, 420.dp)
                    maxWidth >= 600.dp -> (maxWidth * 0.58f).coerceIn(320.dp, 380.dp)
                    else -> (maxWidth * 0.95f).coerceIn(360.dp, 560.dp)
                }
                Box(Modifier.fillMaxWidth().height(heroH).clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))) {
                    HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
                        val item = heroItems[page]
                        AsyncImage(imgUrl(item.backdropPath, "w1280"), Modifier.fillMaxSize(), ContentScale.Crop)
                    }
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xFF0D0D0D).copy(alpha = 0.45f), MaterialTheme.colorScheme.background))))
                    val current = heroItems[pagerState.currentPage]
                    val meta = heroMeta["${current.mediaType}:${current.id}"]
                    Column(
                        Modifier.align(if (isPhone) Alignment.BottomCenter else Alignment.BottomStart)
                            .fillMaxWidth().padding(horizontal = if (isPhone) 24.dp else 32.dp, vertical = 28.dp)
                            .widthIn(max = if (isPhone) 560.dp else 720.dp),
                        horizontalAlignment = if (isPhone) Alignment.CenterHorizontally else Alignment.Start,
                    ) {
                        // TMDB logo artwork — no description text on Home (suite rule).
                        LogoArtwork(meta?.logoPath, current.title, Modifier.widthIn(max = 480.dp).fillMaxWidth(if (isPhone) 0.62f else 0.55f), height = 72.dp)
                        Spacer(Modifier.height(14.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MetaText(if (current.mediaType == "tv") "Series" else "Movie")
                            if (current.year.isNotBlank()) { MetaSep(); MetaText(current.year) }
                            if (!meta?.duration.isNullOrBlank()) { MetaSep(); MetaText(meta!!.duration) }
                            if (!meta?.cert.isNullOrBlank()) { MetaSep(); CertBadge(meta!!.cert) }
                            MetaSep(); TmdbScore(current.rating)
                        }
                        Spacer(Modifier.height(16.dp))
                        if (isPhone) {
                            PlayPill("View Details", Modifier.widthIn(max = 320.dp)) { actions.openItem(current) }
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                PlayPill("Play") { actions.playItem(current, current.season ?: 1, current.episode ?: 1, false) }
                                GhostPill("View Details") { actions.openItem(current) }
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            heroItems.forEachIndexed { idx, _ ->
                                val active = idx == pagerState.currentPage
                                Box(Modifier.height(8.dp).width(if (active) 32.dp else 8.dp).clip(RoundedCornerShape(50.dp))
                                    .background(if (active) Color.White else Color.White.copy(alpha = 0.35f))
                                    .clickable { /* dots are indicators */ })
                            }
                        }
                    }
                }
            }
        }
        if (error != null) {
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.padding(16.dp)) {
                Text("Couldn’t reach Simplex ($error). Check Profile and reopen Home.", Modifier.padding(16.dp), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (continueItems.isNotEmpty()) {
            SectionRow("Continue Watching", continueItems, actions.openItem,
                { actions.playItem(it, it.season ?: 1, it.episode ?: 1, false) }, landscape = true)
        }
        rows.forEach { (title, loader, items) ->
            val type = if (loader.endsWith("_tv") || loader == "on_the_air") "tv" else "movie"
            SectionRow(title, items, actions.openItem, { actions.playItem(it, it.season ?: 1, it.episode ?: 1, false) },
                onViewAll = { actions.openBrowse(title, loader, type) })
        }
        Spacer(Modifier.height(110.dp))
    }
}

// ---- Browse (view-all) ---------------------------------------------------------
@Composable
private fun BrowseScreen(api: HistreamApi, title: String, loader: String, type: String, onBack: () -> Unit, actions: NavActions, onScrolled: (Boolean) -> Unit) {
    var items by remember(loader) { mutableStateOf<List<MediaItem>>(emptyList()) }
    var loading by remember(loader) { mutableStateOf(true) }
    val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    ReportDockScrollGrid(gridState, onScrolled)
    LaunchedEffect(loader) {
        loading = true
        items = runCatching {
            when (loader) {
                "trending" -> api.trending("all")
                "popular_movie" -> api.popular("movie")
                "top_rated_tv" -> api.topRated("tv")
                "now_playing" -> api.nowPlaying()
                "on_the_air" -> api.onTheAir()
                else -> api.popular(type)
            }
        }.getOrDefault(emptyList())
        loading = false
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        BackRow(title, onBack)
        if (loading) LoadingBox()
        else if (items.isEmpty()) EmptyState("Nothing here", "Simplex returned no titles for this row.")
        else LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Adaptive(126.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            contentPadding = PaddingValues(bottom = 120.dp),
        ) {
            items(items, key = { "${it.mediaType}${it.id}" }) { item ->
                PosterCard(item, onOpen = actions.openItem, onPlay = { actions.playItem(it, 1, 1, false) }, width = 600.dp)
            }
        }
    }
}
