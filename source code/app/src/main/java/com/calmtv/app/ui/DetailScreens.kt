package com.calmtv.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.calmtv.app.CalmApp
import com.calmtv.app.data.Episode
import com.calmtv.app.data.Labels
import com.calmtv.app.data.Repository
import com.calmtv.app.data.SavedItem
import com.calmtv.app.data.SeriesInfo
import com.calmtv.app.data.VodInfo
import com.calmtv.app.ui.theme.Velvet
import com.calmtv.app.ui.theme.VelvetIcons
import com.calmtv.app.ui.theme.tabular
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Text columns stop growing here on tablets. */
private val ReadingWidth = 720.dp

@Composable
private fun <T> rememberLoad(key: Any, block: suspend () -> T): Pair<Load<T>, () -> Unit> {
    var attempt by remember { mutableIntStateOf(0) }
    val state by produceState<Load<T>>(Load.Loading, key, attempt) {
        value = Load.Loading
        value = try {
            Load.Done(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Load.Error(e.message ?: "Something went wrong.")
        }
    }
    return state to { attempt++ }
}

/** Artwork that melts into the wallpaper, with the back and favorite buttons on top. */
@Composable
private fun DetailHeader(
    name: String, art: String?, height: Dp, favorite: Boolean, onBack: () -> Unit, onFavorite: () -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    val c = Velvet.colors
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    Box(Modifier.fillMaxWidth().height(height + top)) {
        Box(
            Modifier.fillMaxSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    // Soften the top for the clock and the lower part for the title, then fade the picture out completely.
                    drawRect(Brush.verticalGradient(0f to c.base.copy(alpha = 0.50f), 0.16f to c.base.copy(alpha = if (c.dark) 0.22f else 0.16f), 0.5f to c.base.copy(alpha = 0.45f), 0.85f to c.base.copy(alpha = 0.88f)))
                    drawRect(Brush.verticalGradient(0.55f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
                },
        ) {
            if (art.isNullOrBlank()) Box(Modifier.fillMaxSize().heroArt(c.heroArt, c.heroOrb))
            else Artwork(art, name, Modifier.fillMaxSize(), initials = false)
        }
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))) {
            Row(Modifier.fillMaxWidth().padding(horizontal = PagePadding, vertical = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                RoundGlassButton(VelvetIcons.Back, "Back", onBack)
                RoundGlassButton(
                    if (favorite) VelvetIcons.Star else VelvetIcons.StarOutline, if (favorite) "Remove from My List" else "Add to My List",
                    onFavorite, tint = if (favorite) c.amber else c.text,
                )
            }
            Box(Modifier.align(Alignment.BottomCenter).widthIn(max = ReadingWidth).fillMaxSize(), content = content)
        }
    }
}

/** Loading and error pages keep the back button, so nobody gets stuck on them. */
@Composable
private fun DetailFallback(onBack: () -> Unit, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        content()
        RoundGlassButton(VelvetIcons.Back, "Back", onBack, Modifier.padding(horizontal = PagePadding, vertical = 12.dp))
    }
}

@Composable
private fun pagePadding() = PaddingValues(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 24.dp)

@Composable
private fun Reading(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.widthIn(max = ReadingWidth).fillMaxWidth().padding(horizontal = PagePadding)) { content() }
    }
}

// ---------------- Movie ----------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MovieScreen(repo: Repository, id: String, name: String, onBack: () -> Unit) {
    val c = Velvet.colors
    val context = LocalContext.current
    val store = CalmApp.instance.store
    val scope = rememberCoroutineScope()
    val (load, retry) = rememberLoad(id) { repo.movieInfo(id, name) }
    val favorites by store.favorites(repo.account.id).collectAsStateWithLifecycle(emptyList())
    val progress by store.progress(repo.account.id).collectAsStateWithLifecycle(emptyList())
    val resume = progress.firstOrNull { it.type == "movie" && it.id == id }

    when (load) {
        Load.Loading -> DetailFallback(onBack) { LoadingState() }
        is Load.Error -> DetailFallback(onBack) { MessageState("Couldn't load this movie", load.message, action = "Try again", onAction = retry) }
        is Load.Done -> {
            val info: VodInfo = load.value
            val saved = SavedItem(type = "movie", id = id, name = info.name.ifBlank { name }, image = info.poster, ext = info.ext, backdrop = info.backdrop)
            val duration = Labels.duration(info.duration)
            LazyColumn(Modifier.fillMaxSize(), contentPadding = pagePadding()) {
                item(key = "header") {
                    DetailHeader(
                        saved.name, info.backdrop ?: info.poster, 220.dp, favorites.any { it.key == saved.key }, onBack,
                        onFavorite = { scope.launch { store.toggleFavorite(repo.account.id, saved) } },
                    ) {
                        Row(
                            Modifier.align(Alignment.BottomStart).padding(horizontal = PagePadding, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom,
                        ) {
                            Artwork(
                                info.poster, saved.name,
                                Modifier.size(width = 96.dp, height = 132.dp).clip(MaterialTheme.shapes.medium).border(1.dp, c.elevBorder, MaterialTheme.shapes.medium),
                            )
                            Column(Modifier.padding(bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(saved.name, style = MaterialTheme.typography.headlineSmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    info.year?.let { Tag(it, c.elev, c.text) }
                                    info.rating?.let { Tag(it, if (c.dark) c.elev else c.amber.copy(alpha = 0.14f), c.amber, icon = VelvetIcons.Star) }
                                    QualityTag(info.quality ?: Labels.quality(saved.name))
                                }
                            }
                        }
                    }
                }
                item(key = "actions") {
                    Reading(Modifier.padding(top = 16.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                PrimaryButton(
                                    if (resume != null) "Resume ${formatTime(resume.position)}" else "Play",
                                    { playMovie(context, repo, saved, resume?.position ?: 0) }, Modifier.weight(1f), VelvetIcons.Play, large = true,
                                )
                                if (resume != null) Box(
                                    Modifier.size(44.dp).clip(MaterialTheme.shapes.medium).background(c.button).border(1.dp, c.buttonBorder, MaterialTheme.shapes.medium)
                                        .clickable { playMovie(context, repo, saved, 0) },
                                    contentAlignment = Alignment.Center,
                                ) { Icon(VelvetIcons.Restart, "Play from the start", Modifier.size(16.dp)) }
                            }
                            if (resume != null) Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                VelvetProgress(resume.progress, Modifier.fillMaxWidth())
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    val s = MaterialTheme.typography.bodySmall.tabular()
                                    Text("${formatTime(resume.position)} watched", style = s, color = c.muted)
                                    Text("${Labels.short(resume.duration - resume.position)} left", style = s, color = c.muted)
                                }
                            }
                            SynopsisCard(info.plot, listOf(info.genre, duration, info.audio), "Director" to info.director, "Cast" to info.cast)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SynopsisCard(plot: String?, facts: List<String?>, vararg credits: Pair<String, String?>) {
    val c = Velvet.colors
    val factLine = facts.filterNot { it.isNullOrBlank() }.joinToString(" · ")
    val people = credits.filterNot { it.second.isNullOrBlank() }
    if (plot.isNullOrBlank() && factLine.isEmpty() && people.isEmpty()) return
    VelvetCard(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (plot.isNullOrBlank()) "ABOUT" else if (people.isEmpty()) "SYNOPSIS" else "SYNOPSIS & CAST", style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.6.sp), color = c.muted)
            if (!plot.isNullOrBlank()) Text(plot, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp), color = c.body)
            people.forEach { (label, value) ->
                Text("$label: $value", style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            if (factLine.isNotEmpty()) {
                if (!plot.isNullOrBlank() || people.isNotEmpty()) Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
                Text(factLine, style = MaterialTheme.typography.bodySmall, color = c.muted)
            }
        }
    }
}

// ---------------- Series ----------------

@Composable
fun SeriesScreen(repo: Repository, id: String, name: String, onBack: () -> Unit) {
    val c = Velvet.colors
    val context = LocalContext.current
    val store = CalmApp.instance.store
    val scope = rememberCoroutineScope()
    val (load, retry) = rememberLoad(id) { repo.seriesInfo(id, name) }
    val favorites by store.favorites(repo.account.id).collectAsStateWithLifecycle(emptyList())
    val progress by store.progress(repo.account.id).collectAsStateWithLifecycle(emptyList())
    val watched by store.watched(repo.account.id).collectAsStateWithLifecycle(emptySet())
    var season by rememberSaveable { mutableStateOf<Int?>(null) }

    when (load) {
        Load.Loading -> DetailFallback(onBack) { LoadingState() }
        is Load.Error -> DetailFallback(onBack) { MessageState("Couldn't load this series", load.message, action = "Try again", onAction = retry) }
        is Load.Done -> {
            val info: SeriesInfo = load.value
            val seriesName = info.name.ifBlank { name }
            val saved = SavedItem(type = "series", id = id, name = seriesName, image = info.cover, backdrop = info.backdrop)
            val started = progress.filter { it.type == "episode" && it.seriesId == id }
            val byEpisode = started.associateBy { it.id }
            val latest = started.firstOrNull()
            // Open on the season of the most recently watched episode.
            val lastSeason = latest?.let { p -> info.seasons.entries.firstOrNull { (_, eps) -> eps.any { it.id == p.id } }?.key }
            val current = season ?: lastSeason ?: info.seasons.keys.firstOrNull()
            val episodes = info.seasons[current].orEmpty()

            LazyColumn(Modifier.fillMaxSize(), contentPadding = pagePadding()) {
                item(key = "header") {
                    DetailHeader(
                        seriesName, info.backdrop ?: info.cover, 176.dp, favorites.any { it.key == saved.key }, onBack,
                        onFavorite = { scope.launch { store.toggleFavorite(repo.account.id, saved) } },
                    ) {
                        Column(Modifier.align(Alignment.BottomStart).padding(horizontal = PagePadding, vertical = 10.dp)) {
                            Text(seriesName, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Row(Modifier.padding(top = 3.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                val n = info.seasons.size
                                Text(
                                    listOfNotNull(info.year, if (n > 0) "$n Season${if (n == 1) "" else "s"}" else null, Labels.quality(seriesName)).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall, color = c.soft,
                                )
                                info.rating?.let { RatingLabel(it) }
                            }
                        }
                    }
                }
                if (!info.plot.isNullOrBlank()) item(key = "plot") {
                    var open by rememberSaveable { mutableStateOf(false) }
                    Reading(Modifier.padding(top = 4.dp)) {
                        Text(
                            info.plot, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp), color = c.body,
                            maxLines = if (open) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth().clickable(onClickLabel = if (open) "Show less" else "Show more") { open = !open }.padding(vertical = 4.dp),
                        )
                    }
                }
                if (info.seasons.isEmpty()) {
                    item(key = "none") { MessageState("No episodes yet", icon = VelvetIcons.Series, modifier = Modifier.heightIn(min = 220.dp)) }
                } else {
                    item(key = "seasons") {
                        val row = rememberLazyListState()
                        val keys = info.seasons.keys.toList()
                        LaunchedEffect(Unit) { keys.indexOf(current).takeIf { it > 0 }?.let { row.scrollToItem(it) } }
                        Reading(Modifier.padding(top = 12.dp, bottom = 12.dp)) {
                            LazyRow(Modifier.bleed(), row, PaddingValues(horizontal = PagePadding), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(keys) { s -> VelvetChip("Season $s", s == current, { season = s }, large = true) }
                            }
                        }
                    }
                    items(episodes, key = { it.id }) { ep ->
                        val p = byEpisode[ep.id]
                        Reading(Modifier.padding(bottom = 10.dp)) {
                            EpisodeCard(ep, p, ep.id in watched, selected = p != null && p.id == latest?.id, fallback = info.backdrop ?: info.cover) {
                                playEpisode(context, repo, ep.toSaved(info, seriesName), p?.position ?: 0)
                            }
                        }
                    }
                }
                item(key = "about") {
                    Reading(Modifier.padding(top = 4.dp)) { SynopsisCard(null, listOf(info.genre), "Cast" to info.cast) }
                }
            }
        }
    }
}

@Composable
private fun EpisodeCard(ep: Episode, progress: SavedItem?, watched: Boolean, selected: Boolean, fallback: String?, onClick: () -> Unit) {
    val c = Velvet.colors
    VelvetCard(Modifier.fillMaxWidth(), selected = selected, onClick = onClick) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(width = 96.dp, height = 56.dp).clip(MaterialTheme.shapes.small)) {
                Artwork(ep.image ?: fallback, ep.title, Modifier.fillMaxSize(), initials = false)
                Box(
                    Modifier.align(Alignment.Center).size(28.dp).clip(CircleShape).background(if (selected) c.cta else Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center,
                ) { Icon(VelvetIcons.Play, null, Modifier.size(14.dp), tint = if (selected) c.onCta else Color.White) }
                if (progress != null) VelvetProgress(
                    progress.progress, Modifier.align(Alignment.BottomCenter).fillMaxWidth(), height = 4.dp, rounded = false,
                    track = Color.White.copy(alpha = if (c.dark) 0.22f else 0.5f),
                )
            }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text("${ep.number}. ${ep.title}", style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (progress != null) {
                    Text("Resume ${formatTime(progress.position)}", style = MaterialTheme.typography.labelMedium.tabular(), color = c.resume)
                } else {
                    val meta = listOfNotNull(Labels.duration(ep.duration), if (watched) "Watched" else null).joinToString(" · ")
                    if (meta.isNotEmpty()) Text(meta, style = MaterialTheme.typography.bodySmall.tabular(), color = c.muted)
                }
                if (!ep.plot.isNullOrBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(ep.plot, style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
