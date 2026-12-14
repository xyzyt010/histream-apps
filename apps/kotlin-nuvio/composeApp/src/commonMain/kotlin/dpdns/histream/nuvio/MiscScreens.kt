package dpdns.histream.nuvio

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// ---- Search / Discover --------------------------------------------------------
@Composable
fun SearchScreen(api: HistreamApi, actions: NavActions) {
    var query by remember { mutableStateOf("") }
    var mediaType by remember { mutableStateOf("movie") }
    var genre by remember { mutableStateOf("") }
    var genreList by remember { mutableStateOf<List<Pair<Int, String>>>(emptyList()) }
    var items by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var page by remember { mutableIntStateOf(1) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(mediaType) {
        genreList = runCatching { api.genres(mediaType) }.getOrDefault(emptyList())
    }
    LaunchedEffect(query, mediaType, genre) {
        loading = true; error = null; page = 1
        try {
            items = if (query.isNotBlank()) {
                delay(350)
                api.search(query.trim()).filter { it.mediaType == mediaType }
            } else {
                api.discover(mediaType, genre)
            }
        } catch (e: Exception) { error = e.message }
        loading = false
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(16.dp))
        // expanding-pill search (Nuvio): long rounded field, white border on focus
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search movies & series…", color = MaterialTheme.colorScheme.onSurfaceVariant) },
            leadingIcon = { Text("⌕", fontSize = 20.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) },
            trailingIcon = {
                if (query.isNotEmpty()) Text("✕", fontSize = 16.sp, modifier = Modifier.clickable { query = "" }.padding(8.dp))
            },
            singleLine = true,
            shape = RoundedCornerShape(50.dp),
            modifier = Modifier.fillMaxWidth().widthIn(max = 640.dp),
        )
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            SegPill("Movies", mediaType == "movie") { mediaType = "movie" }
            SegPill("Series", mediaType == "tv") { mediaType = "tv" }
            if (query.isNotBlank()) {
                Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)) {
                    Text("“${query.trim()}”", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFCBBcff), modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp))
                }
            }
        }
        if (query.isBlank() && genreList.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(genreList) { (gid, gname) ->
                    val selected = genre == gid.toString()
                    Surface(
                        shape = RoundedCornerShape(50.dp),
                        color = if (selected) Color.White else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.clickable { genre = if (selected) "" else gid.toString() },
                    ) {
                        Text(gname, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (selected) Color.Black else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        when {
            loading -> LoadingBox()
            error != null -> Text(error!!, color = MaterialTheme.colorScheme.error)
            items.isEmpty() -> Text("Nothing found. Try the other tab or a different spelling.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(24.dp))
            else -> LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 132.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(items, key = { "${it.id}-${it.mediaType}-${it.title.hashCode()}" }) { item ->
                    PosterCard(item, actions.openItem, { actions.playItem(it, 1, 1) }, Modifier.fillMaxWidth(), width = 1000.dp)
                }
                if (query.isNotBlank()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Box(Modifier.fillMaxWidth().padding(vertical = 18.dp), contentAlignment = Alignment.Center) {
                            GhostPill("Load more") {
                                scope.launch {
                                    val next = ++page
                                    runCatching { api.search(query.trim(), next) }.getOrNull()?.let { more ->
                                        items = items + more.filter { it.mediaType == mediaType }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(100.dp))
    }
}

@Composable
private fun SegPill(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) Color.White else MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.clickable { onClick() },
    ) {
        Text(label, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (selected) Color.Black else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp))
    }
}

// ---- Library ------------------------------------------------------------------
@Composable
fun LibraryScreen(api: HistreamApi, actions: NavActions, backendTick: Int) {
    var history by remember(backendTick) { mutableStateOf<List<MediaItem>>(emptyList()) }
    var watchlist by remember(backendTick) { mutableStateOf<List<MediaItem>>(emptyList()) }
    var loading by remember(backendTick) { mutableStateOf(true) }
    var refresh by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(backendTick, refresh) {
        loading = true
        history = runCatching { api.history() }.getOrDefault(emptyList())
        watchlist = runCatching { api.watchlist() }.getOrDefault(emptyList())
        loading = false
    }

    if (loading) { LoadingBox("Loading library…"); return }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
        Spacer(Modifier.height(20.dp))
        Text("LIBRARY", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFCBBcff), letterSpacing = 2.sp)
        Text("Continue & saved", fontSize = 32.sp, fontWeight = FontWeight.ExtraBold)
        Text(
            "Synced with your histream / simplex account (guest cookie on this device if you haven’t signed in).",
            color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp,
        )
        Spacer(Modifier.height(22.dp))
        Text("Continue Watching", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        if (history.isEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text("Nothing here yet — press Play on anything and it will show up.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        history.forEach { h ->
            val pct = if (h.duration != null && h.duration!! > 0) ((h.progress ?: 0.0) / h.duration!!).toFloat().coerceIn(0f, 1f) else 0f
            Surface(
                shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp).clickable { actions.openItem(h) },
            ) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    AsyncImage(imgUrl(h.posterPath, "w185"), Modifier.width(52.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(8.dp)))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(h.title, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            buildString {
                                if (h.season != null) append("S${h.season} E${h.episode ?: 1} · ")
                                append(fmtLeft((h.duration ?: 0.0) - (h.progress ?: 0.0)))
                            },
                            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(8.dp))
                        Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(50.dp)).background(Color.White.copy(alpha = 0.15f))) {
                            Box(Modifier.fillMaxHeight().fillMaxWidth(pct).clip(RoundedCornerShape(50.dp)).background(Color.White))
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Button(
                        onClick = { actions.playItem(h, h.season ?: 1, h.episode ?: 1) },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                    ) { Text("▶ Resume", fontWeight = FontWeight.Bold) }
                    Spacer(Modifier.width(8.dp))
                    TextButton(onClick = {
                        scope.launch { runCatching { api.deleteHistory(h) }; refresh++ }
                    }) { Text("Remove", color = MaterialTheme.colorScheme.error) }
                }
            }
        }
        Spacer(Modifier.height(28.dp))
        Text("Library (Watchlist)", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        if (watchlist.isEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text("Tap ✓ on any title to save it here.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        watchlist.forEach { w ->
            Surface(
                shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp).clickable { actions.openItem(w) },
            ) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    AsyncImage(imgUrl(w.posterPath, "w185"), Modifier.width(52.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(8.dp)))
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(w.title, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${if (w.mediaType == "tv") "Series" else "Movie"}${if (w.year.isNotEmpty()) " · ${w.year}" else ""}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.weight(1f))
                    Surface(shape = RoundedCornerShape(6.dp), color = Color.White.copy(alpha = 0.14f)) {
                        Text("Saved", fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp))
                    }
                }
            }
        }
        Spacer(Modifier.height(120.dp))
    }
}

// ---- Profile: backend, MDBList, account, addons, about ------------------------
@Composable
fun ProfileScreen(
    api: HistreamApi,
    http: CookieHttp,
    store: KeyValueStore,
    addons: List<AddonState>,
    onAddonsChanged: (List<AddonState>) -> Unit,
    preferredServer: String,
    setPreferredServer: (String) -> Unit,
    backendTick: Int,
    onBackendChanged: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var backend by remember { mutableStateOf(api.backend) }
    var customBackend by remember { mutableStateOf("") }
    var mdbKey by remember { mutableStateOf(store.get("mdblist_key") ?: "") }
    var mdbMsg by remember { mutableStateOf<String?>(null) }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var accountUser by remember(backendTick) { mutableStateOf<String?>(null) }
    var accountMsg by remember { mutableStateOf<String?>(null) }
    var addonDraft by remember { mutableStateOf("") }
    var addonMsg by remember { mutableStateOf<String?>(null) }
    var manifests by remember { mutableStateOf<Map<String, AddonManifest>>(emptyMap()) }

    LaunchedEffect(backendTick) { accountUser = runCatching { api.me() }.getOrNull() }
    LaunchedEffect(addons) {
        for (a in addons) {
            runCatching { fetchManifest(http, a.url) }.getOrNull()?.let { m ->
                manifests = manifests + (a.url to m)
            }
        }
    }

    fun applyBackend(url: String) {
        val u = url.trim().trimEnd('/')
        if (!u.startsWith("http://") && !u.startsWith("https://")) { accountMsg = "Enter a valid http(s) backend URL."; return }
        api.backend = u
        backend = u
        accountMsg = "Backend set to $u — data will reload."
        onBackendChanged()
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
        Spacer(Modifier.height(20.dp))
        Text("PROFILE", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFCBBcff), letterSpacing = 2.sp)
        Text("Settings & addons", fontSize = 32.sp, fontWeight = FontWeight.ExtraBold)
        Text("One account and library for histream + simplex. Switch backend if one is down — both serve the same catalogue.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp, lineHeight = 20.sp)

        ProfileCard("Backend") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BackendChip("histream", backend == "https://histream.dpdns.org") { applyBackend("https://histream.dpdns.org") }
                BackendChip("simplex", backend == "https://simplex.yellod.dpdns.org") { applyBackend("https://simplex.yellod.dpdns.org") }
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(customBackend, { customBackend = it }, placeholder = { Text("Custom backend URL") }, singleLine = true, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp))
                Spacer(Modifier.width(10.dp))
                GhostPill("Use custom") { applyBackend(customBackend) }
            }
            Spacer(Modifier.height(8.dp))
            Text("Current: $backend", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        ProfileCard("Ratings — MDBList") {
            Text(
                "One MDBList call fills every score on a title page: IMDb, TMDB, Rotten Tomatoes (critics + audience), Metacritic, Letterboxd, Trakt, RogerEbert.com and more — each with its official logo and a link to the source. Get a free key at mdblist.com → Preferences → API (1,000 req/day). The key stays on this device only.",
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 19.sp,
            )
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    mdbKey, { mdbKey = it }, placeholder = { Text("MDBList API key") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(), modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp),
                )
                Spacer(Modifier.width(10.dp))
                Button(
                    onClick = {
                        if (mdbKey.isBlank()) store.remove("mdblist_key") else store.put("mdblist_key", mdbKey.trim())
                        mdbMsg = if (mdbKey.isBlank()) "MDBList key removed." else "MDBList key saved — open any title to see all agency scores."
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                ) { Text("Save key", fontWeight = FontWeight.Bold) }
            }
            mdbMsg?.let {
                Spacer(Modifier.height(10.dp))
                Surface(shape = RoundedCornerShape(10.dp), color = Color(0xFF6DBB00).copy(alpha = 0.16f)) {
                    Text(it, fontSize = 13.sp, color = Color(0xFFCDEEA4), modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp))
                }
            }
        }

        ProfileCard("Account") {
            if (accountUser != null) {
                Surface(shape = RoundedCornerShape(10.dp), color = Color(0xFF6DBB00).copy(alpha = 0.16f)) {
                    Text("Signed in as $accountUser — Continue Watching + Library sync across histream, simplex and this app.", fontSize = 13.sp, color = Color(0xFFCDEEA4), modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp))
                }
            } else {
                Text("No email needed — pick a username. Without an account this device uses a guest identity.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 19.sp)
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(username, { username = it }, placeholder = { Text("Username") }, singleLine = true, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp))
                    Spacer(Modifier.width(10.dp))
                    OutlinedTextField(password, { password = it }, placeholder = { Text("Password") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp))
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            scope.launch {
                                try { accountUser = api.login(username, password, false); accountMsg = "Signed in." }
                                catch (e: Exception) { accountMsg = e.message }
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                    ) { Text("Sign in", fontWeight = FontWeight.Bold) }
                    GhostPill("Create account") {
                        scope.launch {
                            try { accountUser = api.login(username, password, true); accountMsg = "Account created — welcome!" }
                            catch (e: Exception) { accountMsg = e.message }
                        }
                    }
                }
            }
            accountMsg?.let {
                Spacer(Modifier.height(10.dp))
                Text(it, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        ProfileCard("Addons") {
            Text(
                "Any Stremio-compatible addon works — paste its manifest URL. Catalogs become rows on Home; stream addons merge into the Streams list on every title page, next to the histream server dropdown. Install only addons you trust, for content you own or are authorised to access.",
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 19.sp,
            )
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(addonDraft, { addonDraft = it }, placeholder = { Text("https://…/manifest.json") }, singleLine = true, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp))
                Spacer(Modifier.width(10.dp))
                Button(
                    onClick = {
                        scope.launch {
                            try {
                                val url = normalizeAddonUrl(addonDraft)
                                val m = fetchManifest(http, url)
                                if (addons.any { it.url == url }) {
                                    addonMsg = "“${m.name}” is already installed."
                                } else {
                                    onAddonsChanged(addons + AddonState(url, true))
                                    addonDraft = ""
                                    addonMsg = "Installed “${m.name}” v${m.version}."
                                }
                            } catch (e: Exception) {
                                addonMsg = "Couldn’t read that manifest (${e.message}). Paste a full addon URL ending in /manifest.json."
                            }
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                ) { Text("Install", fontWeight = FontWeight.Bold) }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "Cinemeta" to CINEMETA_BASE,
                    "Public Domain Movies" to "https://publicdomainmovies.pages.dev/manifest.json",
                    "WatchHub" to "https://watchhub.strem.io/manifest.json",
                ).forEach { (name, url) ->
                    Surface(shape = RoundedCornerShape(50.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.clickable { addonDraft = url }) {
                        Text("+ $name", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp))
                    }
                }
            }
            addonMsg?.let {
                Spacer(Modifier.height(10.dp))
                Text(it, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(14.dp))
            addons.forEach { a ->
                val m = manifests[a.url]
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (m?.logo != null) {
                        AsyncImage(m.logo, Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)))
                    } else {
                        Box(Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                            Text("H", fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onPrimary)
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(m?.name ?: a.url, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            m?.let { "${it.version} · ${it.resources.joinToString(", ")} · ${a.url}" } ?: a.url,
                            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Switch(checked = a.enabled, onCheckedChange = { on -> onAddonsChanged(addons.map { if (it.url == a.url) it.copy(enabled = on) else it }) })
                    Spacer(Modifier.width(6.dp))
                    TextButton(onClick = { onAddonsChanged(addons.filter { it.url != a.url }) }) { Text("Remove", color = MaterialTheme.colorScheme.error) }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            }
        }

        ProfileCard("About") {
            Text(
                "histream (Nuvio style) — Kotlin/Compose edition for Android & desktop, powered by the same histream/simplex TMDB backend, 16-server catalogue and self-hosted library as the web apps. Sister apps: React (Stremio style) and Histream One (Slint + Skia native). This app hosts no media; playback comes from the servers/addons you configure.",
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 19.sp,
            )
        }
        Spacer(Modifier.height(120.dp))
    }
}

@Composable
private fun ProfileCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
    ) {
        Column(Modifier.padding(20.dp)) {
            Text(title, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun BackendChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(50.dp),
        color = if (selected) Color.White else MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.clickable { onClick() },
    ) {
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (selected) Color.Black else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
    }
}

// ---- Player -------------------------------------------------------------------
@Composable
fun PlayerScreen(api: HistreamApi, session: PlayerSession, preferredServer: String, setPreferredServer: (String) -> Unit, onClose: () -> Unit) {
    var server by remember(session) { mutableStateOf(session.server ?: SERVERS.firstOrNull { it.key == preferredServer } ?: SERVERS[0]) }
    val url = if (session.mode == "direct") session.directUrl ?: "" else
        serverUrl(server, session.item.mediaType, session.item.id, session.season, session.episode, session.item.title, session.item.year, api.backend)

    LaunchedEffect(session, server.key) {
        runCatching { api.postHistory(session.item, session.season, session.episode) }
    }

    Column(Modifier.fillMaxSize().background(Color.Black)) {
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)).clickable { onClose() },
                contentAlignment = Alignment.Center,
            ) { Text("←", fontSize = 20.sp, color = Color.White) }
            Column(Modifier.weight(1f)) {
                Text(session.title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (session.mode == "direct") "Direct Play" else "Server · ${server.name}",
                    fontSize = 12.sp, color = Color(0xFF969CA3),
                )
            }
            if (session.mode == "embed") {
                var expanded by remember { mutableStateOf(false) }
                Box {
                    OutlinedButton(onClick = { expanded = true }, shape = RoundedCornerShape(10.dp)) {
                        Text("${server.name} ▾", color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        serversFor(session.item.mediaType).filter { it.key != "self-hosted" }.forEach { s ->
                            DropdownMenuItem(text = { Text(s.name) }, onClick = {
                                server = s; setPreferredServer(s.key); expanded = false
                            })
                        }
                    }
                }
            }
            if (url.isNotEmpty()) {
                GhostPill("Open externally ↗") { openExternal(url) }
            }
        }
        if (url.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("No playable URL for this selection.\nSwitch server above, or use Open externally.", color = Color(0xFF969CA3), modifier = Modifier.padding(24.dp))
            }
        } else {
            PlatformWebPlayer(url, Modifier.weight(1f).fillMaxWidth())
        }
    }
}
