package com.calmtv.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.calmtv.app.CalmApp
import com.calmtv.app.data.Kind
import com.calmtv.app.data.Look
import com.calmtv.app.data.Repository
import com.calmtv.app.data.SavedItem
import com.calmtv.app.ui.theme.Velvet
import com.calmtv.app.ui.theme.VelvetIcons
import kotlinx.coroutines.launch

enum class Tab(val label: String, val icon: ImageVector) {
    LIVE("Live", VelvetIcons.Tv),
    MOVIES("Movies", VelvetIcons.Movie),
    SERIES("Series", VelvetIcons.Series),
    HUB("Hub", VelvetIcons.Hub),
}

/** Callbacks from the home pages into navigation. */
class HomeActions(
    val openMovie: (id: String, name: String) -> Unit,
    val openSeries: (id: String, name: String) -> Unit,
    val addAccount: () -> Unit,
    val editAccount: (id: String) -> Unit,
)

private val DockHeight = 48.dp

/** The four pages with the floating dock. Search opens on top of the page it was opened from. */
@Composable
fun HomeScreen(repo: Repository, look: Look, actions: HomeActions) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var searching by rememberSaveable { mutableStateOf(false) }
    val store = CalmApp.instance.store
    val account = repo.account.id
    val favorites by store.favorites(account).collectAsStateWithLifecycle(emptyList())
    val progress by store.progress(account).collectAsStateWithLifecycle(emptyList())
    val counts by store.counts(account).collectAsStateWithLifecycle(emptyMap())
    val scope = rememberCoroutineScope()
    val toggleFav: (SavedItem) -> Unit = { scope.launch { store.toggleFavorite(account, it) } }

    // One ViewModel per tab and account, so each tab keeps its category.
    val liveVm: BrowseViewModel = viewModel(key = "live-${repo.account.hashCode()}") { BrowseViewModel(repo, Kind.LIVE) }
    val movieVm: BrowseViewModel = viewModel(key = "movie-${repo.account.hashCode()}") { BrowseViewModel(repo, Kind.MOVIE) }
    val seriesVm: BrowseViewModel = viewModel(key = "series-${repo.account.hashCode()}") { BrowseViewModel(repo, Kind.SERIES) }

    val navBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val dockGap = navBar.coerceAtLeast(12.dp)
    // Lists scroll behind the dock, and end far enough above it.
    val bottom = DockHeight + dockGap + 16.dp
    val openSearch = { searching = true }

    BackHandler(searching) { searching = false }

    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
        val pages = rememberSaveableStateHolder()
        val page = if (searching) "search" else Tab.entries[tab].name
        Box(Modifier.fillMaxSize().fadeBehindDock(from = DockHeight + dockGap + 8.dp, to = DockHeight / 2 + dockGap)) {
            pages.SaveableStateProvider(page) {
                when {
                    searching -> SearchPage(repo, favorites, bottom, actions, onClose = { searching = false })
                    tab == Tab.LIVE.ordinal -> LivePage(
                        liveVm, repo, favorites, counts[Kind.LIVE], bottom, toggleFav,
                        openHub = { tab = Tab.HUB.ordinal }, openSearch = openSearch,
                    )
                    tab == Tab.MOVIES.ordinal ->
                        LibraryPage("Movies", movieVm, repo, favorites, progress.filter { it.type == "movie" }, counts[Kind.MOVIE], bottom, actions, toggleFav, openSearch)
                    tab == Tab.SERIES.ordinal ->
                        LibraryPage("Series", seriesVm, repo, favorites, progress.filter { it.type == "episode" }, counts[Kind.SERIES], bottom, actions, toggleFav, openSearch)
                    else -> HubPage(repo, look, counts, bottom, actions)
                }
            }
        }
        Dock(
            tab, Modifier.align(Alignment.BottomCenter).padding(start = PagePadding, end = PagePadding, bottom = dockGap),
        ) { tab = it; searching = false }
    }
}

/** Lets a page dissolve into the wallpaper just above the dock instead of showing through it. */
private fun Modifier.fadeBehindDock(from: Dp, to: Dp) = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    val start = size.height - from.toPx()
    drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), start, size.height - to.toPx()), Offset(0f, start), blendMode = BlendMode.DstIn)
}

@Composable
private fun Dock(selected: Int, modifier: Modifier, onSelect: (Int) -> Unit) {
    val c = Velvet.colors
    val shape = MaterialTheme.shapes.large
    Row(
        modifier.widthIn(max = 480.dp).fillMaxWidth().height(DockHeight)
            .clip(shape).background(c.dock).border(1.dp, c.dockBorder, shape)
            .pointerInput(Unit) {} // taps between the buttons don't reach the list behind
            .padding(5.dp).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Tab.entries.forEachIndexed { i, t ->
            val on = i == selected
            val ink = if (on) c.dockSelectedText else c.muted
            Row(
                Modifier.weight(1f).fillMaxSize().clip(MaterialTheme.shapes.medium)
                    .background(if (on) c.dockSelected else Color.Transparent)
                    .selectable(selected = on, role = Role.Tab) { onSelect(i) },
                horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(t.icon, null, Modifier.size(15.dp), tint = ink)
                // The dock has a fixed size, so very large text settings are capped here.
                val d = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(d.density, d.fontScale.coerceAtMost(1.15f))) {
                    Text(t.label, style = MaterialTheme.typography.labelMedium, color = ink, maxLines = 1)
                }
            }
        }
    }
}

/** Space a scrolling page leaves for the dock. */
fun dockPadding(bottom: Dp) = androidx.compose.foundation.layout.PaddingValues(start = PagePadding, end = PagePadding, bottom = bottom)
