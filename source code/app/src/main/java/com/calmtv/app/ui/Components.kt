package com.calmtv.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.calmtv.app.data.Category
import com.calmtv.app.data.Labels
import com.calmtv.app.ui.theme.Velvet
import com.calmtv.app.ui.theme.VelvetIcons
import com.calmtv.app.ui.theme.tabular
import kotlinx.coroutines.delay
import kotlin.math.max

/** Side margin of every page. */
val PagePadding = 16.dp

/** Lets a row inside a padded list scroll all the way to the screen edges. */
fun Modifier.bleed(side: Dp = PagePadding): Modifier = layout { measurable, constraints ->
    val px = side.roundToPx()
    val p = measurable.measure(constraints.copy(minWidth = 0, maxWidth = constraints.maxWidth + 2 * px))
    layout(p.width - 2 * px, p.height) { p.place(-px, 0) }
}

// ---------------- surfaces ----------------

/** A translucent card. [selected] gives it the crimson frame used for the current item. */
@Composable
fun VelvetCard(
    modifier: Modifier = Modifier,
    elevated: Boolean = false,
    selected: Boolean = false,
    shape: Shape = MaterialTheme.shapes.medium,
    borderWidth: Dp = 1.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Velvet.colors
    Column(
        modifier
            .clip(shape)
            .background(if (elevated || selected) c.elev else c.card)
            .border(BorderStroke(borderWidth, if (selected) c.accent else if (elevated) c.elevBorder else c.cardBorder), shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        content = content,
    )
}

/** Page title with an optional status chip and buttons on the right. */
@Composable
fun ScreenHeader(
    title: String,
    modifier: Modifier = Modifier,
    chip: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier.fillMaxWidth().padding(start = PagePadding, end = PagePadding, top = 12.dp, bottom = 12.dp).heightIn(min = 36.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f).padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false).semantics { heading() },
            )
            if (chip != null) Box(Modifier.padding(start = 8.dp)) { chip() }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically, content = actions)
    }
}

// ---------------- buttons ----------------

@Composable
private fun ButtonBase(
    onClick: () -> Unit, modifier: Modifier, enabled: Boolean, shape: Shape, fill: Color, border: Color, ink: Color,
    padding: PaddingValues, minHeight: Dp, content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier
            .alpha(if (enabled) 1f else 0.5f)
            .clip(shape).background(fill).border(1.dp, border, shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = minHeight).padding(padding),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(LocalContentColor provides ink) { content() }
    }
}

/** The one dominant action on a page: white on dark, near-black on light. */
@Composable
fun PrimaryButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null,
    enabled: Boolean = true, large: Boolean = false, busy: Boolean = false,
) {
    val c = Velvet.colors
    ButtonBase(
        onClick, modifier, enabled && !busy, MaterialTheme.shapes.medium, c.cta, Color.Transparent, c.onCta,
        PaddingValues(horizontal = 16.dp), if (large) 44.dp else 32.dp,
    ) {
        if (busy) CircularProgressIndicator(Modifier.size(16.dp), color = c.onCta, strokeWidth = 2.dp)
        else if (icon != null) Icon(icon, null, Modifier.size(if (large) 16.dp else 14.dp))
        Text(text, style = if (large) MaterialTheme.typography.labelLarge else MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Secondary "glass" button. */
@Composable
fun GlassButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, large: Boolean = false) {
    val c = Velvet.colors
    ButtonBase(
        onClick, modifier, true, MaterialTheme.shapes.medium, c.button, c.buttonBorder, c.text,
        PaddingValues(horizontal = 14.dp), if (large) 44.dp else 32.dp,
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(14.dp))
        Text(text, style = if (large) MaterialTheme.typography.labelLarge else MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}

/** Quiet square button in page headers. */
@Composable
fun HeaderButton(icon: ImageVector, label: String, modifier: Modifier = Modifier, text: String? = null, active: Boolean = false, onClick: () -> Unit) {
    val c = Velvet.colors
    Row(
        modifier.height(32.dp).clip(MaterialTheme.shapes.small).background(if (active) c.accent else c.control)
            .clickable(onClickLabel = label, role = Role.Button, onClick = onClick)
            .then(if (text == null) Modifier.size(32.dp) else Modifier.padding(horizontal = 10.dp)),
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val ink = if (active) c.onAccent else c.text
        Icon(icon, if (text == null) label else null, Modifier.size(if (text == null) 16.dp else 14.dp), tint = ink)
        if (text != null) Text(text, style = MaterialTheme.typography.labelMedium, color = ink)
    }
}

/** Round glass button on top of artwork. */
@Composable
fun RoundGlassButton(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = Velvet.colors.text) {
    val c = Velvet.colors
    Box(
        modifier.size(36.dp).clip(CircleShape).background(c.glass).border(1.dp, c.glassBorder, CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, Modifier.size(17.dp), tint = tint) }
}

// ---------------- small labels ----------------

@Composable
fun Tag(text: String, fill: Color, ink: Color, modifier: Modifier = Modifier, icon: ImageVector? = null, dot: Color? = null) {
    Row(
        modifier.clip(MaterialTheme.shapes.extraSmall).background(fill).padding(horizontal = 8.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dot != null) Box(Modifier.size(6.dp).clip(CircleShape).background(dot))
        if (icon != null) Icon(icon, null, Modifier.size(12.dp), tint = ink)
        Text(text, color = ink, style = MaterialTheme.typography.labelMedium.tabular(), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun LiveTag() = Tag("LIVE", Velvet.colors.accent, Velvet.colors.onAccent, dot = Velvet.colors.onAccent)

@Composable
fun QualityTag(quality: String?) {
    if (quality != null) Tag(quality, Velvet.colors.skySoft, Velvet.colors.sky)
}

/** Star and rating without a background, for use on banners. */
@Composable
fun RatingLabel(rating: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(VelvetIcons.Star, null, Modifier.size(12.dp), tint = Velvet.colors.amber)
        Text(rating, color = Velvet.colors.amber, style = MaterialTheme.typography.labelMedium.tabular())
    }
}

/** Thin progress bar. Purely visual: the time next to it says the same in words. */
@Composable
fun VelvetProgress(progress: Float, modifier: Modifier = Modifier, height: Dp = 6.dp, track: Color = Velvet.colors.track, rounded: Boolean = true) {
    val shape = if (rounded) CircleShape else RoundedCornerShape(0.dp)
    Box(modifier.height(height).clip(shape).background(track)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(progress.coerceIn(0f, 1f)).clip(shape).background(Velvet.colors.accent))
    }
}

// ---------------- chips ----------------

@Composable
fun VelvetChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, large: Boolean = false) {
    val c = Velvet.colors
    val shape = MaterialTheme.shapes.small
    Row(
        modifier.clip(shape).background(if (selected) c.accent else c.chip)
            .border(1.dp, if (selected) Color.Transparent else c.chipBorder, shape)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .heightIn(min = if (large) 32.dp else 28.dp).padding(horizontal = if (large) 14.dp else 11.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        val ink = if (selected) c.onAccent else c.chipText
        if (icon != null) Icon(icon, null, Modifier.size(12.dp), tint = ink)
        Text(text, color = ink, style = MaterialTheme.typography.labelMedium.tabular(), maxLines = 1)
    }
}

/** Category id used for the "Favs" chip on Live. */
const val FAVORITES = "\u0000favorites"

/** Categories as chips, each with its number of titles once that is known. */
@Composable
fun CategoryChips(
    categories: List<Category>,
    selected: String?,
    counts: Map<String, Int>,
    modifier: Modifier = Modifier,
    onSelect: (String) -> Unit,
) {
    val state = rememberLazyListState()
    LaunchedEffect(categories.map { it.id }) {
        val i = categories.indexOfFirst { it.id == selected }
        if (i > 0) state.scrollToItem(i)
    }
    LazyRow(
        state = state,
        contentPadding = PaddingValues(horizontal = PagePadding),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        items(categories, key = { it.id }) { c ->
            val n = counts[c.id]?.takeIf { it > 0 }
            VelvetChip(
                if (n != null) "${c.name} ${Labels.number(n)}" else c.name,
                selected = c.id == selected,
                icon = if (c.id == FAVORITES) VelvetIcons.Star else null,
                onClick = { onSelect(c.id) },
            )
        }
    }
}

// ---------------- artwork ----------------

private fun <T> List<T>.pick(name: String): T = this[Math.floorMod(name.hashCode(), size)]

/** The design's abstract banner art: a diagonal wash with a crimson disc. */
fun Modifier.heroArt(colors: List<Color>, orb: Color): Modifier = drawBehind {
    drawRect(Brush.linearGradient(listOf(colors[0], colors[1], colors[2]), Offset.Zero, Offset(size.width, size.height)))
    // The disc sits at (265, 74) with radius 90 on a 360x190 canvas that is scaled to cover.
    val k = max(size.width / 360f, size.height / 190f)
    drawCircle(orb, radius = 90 * k, center = Offset(size.width / 2 + (265 - 180) * k, size.height / 2 + (74 - 95) * k))
}

@Composable
private fun ArtPlaceholder(name: String, showInitials: Boolean) {
    val (from, to) = Velvet.colors.art.pick(name)
    Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(from, to))), contentAlignment = Alignment.Center) {
        if (showInitials) Text(Labels.initials(name), style = MaterialTheme.typography.titleLarge, color = Color.White.copy(alpha = 0.55f))
    }
}

/**
 * Fades artwork out behind a banner's text: nearly solid under the text, then lighter towards
 * the far side. Starts on the right in right-to-left languages.
 */
@Composable
fun Modifier.textScrim(farAlpha: Float): Modifier {
    val c = Velvet.colors
    val stops = listOf(0f to 0.95f, 0.42f to 0.90f, 1f to farAlpha)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val colors = (if (rtl) stops.map { (at, a) -> 1f - at to a }.reversed() else stops).map { (at, a) -> at to c.scrim.copy(alpha = a) }
    return background(Brush.horizontalGradient(*colors.toTypedArray()))
}

/** Remote artwork; until it loads (or if it can't) a quiet colour wash takes its place. */
@Composable
fun Artwork(
    url: String?, name: String, modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop, alignment: Alignment = Alignment.Center, initials: Boolean = true,
) {
    if (url.isNullOrBlank()) {
        Box(modifier) { ArtPlaceholder(name, initials) }
    } else {
        var state by remember(url) { mutableStateOf(ImageState.LOADING) }
        Box(modifier) {
            if (state != ImageState.READY) ArtPlaceholder(name, showInitials = initials && state == ImageState.FAILED)
            // The name is always written next to the picture, so it needs no description.
            AsyncImage(
                url, null, Modifier.fillMaxSize(), contentScale = contentScale, alignment = alignment,
                onSuccess = { state = ImageState.READY }, onError = { state = ImageState.FAILED },
            )
        }
    }
}

private enum class ImageState { LOADING, READY, FAILED }

/** A channel's logo, or its initials on a coloured tile. */
@Composable
fun ChannelTile(logo: String?, name: String, modifier: Modifier = Modifier) {
    val (fill, ink) = Velvet.colors.tiles.pick(name)
    var ready by remember(logo) { mutableStateOf(false) }
    Box(modifier.clip(MaterialTheme.shapes.small).background(if (ready) Velvet.colors.well else fill), contentAlignment = Alignment.Center) {
        if (!ready) Text(Labels.initials(name), color = ink, style = MaterialTheme.typography.labelMedium)
        if (!logo.isNullOrBlank()) AsyncImage(
            logo, null, Modifier.fillMaxSize().padding(3.dp), contentScale = ContentScale.Fit, onSuccess = { ready = true }, onError = { ready = false },
        )
    }
}

/** Small label on top of artwork, such as a rating or "16m left". */
@Composable
fun ArtBadge(text: String, modifier: Modifier = Modifier, ink: Color = Velvet.colors.text) {
    Text(
        text, color = ink, style = MaterialTheme.typography.labelMedium.tabular(), maxLines = 1,
        modifier = modifier.clip(RoundedCornerShape(4.dp)).background(Velvet.colors.artBadge).padding(horizontal = 6.dp, vertical = 1.dp),
    )
}

/** Artwork on top, name below: posters, saved titles and Continue watching all use this. */
@Composable
fun ArtCard(
    name: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    bold: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
    art: @Composable BoxScope.() -> Unit,
) {
    VelvetCard(modifier, onClick = onClick) {
        Box(content = art)
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    name, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = if (bold) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelSmall,
                )
                if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Velvet.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            trailing?.invoke()
        }
    }
}

// ---------------- text blocks & states ----------------

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, muted: Boolean = false) {
    Text(
        text, style = MaterialTheme.typography.labelMedium, color = if (muted) Velvet.colors.muted else Velvet.colors.text,
        modifier = modifier.semantics { heading() },
    )
}

@Composable
fun LoadingState(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(Modifier.size(32.dp), strokeWidth = 3.dp, color = Velvet.colors.accent, trackColor = Velvet.colors.track)
    }
}

@Composable
fun MessageState(
    title: String,
    body: String? = null,
    icon: ImageVector = VelvetIcons.Offline,
    action: String? = null,
    modifier: Modifier = Modifier,
    onAction: () -> Unit = {},
) {
    // Centred, and scrollable when a landscape phone or large text leaves too little room.
    BoxWithConstraints(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val scroll = if (constraints.hasBoundedHeight) Modifier.verticalScroll(rememberScrollState()) else Modifier
        MessageContent(title, body, icon, action, scroll.padding(horizontal = 32.dp, vertical = if (maxHeight < 260.dp) 8.dp else 24.dp), onAction)
    }
}

@Composable
private fun MessageContent(title: String, body: String?, icon: ImageVector, action: String?, modifier: Modifier, onAction: () -> Unit) {
    val c = Velvet.colors
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(52.dp).clip(MaterialTheme.shapes.large).background(c.accentSoft), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(24.dp), tint = c.accentSoftText)
        }
        Spacer(Modifier.height(14.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        if (body != null) {
            Spacer(Modifier.height(4.dp))
            Text(body, style = MaterialTheme.typography.bodyMedium, color = c.muted, textAlign = TextAlign.Center)
        }
        if (action != null) {
            Spacer(Modifier.height(18.dp))
            PrimaryButton(action, onAction, large = true)
        }
    }
}

/** Current time in seconds, moving on every 20 seconds so "18m left" stays right. */
@Composable
fun rememberNow(): State<Long> = produceState(System.currentTimeMillis() / 1000) {
    while (true) { delay(20_000); value = System.currentTimeMillis() / 1000 }
}

fun formatTime(ms: Long): String {
    val s = ms / 1000
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}
