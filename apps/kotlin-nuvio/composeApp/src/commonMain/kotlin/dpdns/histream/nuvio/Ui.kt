package dpdns.histream.nuvio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
fun AsyncImage(url: String?, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Crop, placeholderBg: Boolean = true) {
    var bmp by remember(url) { mutableStateOf(ImageCache.map[url]) }
    LaunchedEffect(url) {
        if (!url.isNullOrBlank() && bmp == null) {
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
    Box(modifier.then(if (placeholderBg) Modifier.background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)) else Modifier)) {
        bmp?.let { Image(it, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = contentScale) }
    }
}

/** Clean TMDB title-logo artwork (Fit, transparent) — falls back to nothing when no logo. */
@Composable
fun LogoArtwork(logoPath: String?, fallbackTitle: String, modifier: Modifier = Modifier, height: Dp = 72.dp, darkText: Boolean = false) {
    if (!logoPath.isNullOrBlank()) {
        AsyncImage(imgUrl(logoPath, "w500"), modifier.height(height).fillMaxWidth(), ContentScale.Fit, placeholderBg = false)
    } else {
        Text(
            fallbackTitle, modifier = modifier,
            fontSize = if (height > 60.dp) 34.sp else 26.sp, lineHeight = 38.sp,
            fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center,
            color = if (darkText) Color.Black else Color.White,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Simple proper TMDB score: official TMDB logo + plain numeric score. */
@Composable
fun TmdbScore(rating: Double?, modifier: Modifier = Modifier, iconHeight: Dp = 18.dp, textSize: Int = 14) {
    if (rating == null || rating <= 0) return
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        PlatformRatingIcon("tmdb", iconHeight)
        Spacer(Modifier.width(5.dp))
        Text(fmtScore(rating), fontSize = textSize.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
    }
}

fun fmtScore(r: Double): String = String.format(java.util.Locale.US, "%.1f", r)

@Composable
fun CertBadge(cert: String, modifier: Modifier = Modifier) {
    if (cert.isBlank()) return
    Box(
        modifier.clip(RoundedCornerShape(6.dp)).border(1.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(cert, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
    }
}

@Composable
fun MetaText(text: String, modifier: Modifier = Modifier) {
    if (text.isBlank()) return
    Text(text, modifier = modifier, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.92f))
}

/** Straight pipe separator between meta items (suite rule — never dots). */
@Composable
fun MetaSep() {
    Text("|", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.55f))
}

@Composable
fun PosterCard(
    item: MediaItem,
    onOpen: (MediaItem) -> Unit,
    onPlay: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 126.dp,
) {
    var hovered by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier.then(if (width >= 500.dp) Modifier.fillMaxWidth() else Modifier.width(width))
            .hoverable(interaction, enabled = true)
            .clickable(interactionSource = interaction, indication = null) { onOpen(item) },
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(PosterShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            AsyncImage(imgUrl(item.posterPath, "w500"), Modifier.fillMaxSize())
            if (hovered) {
                Box(
                    Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.42f)).clickable { onPlay(item) },
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(shape = CircleShape, color = Color.White.copy(alpha = 0.94f), modifier = Modifier.size(52.dp)) {
                        Box(contentAlignment = Alignment.Center) { PlayTriangle(18.dp, Color.Black) }
                    }
                }
            }
        }
        Spacer(Modifier.height(7.dp))
        Text(item.title, fontSize = 14.sp, fontWeight = FontWeight.Normal, color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1, overflow = TextOverflow.Ellipsis, lineHeight = 18.sp)
        val sub = buildString {
            if (item.mediaType == "person") append("Person")
            else if (item.year.isNotEmpty()) append(item.year)
            if (item.season != null) { if (isNotEmpty()) append(" | "); append("S${item.season} E${item.episode ?: 1}") }
            if (item.character.isNotEmpty()) { if (isNotEmpty()) append(" | "); append(item.character) }
        }
        if (sub.isNotEmpty()) {
            Text(sub, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    LaunchedEffect(interaction) {
        interaction.interactions.collect {
            hovered = it is androidx.compose.foundation.interaction.HoverInteraction.Enter ||
                (it !is androidx.compose.foundation.interaction.HoverInteraction.Exit && hovered)
        }
    }
}

/** Nuvio Continue-Watching landscape card: art, title/year bottom-left, time-left badge, progress pill. */
@Composable
fun LandscapeCard(item: MediaItem, onOpen: (MediaItem) -> Unit, onPlay: (MediaItem) -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.width(206.dp).aspectRatio(16f / 9f).clip(PosterShape)
            .clickable { onOpen(item) },
    ) {
        AsyncImage(imgUrl(item.backdropPath ?: item.posterPath, "w780"), Modifier.fillMaxSize(), ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)))))
        val left = item.duration?.let { fmtLeft(it - (item.progress ?: it)) } ?: ""
        if (left.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(4.dp), color = Color.Black.copy(alpha = 0.62f),
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
            ) {
                Text(left, Modifier.padding(horizontal = 6.dp, vertical = 2.dp), fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            }
        }
        Column(Modifier.align(Alignment.BottomStart).padding(10.dp)) {
            Text(
                (if (item.mediaType == "tv") "SERIES" else "MOVIE") +
                    (if (item.season != null) " | S${item.season} E${item.episode ?: 1}" else ""),
                fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.85f),
            )
            Text(item.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (item.year.isNotEmpty()) Text(item.year, fontSize = 11.sp, color = Color.White.copy(alpha = 0.8f))
        }
        // click-to-play affordance stays on the whole card via long press handled by caller screens; tap opens detail (Nuvio behaviour)
        if (item.duration != null && item.duration!! > 0 && item.progress != null) {
            val pct = (item.progress / item.duration).toFloat().coerceIn(0f, 1f)
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 9.dp, vertical = 4.dp).height(3.dp).clip(RoundedCornerShape(50.dp)).background(Color.Black.copy(alpha = 0.35f))) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(pct).clip(RoundedCornerShape(50.dp)).background(Color.White))
            }
        }
    }
}

@Composable
fun SectionHeader(title: String, onViewAll: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f), fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onBackground)
        if (onViewAll != null) {
            Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.size(40.dp).clickable { onViewAll() }) {
                Box(contentAlignment = Alignment.Center) {
                    Canvas(Modifier.size(18.dp)) {
                        val w = size.width; val h = size.height; val sw = 2.dp.toPx()
                        drawLine(Color(0xFF969CA3), Offset(w * 0.36f, h * 0.22f), Offset(w * 0.66f, h * 0.5f), sw)
                        drawLine(Color(0xFF969CA3), Offset(w * 0.66f, h * 0.5f), Offset(w * 0.36f, h * 0.78f), sw)
                    }
                }
            }
        }
    }
}

@Composable
fun SectionRow(
    title: String,
    items: List<MediaItem>,
    onOpen: (MediaItem) -> Unit,
    onPlay: (MediaItem) -> Unit,
    onViewAll: (() -> Unit)? = null,
    landscape: Boolean = false,
) {
    if (items.isEmpty()) return
    Column(Modifier.fillMaxWidth()) {
        SectionHeader(title, onViewAll)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(items) { item ->
                if (landscape) LandscapeCard(item, onOpen, onPlay) else PosterCard(item, onOpen, onPlay)
            }
        }
    }
}

/** Clickable cast card — opens the full Person screen. */
@Composable
fun CastCard(entry: CastEntry, onOpen: (CastEntry) -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.width(96.dp).clickable(enabled = entry.id != 0) { onOpen(entry) },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(84.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)) {
            AsyncImage(imgUrl(entry.profilePath, "w185"), Modifier.fillMaxSize(), ContentScale.Crop)
        }
        Spacer(Modifier.height(8.dp))
        Text(entry.name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        if (entry.character.isNotEmpty()) {
            Text(entry.character, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
fun PlayTriangle(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width; val h = this.size.height
        val path = Path().apply {
            moveTo(w * 0.28f, h * 0.18f); lineTo(w * 0.82f, h * 0.5f); lineTo(w * 0.28f, h * 0.82f); close()
        }
        drawPath(path, color)
    }
}

@Composable
fun PlayPill(text: String, modifier: Modifier = Modifier, height: Dp = 52.dp, onClick: () -> Unit) {
    Button(
        onClick = onClick, modifier = modifier.height(height),
        shape = CtaShape,
        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF5F7F8), contentColor = Color(0xFF0D0D0D)),
        contentPadding = PaddingValues(horizontal = 28.dp),
    ) {
        PlayTriangle(16.dp, Color(0xFF0D0D0D))
        Spacer(Modifier.width(10.dp))
        Text(text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun GhostPill(text: String, modifier: Modifier = Modifier, height: Dp = 52.dp, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick, modifier = modifier.height(height), shape = CtaShape,
        colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.Black.copy(alpha = 0.35f), contentColor = Color.White),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
        contentPadding = PaddingValues(horizontal = 24.dp),
    ) {
        Text(text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}

/** 52dp circular secondary action (Nuvio detail actions). */
@Composable
fun CircleAction(label: String, active: Boolean, onClick: () -> Unit) {
    Surface(
        shape = CircleShape,
        color = if (active) Color(0xFFF5F7F8) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f),
        modifier = Modifier.size(52.dp).clickable { onClick() },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(label, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                color = if (active) Color(0xFF0D0D0D) else MaterialTheme.colorScheme.onBackground)
        }
    }
}

@Composable
fun GenreChip(name: String, onClick: () -> Unit) {
    Surface(shape = PillShape, color = MaterialTheme.colorScheme.surface, modifier = Modifier.clickable { onClick() }) {
        Text(name, Modifier.padding(horizontal = 14.dp, vertical = 8.dp), fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground)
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

@Composable
fun EmptyState(title: String, message: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface,
        modifier = modifier.padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Column(Modifier.padding(20.dp)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onBackground)
            Spacer(Modifier.height(6.dp))
            Text(message, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

fun fmtRuntime(min: Int?): String = when {
    min == null || min <= 0 -> ""
    min >= 60 -> "${min / 60}h ${min % 60}m"
    else -> "${min}m"
}

/** Reports scroll depth to the app shell so the Nuvio dock can morph (labels ⇄ icons-only). */
@Composable
fun ReportDockScroll(state: androidx.compose.foundation.ScrollState, onScrolled: (Boolean) -> Unit) {
    LaunchedEffect(state) {
        snapshotFlow { state.value }.collect { onScrolled(it > 60) }
    }
}

@Composable
fun ReportDockScrollList(state: androidx.compose.foundation.lazy.LazyListState, onScrolled: (Boolean) -> Unit) {
    LaunchedEffect(state) {
        snapshotFlow { state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > 60 }
            .collect { onScrolled(it) }
    }
}

@Composable
fun ReportDockScrollGrid(state: androidx.compose.foundation.lazy.grid.LazyGridState, onScrolled: (Boolean) -> Unit) {
    LaunchedEffect(state) {
        snapshotFlow { state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > 60 }
            .collect { onScrolled(it) }
    }
}

fun fmtLeft(sec: Double?): String {
    if (sec == null || sec <= 0) return ""
    val s = sec.toLong()
    return if (s >= 3600) "${s / 3600}h ${(s % 3600) / 60}m left" else "${maxOf(1, s / 60)}m left"
}
