package dpdns.histream.nuvio

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// ---- Search -------------------------------------------------------------------
@Composable
fun SearchScreen(api: HistreamApi, actions: NavActions, onScrolled: (Boolean) -> Unit = {}) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var searched by remember { mutableStateOf(false) }
    val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    ReportDockScrollGrid(gridState, onScrolled)

    LaunchedEffect(query) {
        val q = query.trim()
        if (q.length < 2) { results = emptyList(); searched = false; return@LaunchedEffect }
        delay(280)
        // Fast preview first, then full results replace it (Simplex smart search).
        val fast = runCatching { api.smartSearch(q, fast = true) }.getOrDefault(emptyList())
        if (fast.isNotEmpty()) results = fast
        val full = runCatching { api.smartSearch(q) }.getOrDefault(emptyList())
        if (full.isNotEmpty()) results = full
        searched = true
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(14.dp))
        Text("Search", fontSize = 32.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(14.dp))
        OutlinedTextField(
            value = query, onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Movies, series, people…") },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.outline,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
            ),
        )
        Spacer(Modifier.height(10.dp))
        if (query.trim().length < 2) {
            Text("Try a title or an actor’s name.", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else if (searched && results.isEmpty()) {
            EmptyState("No results", "Nothing matched “${query.trim()}” on Simplex.")
        } else {
            val people = results.filter { it.mediaType == "person" }
            val titles = results.filter { it.mediaType != "person" }
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Adaptive(126.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                contentPadding = PaddingValues(bottom = 120.dp),
            ) {
                if (titles.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) { Text("Titles", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(vertical = 6.dp)) }
                }
                items(titles, key = { "${it.mediaType}${it.id}" }) { item ->
                    PosterCard(item, onOpen = actions.openItem, onPlay = { actions.playItem(it, 1, 1, false) }, width = 600.dp)
                }
                if (people.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) { Text("People", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(vertical = 6.dp)) }
                }
                items(people, key = { "p${it.id}" }) { item ->
                    Column(Modifier.clickable { actions.openPerson(item.id) }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(110.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)) {
                            AsyncImage(imgUrl(item.posterPath, "w500"), Modifier.fillMaxSize(), ContentScale.Crop)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(item.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Person", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

// ---- Library ------------------------------------------------------------------
@Composable
fun LibraryScreen(api: HistreamApi, actions: NavActions, tick: Int, onScrolled: (Boolean) -> Unit = {}) {
    var watchlist by remember(tick) { mutableStateOf<List<MediaItem>>(emptyList()) }
    var history by remember(tick) { mutableStateOf<List<MediaItem>>(emptyList()) }
    var loading by remember(tick) { mutableStateOf(true) }
    val libScroll = rememberScrollState()
    ReportDockScroll(libScroll, onScrolled)

    LaunchedEffect(tick) {
        loading = true
        watchlist = runCatching { api.watchlist() }.getOrDefault(emptyList())
        history = runCatching { api.history() }.getOrDefault(emptyList())
        loading = false
    }

    Column(Modifier.fillMaxSize().verticalScroll(libScroll).padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(14.dp))
        Text("Library", fontSize = 32.sp, fontWeight = FontWeight.Bold)
        if (loading) {
            LoadingBox("Loading your library…")
        } else {
            if (history.isNotEmpty()) {
                SectionRow("Continue Watching", history, actions.openItem, { actions.playItem(it, it.season ?: 1, it.episode ?: 1, false) }, landscape = true)
            }
            if (watchlist.isNotEmpty()) {
                SectionHeader("Saved")
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(126.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(max = 900.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    items(watchlist, key = { "${it.mediaType}${it.id}" }) { item ->
                        PosterCard(item, onOpen = actions.openItem, onPlay = { actions.playItem(it, 1, 1, false) }, width = 600.dp)
                    }
                }
            }
            if (watchlist.isEmpty() && history.isEmpty()) {
                Spacer(Modifier.height(18.dp))
                EmptyState("Nothing here yet", "Titles you save with + and keep watching will show up here — synced to your Simplex account.")
            }
        }
        Spacer(Modifier.height(120.dp))
    }
}

// ---- Discover (genre browse opened from detail genre chips) ------------------
@Composable
fun DiscoverScreen(api: HistreamApi, type: String, genreId: Int, genreName: String, onBack: () -> Unit, actions: NavActions, onScrolled: (Boolean) -> Unit = {}) {
    var items by remember(type, genreId) { mutableStateOf<List<MediaItem>>(emptyList()) }
    var loading by remember(type, genreId) { mutableStateOf(true) }
    val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    ReportDockScrollGrid(gridState, onScrolled)
    LaunchedEffect(type, genreId) {
        loading = true
        items = runCatching {
            (if (type == "tv") api.list("discover_tv", mapOf("with_genres" to genreId.toString(), "page" to "1"), "tv")
            else api.list("discover_movies", mapOf("with_genres" to genreId.toString(), "page" to "1"), "movie"))
        }.getOrDefault(emptyList())
        loading = false
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        BackRow(genreName, onBack)
        if (loading) LoadingBox()
        else if (items.isEmpty()) EmptyState("No titles", "No $genreName titles came back from Simplex.")
        else LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Adaptive(126.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            contentPadding = PaddingValues(bottom = 120.dp),
        ) {
            items(items, key = { it.id }) { item ->
                PosterCard(item, onOpen = actions.openItem, onPlay = { actions.playItem(it, 1, 1, false) }, width = 600.dp)
            }
        }
    }
}

// ---- Profile / Settings --------------------------------------------------------
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    api: HistreamApi,
    store: KeyValueStore,
    preferredServer: String,
    onPreferredServer: (String) -> Unit,
    onDataChanged: () -> Unit,
    onScrolled: (Boolean) -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    var username by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(true) }
    var nameField by remember { mutableStateOf("") }
    var passField by remember { mutableStateOf("") }
    var authMsg by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var showServers by remember { mutableStateOf(false) }
    var updateMsg by remember { mutableStateOf<String?>(null) }
    var checkingUpdate by remember { mutableStateOf(false) }

    fun refreshMe() {
        scope.launch {
            username = runCatching { api.me() }.getOrNull()
            checking = false
        }
    }
    LaunchedEffect(Unit) { refreshMe() }

    val currentServer = SERVERS.firstOrNull { it.key == preferredServer } ?: SERVERS.first()
    val profileScroll = rememberScrollState()
    ReportDockScroll(profileScroll, onScrolled)

    Column(Modifier.fillMaxSize().verticalScroll(profileScroll).padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(14.dp))
        Text("Profile", fontSize = 32.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text("One Simplex account for all your apps.", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(18.dp))

        // Account card
        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(48.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                        Text((username?.firstOrNull()?.uppercase() ?: "?"), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(if (checking) "Checking…" else username ?: "Guest", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text(if (username != null) "Signed in on Simplex" else "Library syncs as a guest", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (username == null && !checking) {
                    Spacer(Modifier.height(14.dp))
                    OutlinedTextField(nameField, { nameField = it }, Modifier.fillMaxWidth(), label = { Text("Username") }, singleLine = true, shape = RoundedCornerShape(12.dp))
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(passField, { passField = it }, Modifier.fillMaxWidth(), label = { Text("Password") }, singleLine = true,
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(), shape = RoundedCornerShape(12.dp))
                    if (authMsg != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(authMsg!!, fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PlayPill(if (busy) "…" else "Sign in", Modifier.weight(1f)) {
                            busy = true; authMsg = null
                            scope.launch {
                                runCatching { api.login(nameField.trim(), passField, register = false) }
                                    .onSuccess { username = it; onDataChanged() }
                                    .onFailure { authMsg = it.message }
                                busy = false
                            }
                        }
                        GhostPill("Create account", Modifier.weight(1f)) {
                            busy = true; authMsg = null
                            scope.launch {
                                runCatching { api.login(nameField.trim(), passField, register = true) }
                                    .onSuccess { username = it; onDataChanged() }
                                    .onFailure { authMsg = it.message }
                                busy = false
                            }
                        }
                    }
                } else if (username != null) {
                    Spacer(Modifier.height(14.dp))
                    GhostPill("Sign out", Modifier.fillMaxWidth()) {
                        scope.launch {
                            runCatching { httpRequest("POST", "${api.backend}/api/auth/logout") }
                            username = null; onDataChanged()
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        // Backend card (fixed Simplex)
        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp)) {
                Text("Backend", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(api.backend, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                Text("Simplex only — catalog, servers, library and account all come from here.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Spacer(Modifier.height(16.dp))
        // Preferred server
        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth().clickable { showServers = true }) {
            Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Preferred server", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text("${currentServer.name} | ${currentServer.quality}", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("Change", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Spacer(Modifier.height(16.dp))
        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp)) {
                Text("App", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text("Simplex Nuvio v$APP_VERSION | Android", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Ad blocking is always on in the player (requests, popups and overlays).", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (updateMsg != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(updateMsg!!, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(12.dp))
                GhostPill(if (checkingUpdate) "Checking…" else "Check for updates", Modifier.fillMaxWidth()) {
                    if (!checkingUpdate) {
                        checkingUpdate = true; updateMsg = null
                        scope.launch {
                            val resp = runCatching {
                                httpRequest("GET", "https://api.github.com/repos/$UPDATE_REPO/releases/latest",
                                    mapOf("Accept" to "application/vnd.github+json", "User-Agent" to "SimplexNuvio/$APP_VERSION"))
                            }.getOrNull()
                            val tag = resp?.takeIf { it.status in 200..299 }?.let { r ->
                                runCatching { kotlinx.serialization.json.Json.parseToJsonElement(r.text).o()?.s("tag_name") }.getOrNull()
                            }
                            if (tag == null) {
                                updateMsg = "Couldn’t check for updates right now."
                            } else {
                                val latest = tag.trimStart('v')
                                if (latest == APP_VERSION) {
                                    updateMsg = "You’re on the latest version (v$APP_VERSION)."
                                } else {
                                    updateMsg = "Update available: $tag — opening the release page."
                                    openExternal("https://github.com/$UPDATE_REPO/releases/latest")
                                }
                            }
                            checkingUpdate = false
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp)) {
                Text("Data", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text("Resets the guest session on this device. Your Simplex account library is untouched.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                GhostPill("Reset guest session", Modifier.fillMaxWidth()) {
                    store.remove("cookies::${urlHost(api.backend)}")
                    store.remove("preferred_server")
                    onDataChanged()
                }
            }
        }
        Spacer(Modifier.height(120.dp))
    }

    if (showServers) {
        ModalBottomSheet(onDismissRequest = { showServers = false }, containerColor = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                Text("Preferred server", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("Used when you tap Play. You can still switch inside the player.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxWidth().heightIn(max = 520.dp).padding(bottom = 24.dp)) {
                    items(SERVERS.sortedBy { it.priority }, key = { it.key }) { srv ->
                        val selected = srv.key == preferredServer
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                .background(if (selected) Color.White.copy(alpha = 0.13f) else Color.Transparent)
                                .clickable { onPreferredServer(srv.key); showServers = false }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(srv.name, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                if (srv.description.isNotBlank()) Text(srv.description, fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (selected) Text("✓", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
            }
        }
    }
}
