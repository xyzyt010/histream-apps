package dpdns.histream.nuvio

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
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

@Composable
fun PersonScreen(
    api: HistreamApi,
    personId: Int,
    onBack: () -> Unit,
    onOpenItem: (MediaItem) -> Unit,
    onPlay: (MediaItem, Int, Int, Boolean) -> Unit,
    onScrolled: (Boolean) -> Unit = {},
) {
    var person by remember(personId) { mutableStateOf<PersonInfo?>(null) }
    var error by remember(personId) { mutableStateOf<String?>(null) }
    var bioExpanded by remember(personId) { mutableStateOf(false) }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    ReportDockScrollList(listState, onScrolled)

    LaunchedEffect(personId) {
        try { person = api.person(personId) } catch (e: Exception) { error = e.message }
    }

    val p = person
    if (error != null && p == null) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            BackRow("Person", onBack)
            EmptyState("Couldn’t load this person", error ?: "Unknown error")
        }
        return
    }
    if (p == null) {
        Column(Modifier.fillMaxSize()) {
            BackRow("Person", onBack)
            LoadingBox("Loading…")
        }
        return
    }

    LazyColumn(Modifier.fillMaxSize(), state = listState) {
        item {
            Box(Modifier.fillMaxWidth()) {
                Box(
                    Modifier.fillMaxWidth().height(360.dp).background(
                        Brush.verticalGradient(listOf(Color(0xFF1A1A1A), MaterialTheme.colorScheme.background))
                    )
                )
                Surface(
                    shape = CircleShape, color = Color.Black.copy(alpha = 0.45f),
                    modifier = Modifier.align(Alignment.TopStart).padding(start = 12.dp, top = 12.dp).size(40.dp).clickable { onBack() },
                ) { Box(contentAlignment = Alignment.Center) { BackChevron(Color.White) } }
                Column(
                    Modifier.align(Alignment.BottomStart).padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.size(132.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)) {
                        AsyncImage(imgUrl(p.profilePath, "w500"), Modifier.fillMaxSize(), ContentScale.Crop)
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(p.name, fontSize = 28.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (p.knownFor.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(p.knownFor, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                // Right-aligned facts on wide screens
                Column(Modifier.align(Alignment.BottomEnd).padding(16.dp)) {
                    Text(personFacts(p).joinToString("\n"), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 19.sp)
                }
            }
        }
        if (p.biography.isNotBlank()) {
            item {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Text("Biography", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        p.biography, fontSize = 14.sp, lineHeight = 20.sp,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.92f),
                        maxLines = if (bioExpanded) Int.MAX_VALUE else 4, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable { bioExpanded = !bioExpanded },
                    )
                    if (!bioExpanded) {
                        Text("Read more", fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.clickable { bioExpanded = true }.padding(top = 4.dp))
                    }
                }
            }
        }
        item { SectionHeader("Filmography") }
        if (p.filmography.isEmpty()) {
            item { EmptyState("No credits yet", "This person has no film/TV credits listed.") }
        } else {
            item {
                // Grid inside the LazyColumn: fixed-height window so it composes lazily enough for typical filmographies.
                val rows = (p.filmography.size + 2) / 3
                Box(Modifier.fillMaxWidth().height((rows * 238).dp).padding(horizontal = 16.dp)) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        items(p.filmography) { item ->
                            PosterCard(item, onOpen = onOpenItem, onPlay = { onPlay(it, 1, 1, false) }, width = 600.dp)
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(120.dp)) }
    }
}

private fun personFacts(p: PersonInfo): List<String> = listOfNotNull(
    p.birthday.takeIf { it.isNotBlank() }?.let { "Born $it" },
    p.deathday.takeIf { it.isNotBlank() }?.let { "Died $it" },
    p.placeOfBirth.takeIf { it.isNotBlank() }?.let { it },
)
