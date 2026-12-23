package com.calmtv.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.calmtv.app.CalmApp
import com.calmtv.app.data.CatalogCount
import com.calmtv.app.data.Kind
import com.calmtv.app.data.Labels
import com.calmtv.app.data.Repository
import com.calmtv.app.data.SavedItem
import com.calmtv.app.data.SeriesItem
import com.calmtv.app.data.VodStream
import com.calmtv.app.ui.theme.Velvet
import com.calmtv.app.ui.theme.VelvetIcons
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.IOException

/** What the banner at the top of Movies and Series shows. */
private data class Featured(val item: SavedItem, val rating: String?, val quality: String?, val backdrop: String?)

/** Movies and Series: banner, Continue watching, categories and posters. */
@Composable
fun LibraryPage(
    title: String,
    vm: BrowseViewModel,
    repo: Repository,
    favorites: List<SavedItem>,
    continueItems: List<SavedItem>,
    count: CatalogCount?,
    bottom: Dp,
    actions: HomeActions,
    toggleFav: (SavedItem) -> Unit,
    openSearch: () -> Unit,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val favKeys = remember(favorites) { favorites.mapTo(HashSet()) { it.key } }
    val open: (SavedItem) -> Unit = { if (it.type == "series") actions.openSeries(it.id, it.name) else actions.openMovie(it.id, it.name) }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(title) { HeaderButton(VelvetIcons.Search, "Search", onClick = openSearch) }
        when (val cats = state.categories) {
            Load.Loading -> LoadingState(Modifier.padding(bottom = bottom))
            is Load.Error -> MessageState("Couldn't load the library", cats.message, action = "Try again", modifier = Modifier.padding(bottom = bottom), onAction = vm::loadCategories)
            is Load.Done -> {
                val loaded = (state.items as? Load.Done)?.value
                val featured = rememberFeatured(loaded, repo)
                val wide: (androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope.() -> GridItemSpan) = { GridItemSpan(maxLineSpan) }
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(100.dp),
                    contentPadding = PaddingValues(start = PagePadding, end = PagePadding, bottom = bottom),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    // Always present: added later, it would end up above the screen's top edge.
                    item(span = wide, key = "banner") {
                        when {
                            featured != null -> LibraryBanner(featured, repo, continueItems, featured.item.key in favKeys, onList = { toggleFav(featured.item) }, onOpen = { open(featured.item) })
                            loaded == null && state.items is Load.Loading -> BannerPlaceholder(170.dp)
                            else -> Spacer(Modifier.height(1.dp))
                        }
                    }
                    if (continueItems.isNotEmpty()) item(span = wide, key = "continue") {
                        ContinueRow(
                            continueItems,
                            onPlay = { if (it.type == "episode") playEpisode(context, repo, it, it.position) else playMovie(context, repo, it, it.position) },
                            onInfo = { if (it.type == "episode") it.seriesId?.let { id -> actions.openSeries(id, it.name) } else actions.openMovie(it.id, it.name) },
                        )
                    }
                    item(span = wide, key = "chips") {
                        val known = count?.byCategory.orEmpty() +
                            (if (loaded != null && state.selected != null) mapOf(state.selected!! to loaded.size) else emptyMap())
                        CategoryChips(cats.value, state.selected, known, Modifier.bleed().padding(vertical = 6.dp), onSelect = vm::select)
                    }
                    when (val items = state.items) {
                        Load.Loading -> item(span = wide, key = "loading") { LoadingState(Modifier.height(240.dp)) }
                        is Load.Error -> item(span = wide, key = "error") {
                            MessageState("Couldn't load this category", items.message, action = "Try again",
                                modifier = Modifier.heightIn(min = 280.dp), onAction = { state.selected?.let(vm::select) })
                        }
                        is Load.Done -> {
                            if (items.value.isEmpty()) item(span = wide, key = "empty") {
                                MessageState("Nothing here yet", icon = VelvetIcons.Movie, modifier = Modifier.heightIn(min = 240.dp))
                            }
                            items(items.value, key = { posterKey(it) }) { any ->
                                when (any) {
                                    is VodStream -> PosterCard(any.name, any.poster, any.rating, "movie:${any.id}" in favKeys) { actions.openMovie(any.id, any.name) }
                                    is SeriesItem -> PosterCard(any.name, any.cover, any.rating, "series:${any.id}" in favKeys, any.year) { actions.openSeries(any.id, any.name) }
                                }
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

// ---------------- banner ----------------

/** Picks the best rated title of the open category. While another category loads, the old one stays. */
@Composable
private fun rememberFeatured(items: List<Any>?, repo: Repository): Featured? {
    var pick by remember { mutableStateOf<Any?>(null) }
    val best = remember(items) {
        items?.maxByOrNull {
            when (it) {
                is VodStream -> it.rating?.toDoubleOrNull() ?: 0.0
                is SeriesItem -> it.rating?.toDoubleOrNull() ?: 0.0
                else -> -1.0
            }
        }
    }
    if (items != null && pick != best) pick = best
    return when (val p = pick) {
        is VodStream -> {
            // The list has no wide artwork; the details do. Until they arrive the poster is used.
            val info by produceState<com.calmtv.app.data.VodInfo?>(null, p.id) {
                value = null
                value = try { repo.movieInfo(p.id, p.name) } catch (_: IOException) { null }
            }
            Featured(p.toSaved().copy(backdrop = info?.backdrop), p.rating, info?.quality ?: Labels.quality(p.name), info?.backdrop)
        }
        is SeriesItem -> Featured(p.toSaved(), p.rating, Labels.quality(p.name), p.backdrop)
        else -> null
    }
}

@Composable
private fun LibraryBanner(f: Featured, repo: Repository, progress: List<SavedItem>, inList: Boolean, onList: () -> Unit, onOpen: () -> Unit) {
    val c = Velvet.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val shape = MaterialTheme.shapes.large
    val started = progress.firstOrNull { if (f.item.type == "series") it.seriesId == f.item.id else it.id == f.item.id }

    val play: () -> Unit = {
        if (f.item.type == "movie") playMovie(context, repo, f.item, started?.position ?: 0)
        else if (started != null) playEpisode(context, repo, started, started.position)
        else if (!busy) {
            busy = true
            scope.launch {
                val first = try { firstEpisode(repo, f.item) } catch (_: IOException) { null }
                busy = false
                if (first != null) playEpisode(context, repo, first, 0) else onOpen()
            }
        }
    }

    Box(
        Modifier.fillMaxWidth().clip(shape).heroArt(c.heroArt, c.heroOrb)
            .clickable(onClickLabel = "Details", onClick = onOpen).border(1.dp, c.elevBorder, shape),
    ) {
        val art = f.backdrop ?: f.item.image
        if (!art.isNullOrBlank()) Artwork(art, f.item.name, Modifier.matchParentSize(), alignment = Alignment.TopCenter, initials = false)
        Box(Modifier.matchParentSize().textScrim(if (c.dark) 0.35f else 0.58f))
        Column(Modifier.fillMaxWidth().heightIn(min = 170.dp).padding(16.dp), verticalArrangement = Arrangement.SpaceBetween) {
        Row(Modifier.padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Tag(if (f.rating != null) "TOP RATED" else "FEATURED", c.accent, c.onAccent)
            // On light, small coloured text needs a solid ground when the artwork behind is dark.
            if (c.dark) {
                f.rating?.let { RatingLabel(it) }
                f.quality?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = c.sky) }
            } else {
                f.rating?.let { Tag(it, c.artBadge, c.amber, icon = VelvetIcons.Star) }
                f.quality?.let { Tag(it, c.artBadge, c.sky) }
            }
        }
        Column(Modifier.widthIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(f.item.name, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton(if (started != null) "Resume" else "Play", play, icon = VelvetIcons.Play, busy = busy)
                GlassButton(if (inList) "In My List" else "My List", onList, icon = if (inList) VelvetIcons.Check else VelvetIcons.Plus)
            }
        }
        }
    }
}

/** The first episode not yet watched to the end, or the very first one. */
private suspend fun firstEpisode(repo: Repository, series: SavedItem): SavedItem? {
    val info = repo.seriesInfo(series.id, series.name)
    val watched = CalmApp.instance.store.watched(repo.account.id).first()
    val all = info.seasons.toSortedMap().values.flatten()
    val ep = all.firstOrNull { it.id !in watched } ?: all.firstOrNull() ?: return null
    return ep.toSaved(info, info.name.ifBlank { series.name })
}

// ---------------- Continue watching ----------------

@Composable
private fun ContinueRow(items: List<SavedItem>, onPlay: (SavedItem) -> Unit, onInfo: (SavedItem) -> Unit) {
    val c = Velvet.colors
    Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SectionTitle("Continue Watching")
        // Two thirds and one third of a phone's width; a fixed size on tablets.
        val page = LocalWindowInfo.current.containerDpSize.width - PagePadding * 2
        val wide = (page * 0.66f).coerceAtMost(280.dp)
        val narrow = (page * 0.32f).coerceAtMost(136.dp)
        // Whatever was watched last moves to the front; show it.
        val row = rememberLazyListState()
        LaunchedEffect(items.first().key) { row.scrollToItem(0) }
        LazyRow(
            Modifier.bleed(), row, contentPadding = PaddingValues(horizontal = PagePadding), horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(items, key = { _, it -> it.key }) { i, item ->
                // The most recent one is the big card, the rest line up behind it.
                val big = i == 0
                ArtCard(
                    name = item.name,
                    subtitle = item.shortEpisode(),
                    onClick = { onPlay(item) },
                    bold = big,
                    modifier = Modifier.width(if (big) wide else narrow),
                    trailing = if (!big) null else ({
                        Box(
                            Modifier.size(20.dp).clip(CircleShape).clickable(role = Role.Button) { onInfo(item) },
                            contentAlignment = Alignment.Center,
                        ) { Icon(VelvetIcons.Info, "Details of ${item.name}", Modifier.size(15.dp), tint = c.muted) }
                    }),
                ) {
                    Artwork(item.backdrop ?: item.image, item.name, Modifier.fillMaxWidth().height(96.dp))
                    if (item.duration > 0) ArtBadge("${Labels.short(item.duration - item.position)} left", Modifier.padding(6.dp))
                    VelvetProgress(item.progress, Modifier.align(Alignment.BottomCenter).fillMaxWidth(), height = 4.dp, rounded = false,
                        track = androidx.compose.ui.graphics.Color.White.copy(alpha = if (c.dark) 0.2f else 0.4f))
                }
            }
        }
    }
}

// ---------------- posters ----------------

@Composable
fun PosterCard(name: String, image: String?, rating: String?, favorite: Boolean, subtitle: String? = null, onClick: () -> Unit) {
    val c = Velvet.colors
    ArtCard(name, onClick, subtitle = subtitle) {
        Artwork(image, name, Modifier.fillMaxWidth().aspectRatio(2f / 3f))
        if (favorite) Box(
            Modifier.padding(5.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(4.dp)).background(c.artBadge).padding(3.dp),
        ) { Icon(VelvetIcons.Star, "In My List", Modifier.size(11.dp), tint = c.amber) }
        if (rating != null) ArtBadge(rating, Modifier.align(Alignment.TopEnd).padding(5.dp), ink = c.amber)
    }
}
