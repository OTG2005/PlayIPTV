package com.calmtv.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.calmtv.app.data.Kind
import com.calmtv.app.data.Labels
import com.calmtv.app.data.Repository
import com.calmtv.app.data.SavedItem
import com.calmtv.app.data.SearchEntry
import com.calmtv.app.data.SearchIndex
import com.calmtv.app.ui.theme.Velvet
import com.calmtv.app.ui.theme.VelvetIcons
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private enum class Filter(val label: String, val kind: Kind?) {
    ALL("All", null), LIVE("Live", Kind.LIVE), MOVIES("Movies", Kind.MOVIE), SERIES("Series", Kind.SERIES),
}

/** Search over the whole catalog. With nothing typed it shows My List: starred channels and titles. */
@Composable
fun SearchPage(repo: Repository, favorites: List<SavedItem>, bottom: Dp, actions: HomeActions, onClose: () -> Unit) {
    val c = Velvet.colors
    val context = LocalContext.current
    val keyboard = LocalFocusManager.current
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(Filter.ALL) }
    var attempt by remember { mutableIntStateOf(0) }
    val typing = query.trim().length >= 2

    // Loads in the background; My List doesn't wait for it.
    val index by produceState<Load<SearchIndex>>(Load.Loading, attempt) {
        value = Load.Loading
        value = try {
            val i = repo.searchIndex(force = attempt > 0)
            if (i.entries.isEmpty()) Load.Error("The server returned nothing to search.") else Load.Done(i)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Load.Error(e.message ?: "Something went wrong.")
        }
    }
    // null while a search is still running, so "No matches" never flashes up too early
    val results by produceState<List<SearchEntry>?>(null, query, filter, index) {
        val entries = (index as? Load.Done)?.value?.entries ?: return@produceState
        val q = query.trim().lowercase()
        if (q.length < 2) { value = null; return@produceState }
        delay(200) // wait for the typing to settle
        value = withContext(Dispatchers.Default) {
            entries.asSequence().filter { (filter.kind == null || it.kind == filter.kind) && it.lower.contains(q) }
                .sortedWith(compareBy({ !it.lower.startsWith(q) }, { it.kind.ordinal }, { it.name.length }))
                .take(150).toList()
        }
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        ScreenHeader("Search & My List") { HeaderButton(VelvetIcons.Close, "Close search", onClick = onClose) }
        SearchField(query, { query = it }, { keyboard.clearFocus() }, Modifier.padding(horizontal = PagePadding))
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = PagePadding, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Filter.entries.forEach { f -> VelvetChip(f.label, f == filter, { filter = f }) }
        }

        if (!typing) {
            MyList(repo, favorites, filter, bottom, actions)
            return@Column
        }
        when (val idx = index) {
            Load.Loading -> Column(
                Modifier.fillMaxSize().padding(bottom = bottom),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                CircularProgressIndicator(Modifier.size(32.dp), strokeWidth = 3.dp, color = c.accent, trackColor = c.track)
                Text("Getting your full library ready for search…", style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(20.dp))
            }
            is Load.Error -> MessageState("Search isn't available", idx.message, action = "Try again", modifier = Modifier.padding(bottom = bottom), onAction = { attempt++ })
            is Load.Done -> {
                val list = results
                val missing = idx.value.failed.filter { filter.kind == null || filter.kind == it }
                val wide: LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }
                key(list) { LazyVerticalGrid( // new results start at the top
                    GridCells.Adaptive(320.dp), contentPadding = dockPadding(bottom),
                    verticalArrangement = Arrangement.spacedBy(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize(),
                ) {
                    if (missing.isNotEmpty()) item(span = wide, key = "missing") {
                        VelvetCard(Modifier.fillMaxWidth(), onClick = { attempt++ }) {
                            val names = missing.joinToString(" and ") { when (it) { Kind.LIVE -> "live channels"; Kind.MOVIE -> "movies"; Kind.SERIES -> "series" } }
                            Text("Couldn't load $names, so they're not searched. Tap to try again.", style = MaterialTheme.typography.bodySmall, color = c.soft, modifier = Modifier.padding(12.dp))
                        }
                    }
                    if (list != null && list.isEmpty()) item(span = wide, key = "none") {
                        MessageState("No matches", "Try a shorter or different word.", icon = VelvetIcons.Search, modifier = Modifier.heightIn(min = 260.dp))
                    }
                    items(list.orEmpty(), key = { "${it.kind}:${it.id}" }) { r ->
                        ResultCard(r) {
                            keyboard.clearFocus()
                            when (r.kind) {
                                Kind.LIVE -> playLive(context, repo, SavedItem(type = "live", id = r.id, name = r.name, image = r.image), r.categoryId)
                                Kind.MOVIE -> actions.openMovie(r.id, r.name)
                                Kind.SERIES -> actions.openSeries(r.id, r.name)
                            }
                        }
                    }
                } }
            }
        }
    }
}

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit, onDone: () -> Unit, modifier: Modifier) {
    val c = Velvet.colors
    val shape = MaterialTheme.shapes.medium
    val hint = "Channels, movies, series…"
    BasicTextField(
        value = query, onValueChange = onChange, singleLine = true,
        textStyle = MaterialTheme.typography.bodyMedium.copy(color = c.text),
        cursorBrush = SolidColor(c.accent),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onDone() }),
        modifier = modifier.fillMaxWidth().semantics { contentDescription = hint },
        decorationBox = { field ->
            Row(
                Modifier.height(44.dp).clip(shape).background(c.elev).border(1.dp, c.elevBorder, shape).padding(start = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(VelvetIcons.Search, null, Modifier.size(16.dp), tint = c.muted)
                Box(Modifier.weight(1f).padding(horizontal = 9.dp)) {
                    if (query.isEmpty()) Text(hint, style = MaterialTheme.typography.bodyMedium.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize), color = c.muted, maxLines = 1)
                    field()
                }
                if (query.isNotEmpty()) Box(
                    Modifier.size(44.dp).clickable(role = Role.Button) { onChange("") }, contentAlignment = Alignment.Center,
                ) { Icon(VelvetIcons.Close, "Clear", Modifier.size(15.dp), tint = c.muted) }
            }
        },
    )
}

@Composable
private fun MyList(repo: Repository, favorites: List<SavedItem>, filter: Filter, bottom: Dp, actions: HomeActions) {
    val c = Velvet.colors
    val context = LocalContext.current
    val channels = favorites.filter { it.type == "live" && (filter == Filter.ALL || filter == Filter.LIVE) }
    val titles = favorites.filter {
        (it.type == "movie" && (filter == Filter.ALL || filter == Filter.MOVIES)) || (it.type == "series" && (filter == Filter.ALL || filter == Filter.SERIES))
    }
    if (channels.isEmpty() && titles.isEmpty()) {
        MessageState(
            if (favorites.isEmpty()) "Your list is empty" else "Nothing saved here",
            "Tap the star on a channel, movie or series to keep it here.", icon = VelvetIcons.StarOutline, modifier = Modifier.padding(bottom = bottom),
        )
        return
    }
    // Six columns on a phone: three channel tiles or two titles per row. Tablets get a multiple.
    val columns = 6 * (LocalWindowInfo.current.containerDpSize.width / 400.dp).toInt().coerceAtLeast(1)
    LazyVerticalGrid(
        GridCells.Fixed(columns), contentPadding = dockPadding(bottom),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize(),
    ) {
        val wide: LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }
        if (channels.isNotEmpty()) {
            item(span = wide, key = "h-live") { SectionTitle("Pinned Channels", muted = true) }
            items(channels, key = { it.key }, span = { GridItemSpan(2) }) { ch ->
                VelvetCard(onClick = { playLive(context, repo, ch, FAVORITES) }) {
                    Column(Modifier.fillMaxWidth().padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        ChannelTile(ch.image, ch.name, Modifier.size(40.dp))
                        Text(ch.name, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                    }
                }
            }
        }
        if (titles.isNotEmpty()) {
            item(span = wide, key = "h-vod") { SectionTitle("Saved Titles", Modifier.padding(top = if (channels.isEmpty()) 0.dp else 4.dp), muted = true) }
            items(titles, key = { it.key }, span = { GridItemSpan(3) }) { item ->
                ArtCard(
                    item.name, { if (item.type == "series") actions.openSeries(item.id, item.name) else actions.openMovie(item.id, item.name) },
                    subtitle = if (item.type == "series") "Series" else "Movie", bold = true,
                ) { Artwork(item.backdrop ?: item.image, item.name, Modifier.fillMaxWidth().height(110.dp)) }
            }
        }
    }
}

@Composable
private fun ResultCard(r: SearchEntry, onClick: () -> Unit) {
    val c = Velvet.colors
    VelvetCard(Modifier.fillMaxWidth(), onClick = onClick) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (r.kind == Kind.LIVE) ChannelTile(r.image, r.name, Modifier.size(width = 44.dp, height = 40.dp))
            else Artwork(r.image, r.name, Modifier.size(width = 44.dp, height = 62.dp).clip(MaterialTheme.shapes.small))
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(r.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(when (r.kind) { Kind.LIVE -> "Live channel"; Kind.MOVIE -> "Movie"; Kind.SERIES -> "Series" }, style = MaterialTheme.typography.bodySmall, color = c.muted)
            }
            QualityTag(Labels.quality(r.name))
        }
    }
}
