package com.calmtv.app.ui

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.calmtv.app.CalmApp
import com.calmtv.app.data.CatalogCount
import com.calmtv.app.data.Category
import com.calmtv.app.data.EpgEntry
import com.calmtv.app.data.Labels
import com.calmtv.app.data.LiveStream
import com.calmtv.app.data.Repository
import com.calmtv.app.data.SavedItem
import com.calmtv.app.ui.theme.Velvet
import com.calmtv.app.ui.theme.VelvetIcons
import com.calmtv.app.ui.theme.tabular
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Now and next for one channel; asked for only while the row is on screen. */
@Composable
private fun rememberEpg(repo: Repository, streamId: String, now: Long): List<EpgEntry>? {
    // A new channel starts afresh, so it never shows the previous one's programme.
    return key(streamId) {
        val epg by produceState(repo.cachedEpg(streamId), now / 300) { value = repo.epg(streamId) }
        epg
    }
}

private fun List<EpgEntry>.current(now: Long) = firstOrNull { it.start <= now && it.end > now }
private fun List<EpgEntry>.next(now: Long) = firstOrNull { it.start >= (current(now)?.end ?: now) }
private fun EpgEntry.left(now: Long) = "${Labels.short((end - now) * 1000)} left"
private fun EpgEntry.progress(now: Long) = (now - start).toFloat() / (end - start).coerceAtLeast(1)

private fun clock(context: Context, seconds: Long): String =
    SimpleDateFormat(if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm", Locale.getDefault()).format(Date(seconds * 1000))

private fun channelNumber(index: Int) = "%02d".format(Locale.US, index + 1)

@Composable
fun LivePage(
    vm: BrowseViewModel,
    repo: Repository,
    favorites: List<SavedItem>,
    count: CatalogCount?,
    bottom: Dp,
    toggleFav: (SavedItem) -> Unit,
    openHub: () -> Unit,
    openSearch: () -> Unit,
) {
    val c = Velvet.colors
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var guide by rememberSaveable { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(
            "Live TV",
            chip = {
                val dot = when (state.categories) { Load.Loading -> c.muted; is Load.Error -> c.accent; is Load.Done -> c.live }
                Row(
                    Modifier.widthIn(max = 150.dp).clip(MaterialTheme.shapes.small).background(c.control)
                        .clickable(onClickLabel = "Open playlists", role = Role.Button, onClick = openHub)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(dot))
                    Text(repo.account.name, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            },
        ) {
            Row(
                Modifier.height(32.dp).clip(MaterialTheme.shapes.small).background(if (guide) c.accent else c.control)
                    .toggleable(guide, role = Role.Switch) { guide = it }.padding(horizontal = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                val ink = if (guide) c.onAccent else c.text
                Icon(VelvetIcons.Epg, null, Modifier.size(14.dp), tint = ink)
                Text("EPG", style = MaterialTheme.typography.labelMedium, color = ink)
            }
            HeaderButton(VelvetIcons.Search, "Search", onClick = openSearch)
        }

        when (val cats = state.categories) {
            Load.Loading -> LoadingState(Modifier.padding(bottom = bottom))
            is Load.Error -> MessageState("Couldn't load channels", cats.message, action = "Try again", modifier = Modifier.padding(bottom = bottom), onAction = vm::loadCategories)
            is Load.Done -> {
                val starred = remember(favorites) { favorites.filter { it.type == "live" } }
                val onFavorites = state.selected == FAVORITES
                val loaded = (state.items as? Load.Done)?.value
                val channels: List<SavedItem> = remember(onFavorites, starred, loaded) {
                    if (onFavorites) starred else loaded.orEmpty().filterIsInstance<LiveStream>().map { it.toSaved() }
                }
                val lastLive by CalmApp.instance.store.lastLive(repo.account.id).collectAsStateWithLifecycle(null)
                // The banner shows the channel watched last if it is in this list, otherwise the first one.
                val at = remember(channels, lastLive) { channels.indexOfFirst { it.id == lastLive?.id }.coerceAtLeast(0) }
                // While another category loads the banner stays as it is, so nothing jumps under the finger.
                val loading = !onFavorites && state.items is Load.Loading
                var shown by remember { mutableStateOf<Pair<SavedItem, String>?>(null) }
                val best = channels.getOrNull(at)?.let { it to channelNumber(at) }
                if (!loading && shown != best) shown = best
                val featured = if (loading) shown else best
                val play: (SavedItem) -> Unit = { playLive(context, repo, it, state.selected) }
                val now by rememberNow()

                val chips: @Composable () -> Unit = {
                    val known = count?.byCategory.orEmpty() + (FAVORITES to starred.size) +
                        (if (!onFavorites && loaded != null && state.selected != null) mapOf(state.selected!! to loaded.size) else emptyMap())
                    CategoryChips(listOf(Category(FAVORITES, "Favs")) + cats.value, state.selected, known, onSelect = vm::select)
                }
                val banner: @Composable () -> Unit = {
                    when {
                        featured != null -> LiveBanner(featured.first, featured.second, repo, now) { play(featured.first) }
                        loading -> BannerPlaceholder(126.dp)
                        else -> Spacer(Modifier.height(1.dp)) // an empty list has nothing to show
                    }
                }

                BoxWithConstraints(Modifier.fillMaxSize()) {
                    // On tall screens the banner and chips stay put; on short ones everything scrolls.
                    val pinned = maxHeight >= 560.dp
                    Column(Modifier.fillMaxSize()) {
                        if (pinned) {
                            if (featured != null || loading) Box(Modifier.padding(start = PagePadding, end = PagePadding, bottom = 12.dp)) { banner() }
                            chips()
                            Spacer(Modifier.height(4.dp))
                        }
                        // Every category, and the guide, has its own scroll position and starts at the top.
                        key(state.selected, guide) { LazyColumn(
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                start = PagePadding, end = PagePadding, top = if (pinned) 8.dp else 0.dp, bottom = bottom,
                            ),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            if (!pinned) {
                                item(key = "banner") { banner() }
                                item(key = "chips") { Box(Modifier.bleed().padding(vertical = 4.dp)) { chips() } }
                            }
                            val items = state.items
                            when {
                                !onFavorites && items is Load.Loading -> item(key = "loading") { LoadingState(Modifier.height(240.dp)) }
                                !onFavorites && items is Load.Error -> item(key = "error") {
                                    MessageState("Couldn't load this category", items.message, action = "Try again", modifier = Modifier.heightIn(min = 280.dp),
                                        onAction = { state.selected?.let(vm::select) })
                                }
                                channels.isEmpty() -> item(key = "empty") {
                                    if (onFavorites) MessageState("No favorites yet", "Tap the star on a channel to keep it here.", icon = VelvetIcons.StarOutline, modifier = Modifier.heightIn(min = 280.dp))
                                    else MessageState("No channels here", icon = VelvetIcons.Tv, modifier = Modifier.heightIn(min = 280.dp))
                                }
                                guide -> guideRows(channels, at, repo, now, play)
                                else -> {
                                    val starredKeys = starred.mapTo(HashSet()) { it.key }
                                    channelRows(channels, at, repo, now, starredKeys, toggleFav, play)
                                }
                            }
                        } }
                    }
                }
            }
        }
    }
}

// ---------------- banner ----------------

@Composable
private fun LiveBanner(ch: SavedItem, number: String, repo: Repository, now: Long, onPlay: () -> Unit) {
    val c = Velvet.colors
    val epg = rememberEpg(repo, ch.id, now)
    val current = epg?.current(now)
    val shape = MaterialTheme.shapes.large
    Column(
        Modifier.fillMaxWidth().clip(shape).heroArt(c.heroArt, c.heroOrb).textScrim(if (c.dark) 0.35f else 0.55f)
            .border(1.dp, c.elevBorder, shape)
            .clickable(onClickLabel = "Watch", role = Role.Button, onClick = onPlay)
            .heightIn(min = 126.dp).padding(12.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            LiveTag()
            QualityTag(Labels.quality(ch.name))
            Spacer(Modifier.weight(1f))
            Row(
                Modifier.clip(MaterialTheme.shapes.small).background(c.cta).padding(horizontal = 10.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(VelvetIcons.Fullscreen, null, Modifier.size(14.dp), tint = c.onCta)
                Text("Full", style = MaterialTheme.typography.labelMedium, color = c.onCta)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text("$number · ${ch.name}", style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    when {
                        current != null -> listOf(current.title, current.left(now)).filter { it.isNotBlank() }.joinToString(" · ")
                        else -> "Tap to watch"
                    },
                    style = MaterialTheme.typography.bodySmall.tabular(), color = c.soft, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (current != null) VelvetProgress(current.progress(now), Modifier.padding(top = 6.dp).width(176.dp))
            }
            if (!ch.image.isNullOrBlank()) ChannelTile(ch.image, ch.name, Modifier.padding(start = 12.dp).size(width = 64.dp, height = 48.dp))
        }
    }
}

/** Keeps a banner's place while its content is on the way. */
@Composable
fun BannerPlaceholder(height: Dp) {
    val c = Velvet.colors
    Box(
        Modifier.fillMaxWidth().height(height).clip(MaterialTheme.shapes.large).heroArt(c.heroArt, c.heroOrb)
            .textScrim(if (c.dark) 0.35f else 0.55f).border(1.dp, c.elevBorder, MaterialTheme.shapes.large),
    )
}

// ---------------- channel cards ----------------

private fun LazyListScope.channelRows(
    channels: List<SavedItem>, selected: Int, repo: Repository, now: Long,
    starred: Set<String>, toggleFav: (SavedItem) -> Unit, play: (SavedItem) -> Unit,
) = itemsIndexed(channels, key = { _, ch -> ch.key }) { i, ch ->
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ChannelCard(ch, channelNumber(i), i == selected, ch.key in starred, repo, now, { toggleFav(ch) }) { play(ch) }
        if (i == selected) SelectedGuide(ch, channelNumber(i), repo, now)
    }
}

@Composable
private fun ChannelCard(
    ch: SavedItem, number: String, selected: Boolean, starred: Boolean, repo: Repository, now: Long,
    onStar: () -> Unit, onClick: () -> Unit,
) {
    val c = Velvet.colors
    val context = LocalContext.current
    val epg = rememberEpg(repo, ch.id, now)
    val current = epg?.current(now)
    val next = epg?.next(now)
    VelvetCard(Modifier.fillMaxWidth(), selected = selected, onClick = onClick) {
        Row(Modifier.padding(start = 10.dp, top = 9.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                number, color = if (selected) c.accent else c.muted, maxLines = 1,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            )
            ChannelTile(ch.image, ch.name, Modifier.padding(horizontal = 10.dp).size(width = 44.dp, height = 40.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(ch.name, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (current != null) Text(current.left(now), style = MaterialTheme.typography.bodySmall.tabular(), color = c.muted, modifier = Modifier.padding(start = 8.dp))
                }
                if (current != null && current.title.isNotBlank()) {
                    Text(current.title, style = MaterialTheme.typography.bodySmall, color = c.soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (next != null && next.title.isNotBlank()) {
                    Text(
                        "Next ${clock(context, next.start)} · ${next.title}", style = MaterialTheme.typography.bodySmall.tabular(),
                        color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            StarToggle(starred, onStar)
        }
    }
}

@Composable
fun StarToggle(starred: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val c = Velvet.colors
    Box(
        modifier.size(44.dp).clip(CircleShape).toggleable(starred, role = Role.Checkbox) { onToggle() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(if (starred) VelvetIcons.Star else VelvetIcons.StarOutline, "Favorite", Modifier.size(17.dp), tint = if (starred) c.amber else c.muted)
    }
}

// ---------------- programme guide ----------------

private const val GUIDE_SPAN = 90 * 60L
private fun guideStart(now: Long) = now / 1800 * 1800

/** The timeline under the selected channel. Channels without a guide don't get one. */
@Composable
private fun SelectedGuide(ch: SavedItem, number: String, repo: Repository, now: Long) {
    val epg = rememberEpg(repo, ch.id, now)
    if (epg.isNullOrEmpty()) return
    VelvetCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(10.dp)) {
            GuideHeader("EPG", 40.dp, now)
            GuideTrack(number, 40.dp, epg, now, highlight = true)
        }
    }
}

/** The whole list as a timeline (EPG button). */
private fun LazyListScope.guideRows(channels: List<SavedItem>, selected: Int, repo: Repository, now: Long, play: (SavedItem) -> Unit) {
    item(key = "guide-times") {
        VelvetCard(Modifier.fillMaxWidth()) { Box(Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 4.dp)) { GuideHeader("Channel", 96.dp, now, line = false) } }
    }
    itemsIndexed(channels, key = { _, ch -> ch.key }) { i, ch ->
        VelvetCard(Modifier.fillMaxWidth(), selected = i == selected, onClick = { play(ch) }) {
            Box(Modifier.padding(10.dp)) {
                GuideTrack("${channelNumber(i)} ${ch.name}", 96.dp, rememberEpg(repo, ch.id, now), now, highlight = i == selected)
            }
        }
    }
}

@Composable
private fun GuideHeader(label: String, labelWidth: Dp, now: Long, line: Boolean = true) {
    val c = Velvet.colors
    val context = LocalContext.current
    val start = guideStart(now)
    Column {
        Row {
            Text(label, style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 1, softWrap = false, modifier = Modifier.width(labelWidth))
            repeat(3) { i ->
                Text(clock(context, start + i * 1800), style = MaterialTheme.typography.bodySmall.tabular(), color = c.muted, modifier = Modifier.weight(1f))
            }
        }
        if (line) Box(Modifier.padding(top = 4.dp, bottom = 6.dp).fillMaxWidth().height(1.dp).background(c.line))
    }
}

/** One channel's programmes placed by time, with a needle at the current minute. */
@Composable
private fun GuideTrack(label: String, labelWidth: Dp, epg: List<EpgEntry>?, now: Long, highlight: Boolean) {
    val c = Velvet.colors
    val start = guideStart(now)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(labelWidth).padding(end = 8.dp),
        )
        val trackHeight = with(LocalDensity.current) { MaterialTheme.typography.bodySmall.lineHeight.toDp() } + 9.dp
        BoxWithConstraints(Modifier.weight(1f).height(trackHeight)) {
            val shown = epg.orEmpty().filter { it.end > start && it.start < start + GUIDE_SPAN }
            if (shown.isEmpty()) {
                if (epg != null) Text("No guide", style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.align(Alignment.CenterStart).padding(start = 8.dp))
            }
            shown.forEach { e ->
                val from = ((e.start - start).toFloat() / GUIDE_SPAN).coerceAtLeast(0f)
                val to = ((e.end - start).toFloat() / GUIDE_SPAN).coerceAtMost(1f)
                val width = (maxWidth * (to - from) - 3.dp).coerceAtLeast(3.dp)
                val on = e.start <= now && e.end > now
                Box(
                    Modifier.offset(x = maxWidth * from).width(width).fillMaxHeight().clip(MaterialTheme.shapes.small)
                        .background(if (on) (if (highlight) c.accentSoft else c.button) else c.well),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (width > 28.dp) Text(
                        e.title, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = if (on) (if (highlight) c.accentSoftText else c.text) else c.muted, modifier = Modifier.padding(horizontal = 8.dp),
                    )
                }
            }
            if (shown.isNotEmpty()) Box(
                Modifier.offset(x = maxWidth * ((now - start).toFloat() / GUIDE_SPAN)).width(2.dp).fillMaxHeight().background(c.accent),
            )
        }
    }
}
