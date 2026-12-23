package com.calmtv.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.calmtv.app.CalmApp
import com.calmtv.app.data.EpgEntry
import com.calmtv.app.data.Kind
import com.calmtv.app.data.LiveStream
import com.calmtv.app.data.Repository
import com.calmtv.app.data.SavedItem
import com.calmtv.app.data.SeriesItem
import com.calmtv.app.data.VodStream
import kotlinx.coroutines.launch

private enum class Tab(val label: String, val icon: ImageVector) {
    LIVE("Live TV", Icons.Rounded.LiveTv),
    MOVIES("Movies", Icons.Rounded.Movie),
    SERIES("Series", Icons.Rounded.VideoLibrary),
    FAVORITES("Favorites", Icons.Rounded.StarOutline),
}

/** Callbacks from the home tabs into navigation. */
class HomeActions(
    val openMovie: (id: String, name: String) -> Unit,
    val openSeries: (id: String, name: String) -> Unit,
    val openSearch: () -> Unit,
    val openAccounts: () -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(repo: Repository, actions: HomeActions) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val store = CalmApp.instance.store
    val favorites by store.favorites(repo.account.id).collectAsStateWithLifecycle(emptyList())
    val progress by store.progress(repo.account.id).collectAsStateWithLifecycle(emptyList())
    val favKeys = favorites.map { it.key }.toSet()
    val scope = rememberCoroutineScope()
    val toggleFav: (SavedItem) -> Unit = { scope.launch { store.toggleFavorite(repo.account.id, it) } }

    // One ViewModel per tab and account, so each tab keeps its category and scroll.
    val liveVm: BrowseViewModel = viewModel(key = "live-${repo.account.hashCode()}") { BrowseViewModel(repo, Kind.LIVE) }
    val movieVm: BrowseViewModel = viewModel(key = "movie-${repo.account.hashCode()}") { BrowseViewModel(repo, Kind.MOVIE) }
    val seriesVm: BrowseViewModel = viewModel(key = "series-${repo.account.hashCode()}") { BrowseViewModel(repo, Kind.SERIES) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(Tab.entries[tab].label, style = MaterialTheme.typography.titleLarge)
                        Text(repo.account.name, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                actions = {
                    IconButton(onClick = actions.openSearch) { Icon(Icons.Rounded.Search, "Search") }
                    IconButton(onClick = actions.openAccounts) { Icon(Icons.Rounded.AccountCircle, "Playlists") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 0.dp) {
                Tab.entries.forEachIndexed { i, t ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { Icon(if (t == Tab.FAVORITES && tab == i) Icons.Rounded.Star else t.icon, null) },
                        label = { Text(t.label) },
                        colors = NavigationBarItemDefaults.colors(indicatorColor = MaterialTheme.colorScheme.primaryContainer),
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (Tab.entries[tab]) {
                Tab.LIVE -> LiveTab(liveVm, repo, favKeys, toggleFav)
                Tab.MOVIES -> PosterTab(movieVm, favKeys, progress.filter { it.type == "movie" }, repo, actions)
                Tab.SERIES -> PosterTab(seriesVm, favKeys, progress.filter { it.type == "episode" }, repo, actions)
                Tab.FAVORITES -> FavoritesTab(favorites, repo, actions, toggleFav)
            }
        }
    }
}

// ---------------- Live TV ----------------

@Composable
private fun LiveTab(vm: BrowseViewModel, repo: Repository, favKeys: Set<String>, toggleFav: (SavedItem) -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    when (val cats = state.categories) {
        Load.Loading -> LoadingState()
        is Load.Error -> MessageState("Couldn't load channels", cats.message, action = "Try again", onAction = vm::loadCategories)
        is Load.Done -> Column {
            CategoryChips(cats.value, state.selected, vm::select)
            when (val items = state.items) {
                Load.Loading -> LoadingState()
                is Load.Error -> MessageState("Couldn't load this category", items.message, action = "Try again", onAction = { state.selected?.let(vm::select) })
                is Load.Done -> {
                    val channels = items.value.filterIsInstance<LiveStream>()
                    if (channels.isEmpty()) MessageState("No channels here", icon = Icons.Rounded.LiveTv)
                    else LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
                        items(channels, key = { it.id }) { ch ->
                            val saved = ch.toSaved()
                            ChannelRow(
                                name = ch.name, icon = ch.icon, streamId = ch.id, repo = repo,
                                favorite = saved.key in favKeys,
                                onToggleFavorite = { toggleFav(saved) },
                                onClick = { playLive(context, repo, saved) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ChannelRow(
    name: String,
    icon: String?,
    streamId: String,
    repo: Repository,
    favorite: Boolean,
    onToggleFavorite: () -> Unit,
    onClick: () -> Unit,
) {
    // Now/next is fetched only for rows that are actually on screen.
    val epg by produceState<List<EpgEntry>?>(repo.cachedEpg(streamId), streamId) { value = repo.epg(streamId) }
    val nowSec = System.currentTimeMillis() / 1000
    val now = epg?.firstOrNull { it.start <= nowSec && it.end > nowSec }
    val next = epg?.firstOrNull { it.start >= (now?.end ?: nowSec) }

    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(width = 64.dp, height = 44.dp).clip(MaterialTheme.shapes.small),
            contentAlignment = Alignment.Center,
        ) {
            Artwork(icon, name, Modifier.fillMaxSize().padding(2.dp), contentScale = ContentScale.Fit)
        }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (now != null) {
                Text(
                    now.title.ifBlank { "On now" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                val p = ((nowSec - now.start).toFloat() / (now.end - now.start).coerceAtLeast(1)).coerceIn(0f, 1f)
                LinearProgressIndicator(
                    progress = { p },
                    modifier = Modifier.width(120.dp).height(2.dp).clip(MaterialTheme.shapes.small),
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    drawStopIndicator = {},
                )
                if (next != null && next.title.isNotBlank()) {
                    Text(
                        "Next · ${next.title}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 3.dp),
                    )
                }
            }
        }
        IconButton(onClick = onToggleFavorite) {
            Icon(
                if (favorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                if (favorite) "Remove from favorites" else "Add to favorites",
                tint = if (favorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    HorizontalDivider(Modifier.padding(start = 94.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
}

// ---------------- Movies & Series ----------------

@Composable
private fun PosterTab(
    vm: BrowseViewModel,
    favKeys: Set<String>,
    continueItems: List<SavedItem>,
    repo: Repository,
    actions: HomeActions,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val onContinue: (SavedItem) -> Unit = { item ->
        if (item.type == "episode") playEpisode(context, repo, item, item.position)
        else playMovie(context, repo, item, item.position)
    }
    when (val cats = state.categories) {
        Load.Loading -> LoadingState()
        is Load.Error -> MessageState("Couldn't load the library", cats.message, action = "Try again", onAction = vm::loadCategories)
        is Load.Done -> LazyVerticalGrid(
            columns = GridCells.Adaptive(112.dp),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            if (continueItems.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "continue") {
                    ContinueRow(continueItems, onContinue)
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }, key = "chips") {
                CategoryChips(cats.value, state.selected, vm::select)
            }
            when (val items = state.items) {
                Load.Loading -> item(span = { GridItemSpan(maxLineSpan) }, key = "loading") { LoadingState(Modifier.height(240.dp)) }
                is Load.Error -> item(span = { GridItemSpan(maxLineSpan) }, key = "error") {
                    MessageState("Couldn't load this category", items.message, action = "Try again",
                        modifier = Modifier.height(320.dp), onAction = { state.selected?.let(vm::select) })
                }
                is Load.Done -> {
                    if (items.value.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }, key = "empty") {
                        MessageState("Nothing here yet", icon = Icons.Rounded.Movie, modifier = Modifier.height(240.dp))
                    }
                    items(items.value, key = { posterKey(it) }) { any ->
                        when (any) {
                            is VodStream -> PosterCard(any.name, any.poster, any.rating, "movie:${any.id}" in favKeys) {
                                actions.openMovie(any.id, any.name)
                            }
                            is SeriesItem -> PosterCard(any.name, any.cover, any.rating, "series:${any.id}" in favKeys, subtitle = any.year) {
                                actions.openSeries(any.id, any.name)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun posterKey(any: Any) = when (any) {
    is VodStream -> "m${any.id}"
    is SeriesItem -> "s${any.id}"
    else -> any.hashCode().toString()
}

// ---------------- Favorites ----------------

@Composable
private fun FavoritesTab(favorites: List<SavedItem>, repo: Repository, actions: HomeActions, toggleFav: (SavedItem) -> Unit) {
    val context = LocalContext.current
    if (favorites.isEmpty()) {
        MessageState(
            "No favorites yet",
            "Tap the star on a channel, movie or series to keep it here.",
            icon = Icons.Rounded.StarOutline,
        )
        return
    }
    val channels = favorites.filter { it.type == "live" }
    val posters = favorites.filter { it.type == "movie" || it.type == "series" }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(112.dp),
        contentPadding = PaddingValues(bottom = 16.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        if (channels.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "h-live") { SectionTitle("Channels") }
            items(channels, key = { it.key }, span = { GridItemSpan(maxLineSpan) }) { ch ->
                ChannelRow(ch.name, ch.image, ch.id, repo, favorite = true, onToggleFavorite = { toggleFav(ch) }, onClick = { playLive(context, repo, ch) })
            }
        }
        if (posters.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "h-vod") { SectionTitle("Movies & series", Modifier.padding(top = 8.dp)) }
            items(posters, key = { it.key }) { item ->
                PosterCard(
                    item.name, item.image, null, favorite = false,
                    subtitle = if (item.type == "series") "Series" else "Movie",
                    modifier = Modifier.padding(horizontal = 6.dp),
                ) {
                    if (item.type == "series") actions.openSeries(item.id, item.name) else actions.openMovie(item.id, item.name)
                }
            }
        }
    }
}
