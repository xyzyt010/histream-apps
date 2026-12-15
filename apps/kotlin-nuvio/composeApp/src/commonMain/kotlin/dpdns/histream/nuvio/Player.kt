package dpdns.histream.nuvio

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/**
 * Player with ALL server switching inside it (never on Detail).
 * Servers come from the single Simplex catalogue (43 embeds/anime/encdec/self-hosted).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    api: HistreamApi,
    session: PlayerSession,
    preferredServerKey: String,
    onPreferredServer: (String) -> Unit,
    onClose: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var currentKey by remember(session) { mutableStateOf(session.server?.key ?: preferredServerKey) }
    var directUrl by remember(session) { mutableStateOf(session.directUrl) }
    var resolving by remember(session) { mutableStateOf(session.server?.key == "self-hosted") }
    var resolveError by remember(session) { mutableStateOf<String?>(null) }
    var showServers by remember { mutableStateOf(false) }
    val webUrl = remember(currentKey, directUrl, session) { directUrl ?: "" }

    fun resolveServer(server: EmbedServer, season: Int = session.season, episode: Int = session.episode) {
        currentKey = server.key
        onPreferredServer(server.key)
        showServers = false
        if (server.key == "self-hosted") {
            resolving = true; resolveError = null
            scope.launch {
                val found = runCatching { api.checkSelfHosted(session.item.title, session.item.id, session.item.mediaType) }.getOrNull()
                if (found != null) {
                    directUrl = found.streamUrl
                } else {
                    resolveError = "Not in your Simplex library yet."
                    directUrl = null
                }
                resolving = false
            }
        } else {
            directUrl = serverUrl(server, session.item.mediaType, session.item.id, season, episode, session.item.title, session.item.year, api.backend)
                .ifBlank { null }
        }
    }

    LaunchedEffect(session) {
        val srv = session.server ?: SERVERS.firstOrNull { it.key == currentKey }
        if (srv != null && srv.key != "self-hosted") resolveServer(srv, session.season, session.episode)
        else if (srv?.key == "self-hosted") resolveServer(srv)
        // record progress (guest cookie scoped)
        scope.launch { runCatching { api.postHistory(session.item.copy(progress = 5.0), session.season.takeIf { session.item.mediaType == "tv" }, session.episode.takeIf { session.item.mediaType == "tv" }) } }
    }

    val server = SERVERS.firstOrNull { it.key == currentKey }
    val epLabel = if (session.item.mediaType == "tv") "S${session.season} · E${session.episode}" else ""

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (resolving) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = Color.White)
                    Spacer(Modifier.height(12.dp))
                    Text("Checking your Simplex library…", color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp)
                }
            }
        } else if (!webUrl.isNullOrBlank()) {
            PlatformWebPlayer(webUrl, Modifier.fillMaxSize())
        } else {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyState("Nothing to play here", resolveError ?: "This server has no stream for this title. Pick another server below.")
            }
        }

        // Top gradient: back + title + server chip
        Box(
            Modifier.fillMaxWidth().height(120.dp).background(
                Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent))
            )
        )
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.55f), modifier = Modifier.size(44.dp).clickable { onClose() }) {
                Box(contentAlignment = Alignment.Center) { BackChevron(Color.White) }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(session.title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (epLabel.isNotEmpty()) Text(epLabel, color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
            }
            Surface(
                shape = PillShape, color = Color.White.copy(alpha = 0.92f),
                modifier = Modifier.clickable { showServers = true },
            ) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(server?.name ?: "Server", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                    Spacer(Modifier.width(6.dp))
                    Text("⌄", fontSize = 14.sp, color = Color.Black)
                }
            }
        }

        // Bottom gradient: server / external actions
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(110.dp).background(
                Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f)))
            )
        )
        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            GhostPill(server?.let { "Server · ${it.name}" } ?: "Servers", Modifier.weight(1f, fill = false)) { showServers = true }
            if (!webUrl.isNullOrBlank()) {
                GhostPill("Open externally", Modifier.weight(1f)) { openExternal(webUrl) }
            }
            Spacer(Modifier.weight(1f))
            Text(server?.quality ?: "", color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }

    if (showServers) {
        ModalBottomSheet(onDismissRequest = { showServers = false }, containerColor = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                Text("Choose server", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(
                    if (session.isAnime) "Anime servers first for this title · Simplex catalogue" else "Simplex catalogue · tap a server to switch instantly",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 520.dp).padding(bottom = 24.dp)) {
                    val ordered = serversFor(session.item.mediaType, session.isAnime)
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
