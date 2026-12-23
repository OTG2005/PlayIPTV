package com.calmtv.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.calmtv.app.CalmApp
import com.calmtv.app.data.Episode
import com.calmtv.app.data.Repository
import com.calmtv.app.data.SavedItem
import com.calmtv.app.data.SeriesInfo
import com.calmtv.app.data.VodInfo
import kotlinx.coroutines.launch

@Composable
private fun <T> rememberLoad(key: Any, block: suspend () -> T): Pair<Load<T>, () -> Unit> {
    var attempt by remember { mutableIntStateOf(0) }
    val state by produceState<Load<T>>(Load.Loading, key, attempt) {
        value = Load.Loading
        value = try { Load.Done(block()) } catch (e: Exception) { Load.Error(e.message ?: "Something went wrong.") }
    }
    return state to { attempt++ }
}

/** Backdrop with a soft fade into the page, poster, title and meta line. */
@Composable
private fun DetailHeader(
    name: String, poster: String?, backdrop: String?, meta: List<String?>, genre: String?,
    favorite: Boolean, onBack: () -> Unit, onFavorite: () -> Unit,
) {
    val bg = MaterialTheme.colorScheme.background
    Box(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(240.dp)) {
            Artwork(backdrop ?: poster, name, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(bg.copy(alpha = 0.35f), bg.copy(alpha = 0.75f), bg))))
        }
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(8.dp)) {
            FilledTonalIconButton(onClick = onBack, colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = bg.copy(alpha = 0.6f))) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
            }
            Spacer(Modifier.weight(1f))
            FilledTonalIconButton(onClick = onFavorite, colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = bg.copy(alpha = 0.6f))) {
                Icon(
                    if (favorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                    if (favorite) "Remove from favorites" else "Add to favorites",
                    tint = if (favorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        Row(Modifier.padding(start = 20.dp, end = 20.dp, top = 150.dp), verticalAlignment = Alignment.Bottom) {
            Box(Modifier.width(110.dp).aspectRatio(2f / 3f).clip(MaterialTheme.shapes.medium)) {
                Artwork(poster, name, Modifier.fillMaxSize())
            }
            Column(Modifier.padding(start = 16.dp, bottom = 4.dp)) {
                Text(name, style = MaterialTheme.typography.titleLarge, maxLines = 3, overflow = TextOverflow.Ellipsis)
                val line = meta.filterNot { it.isNullOrBlank() }.joinToString("  ·  ")
                if (line.isNotEmpty()) {
                    Text(line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                }
                if (!genre.isNullOrBlank()) {
                    Text(genre, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, modifier = Modifier.padding(top = 2.dp))
                }
            }
        }
    }
}

@Composable
private fun Credits(plot: String?, vararg rows: Pair<String, String?>) {
    Column(Modifier.padding(horizontal = 20.dp)) {
        if (!plot.isNullOrBlank()) {
            Text(plot, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f))
            Spacer(Modifier.height(12.dp))
        }
        rows.forEach { (label, value) ->
            if (!value.isNullOrBlank()) {
                Text(
                    "$label  $value", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }
        }
    }
}

// ---------------- Movie ----------------

@Composable
fun MovieScreen(repo: Repository, id: String, name: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val store = CalmApp.instance.store
    val scope = rememberCoroutineScope()
    val (load, retry) = rememberLoad(id) { repo.api.vodInfo(id, name) }
    val favorites by store.favorites(repo.account.id).collectAsStateWithLifecycle(emptyList())
    val progress by store.progress(repo.account.id).collectAsStateWithLifecycle(emptyList())
    val resume = progress.firstOrNull { it.type == "movie" && it.id == id }

    when (load) {
        Load.Loading -> LoadingState()
        is Load.Error -> MessageState("Couldn't load this movie", load.message, action = "Try again", onAction = retry)
        is Load.Done -> {
            val info: VodInfo = load.value
            val saved = SavedItem(type = "movie", id = id, name = info.name.ifBlank { name }, image = info.poster, ext = info.ext)
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
                item {
                    DetailHeader(
                        saved.name, info.poster, info.backdrop,
                        listOf(info.year, info.duration, info.rating?.let { "★ $it" }), info.genre,
                        favorite = favorites.any { it.key == saved.key }, onBack = onBack,
                        onFavorite = { scope.launch { store.toggleFavorite(repo.account.id, saved) } },
                    )
                }
                item {
                    Column(Modifier.padding(20.dp)) {
                        if (resume != null) {
                            Button(onClick = { playMovie(context, repo, saved, resume.position) }, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
                                Icon(Icons.Rounded.PlayArrow, null); Spacer(Modifier.width(8.dp))
                                Text("Resume from ${formatTime(resume.position)}")
                            }
                            LinearProgressIndicator(
                                progress = { resume.progress },
                                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp).height(3.dp).clip(MaterialTheme.shapes.small),
                                drawStopIndicator = {},
                            )
                            OutlinedButton(onClick = { playMovie(context, repo, saved, 0) }, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
                                Icon(Icons.Rounded.Replay, null); Spacer(Modifier.width(8.dp)); Text("Play from start")
                            }
                        } else {
                            Button(onClick = { playMovie(context, repo, saved, 0) }, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
                                Icon(Icons.Rounded.PlayArrow, null); Spacer(Modifier.width(8.dp)); Text("Play")
                            }
                        }
                    }
                }
                item { Credits(info.plot, "Director" to info.director, "Cast" to info.cast) }
            }
        }
    }
}

// ---------------- Series ----------------

@Composable
fun SeriesScreen(repo: Repository, id: String, name: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val store = CalmApp.instance.store
    val scope = rememberCoroutineScope()
    val (load, retry) = rememberLoad(id) { repo.api.seriesInfo(id, name) }
    val favorites by store.favorites(repo.account.id).collectAsStateWithLifecycle(emptyList())
    val progress by store.progress(repo.account.id).collectAsStateWithLifecycle(emptyList())
    var season by rememberSaveable { mutableStateOf<Int?>(null) }

    when (load) {
        Load.Loading -> LoadingState()
        is Load.Error -> MessageState("Couldn't load this series", load.message, action = "Try again", onAction = retry)
        is Load.Done -> {
            val info: SeriesInfo = load.value
            val seriesName = info.name.ifBlank { name }
            val saved = SavedItem(type = "series", id = id, name = seriesName, image = info.cover)
            val episodeProgress = progress.filter { it.type == "episode" && it.seriesId == id }.associateBy { it.id }
            // Open on the season of the most recently watched episode.
            val lastSeason = progress.firstOrNull { it.type == "episode" && it.seriesId == id }
                ?.let { p -> info.seasons.entries.firstOrNull { (_, eps) -> eps.any { it.id == p.id } }?.key }
            val current = season ?: lastSeason ?: info.seasons.keys.firstOrNull()
            val episodes = info.seasons[current].orEmpty()

            fun play(ep: Episode, from: Long) {
                playEpisode(
                    context, repo,
                    SavedItem(
                        type = "episode", id = ep.id, name = seriesName, image = info.cover, ext = ep.ext,
                        seriesId = id, subtitle = ep.episodeLabel(),
                    ),
                    from,
                )
            }

            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
                item {
                    DetailHeader(
                        seriesName, info.cover, info.backdrop,
                        listOf(info.year, info.rating?.let { "★ $it" }, "${info.seasons.size} season${if (info.seasons.size == 1) "" else "s"}"),
                        info.genre,
                        favorite = favorites.any { it.key == saved.key }, onBack = onBack,
                        onFavorite = { scope.launch { store.toggleFavorite(repo.account.id, saved) } },
                    )
                }
                item { Spacer(Modifier.height(16.dp)); Credits(info.plot, "Cast" to info.cast) }
                if (info.seasons.isEmpty()) {
                    item { MessageState("No episodes yet", modifier = Modifier.height(200.dp)) }
                } else {
                    item {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(top = 16.dp, bottom = 8.dp),
                        ) {
                            items(info.seasons.keys.toList()) { s ->
                                FilterChip(
                                    selected = s == current,
                                    onClick = { season = s },
                                    label = { Text("Season $s") },
                                    shape = MaterialTheme.shapes.large,
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    ),
                                )
                            }
                        }
                    }
                    items(episodes, key = { it.id }) { ep ->
                        val p = episodeProgress[ep.id]
                        EpisodeRow(ep, p, onClick = { play(ep, p?.position ?: 0) })
                    }
                }
            }
        }
    }
}

@Composable
private fun EpisodeRow(ep: Episode, progress: SavedItem?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(128.dp).aspectRatio(16f / 9f).clip(MaterialTheme.shapes.small)) {
            Artwork(ep.image, ep.title, Modifier.fillMaxSize())
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = Color.Black.copy(alpha = 0.45f),
                modifier = Modifier.align(Alignment.Center).size(34.dp),
            ) { Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.padding(5.dp)) }
            if (progress != null) {
                LinearProgressIndicator(
                    progress = { progress.progress },
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp),
                    drawStopIndicator = {},
                )
            }
        }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text("${ep.number}. ${ep.title}", style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val meta = listOfNotNull(ep.duration, progress?.let { "Resume ${formatTime(it.position)}" }).joinToString("  ·  ")
            if (meta.isNotEmpty()) Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (!ep.plot.isNullOrBlank()) {
                Text(ep.plot, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
            }
        }
    }
}
