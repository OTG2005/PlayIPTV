package com.calmtv.app.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.calmtv.app.ui.QualityTag
import com.calmtv.app.ui.formatTime
import com.calmtv.app.ui.theme.Velvet
import com.calmtv.app.ui.theme.VelvetIcons
import com.calmtv.app.ui.theme.tabular
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

/** Glass background for everything that floats over the video. Touches on it don't reach the video. */
@Composable
fun Modifier.glassPanel(shape: Shape, onTouch: () -> Unit = {}): Modifier {
    val c = Velvet.colors
    val touch by rememberUpdatedState(onTouch)
    return clip(shape).background(c.glass).border(1.dp, c.glassBorder, shape).pointerInput(Unit) { detectTapGestures { touch() } }
}

@Composable
private fun RoundControl(icon: ImageVector, label: String, enabled: Boolean = true, main: Boolean = false, onClick: () -> Unit) {
    val c = Velvet.colors
    Box(
        Modifier.alpha(if (enabled) 1f else 0.35f).size(if (main) 44.dp else 38.dp).clip(CircleShape)
            .background(if (main) c.cta else c.button).border(1.dp, if (main) Color.Transparent else c.buttonBorder, CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, Modifier.size(if (main) 20.dp else 17.dp), tint = if (main) c.onCta else c.text) }
}

@Composable
private fun PillControl(icon: ImageVector, text: String, label: String, active: Boolean, showText: Boolean, onClick: () -> Unit) {
    val c = Velvet.colors
    val shape = MaterialTheme.shapes.small
    Row(
        Modifier.height(32.dp).clip(shape).background(if (active) c.accent else c.button).border(1.dp, if (active) Color.Transparent else c.buttonBorder, shape)
            .clickable(onClickLabel = label, role = Role.Button, onClick = onClick).padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        val ink = if (active) c.onAccent else c.text
        Icon(icon, if (showText) null else text, Modifier.size(15.dp), tint = ink)
        if (showText) Text(text, style = MaterialTheme.typography.labelMedium, color = ink)
    }
}

// ---------------- top bar ----------------

@Composable
fun PlayerTopBar(title: String, subtitle: String?, quality: String?, onBack: () -> Unit, onPip: (() -> Unit)?, onTouch: () -> Unit) {
    val c = Velvet.colors
    Row(
        Modifier.fillMaxWidth().glassPanel(MaterialTheme.shapes.large, onTouch).heightIn(min = 52.dp).padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onBack), contentAlignment = Alignment.Center) {
            Icon(VelvetIcons.Back, "Back", Modifier.size(18.dp))
        }
        Column(Modifier.weight(1f).padding(horizontal = 6.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!subtitle.isNullOrBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = if (c.dark) c.soft else c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        QualityTag(quality)
        if (onPip != null) Box(
            Modifier.padding(start = 8.dp, end = 4.dp).size(34.dp).clip(MaterialTheme.shapes.small).background(c.button)
                .border(1.dp, c.buttonBorder, MaterialTheme.shapes.small).clickable(role = Role.Button, onClick = onPip),
            contentAlignment = Alignment.Center,
        ) { Icon(VelvetIcons.Pip, "Mini player", Modifier.size(17.dp)) }
    }
}

// ---------------- brightness & volume ----------------

/**
 * A capsule for brightness or volume. Drag along it or tap a spot to set the level; it stands
 * out a little more while a swipe on the video is changing the value.
 */
@Composable
fun VerticalLevel(
    icon: ImageVector,
    label: String,
    value: Float,
    fill: Color,
    highlighted: Boolean,
    onChange: (Float) -> Unit,
    onDragStart: () -> Unit,
    onDragEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Velvet.colors
    val change by rememberUpdatedState(onChange)
    val start by rememberUpdatedState(onDragStart)
    val end by rememberUpdatedState(onDragEnd)
    val percent = (value * 100).roundToInt()
    Column(
        modifier.clip(CircleShape).background(c.glass).border(1.dp, if (highlighted) c.accent else c.glassBorder, CircleShape)
            .padding(vertical = 10.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = "$label $percent percent"
                progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f)
                setProgress { change(it); true }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, null, Modifier.size(17.dp))
        Box(
            Modifier.weight(1f, fill = false).heightIn(max = 108.dp).fillMaxHeight().width(42.dp)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        start()
                        try {
                            change(1f - down.position.y / size.height)
                            drag(down.id) { p ->
                                p.consume()
                                change(1f - p.position.y / size.height)
                            }
                        } finally {
                            end()
                        }
                    }
                },
            contentAlignment = Alignment.BottomCenter,
        ) {
            // The visible track is thinner than the touch area.
            Box(Modifier.width(6.dp).fillMaxHeight().clip(CircleShape).background(c.track), contentAlignment = Alignment.BottomCenter) {
                Box(Modifier.fillMaxWidth().fillMaxHeight(value.coerceIn(0f, 1f)).clip(CircleShape).background(fill))
            }
        }
        Text("$percent", style = MaterialTheme.typography.bodySmall.tabular())
    }
}

// ---------------- seeking ----------------

data class SeekPreview(val target: Long, val delta: Long, val duration: Long)

/** The "+0:30" bubble shown in the middle of the video while swiping to seek. */
@Composable
fun SeekBubble(preview: SeekPreview, modifier: Modifier = Modifier) {
    val c = Velvet.colors
    Column(
        modifier.clip(MaterialTheme.shapes.large).background(c.glass).border(1.dp, c.glassBorder, MaterialTheme.shapes.large).padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val sign = if (preview.delta < 0) "−" else "+"
        Text("$sign${formatTime(abs(preview.delta))}", style = MaterialTheme.typography.headlineSmall.tabular())
        Text("${formatTime(preview.target)} / ${formatTime(preview.duration)}", style = MaterialTheme.typography.bodySmall.tabular(), color = if (c.dark) c.soft else c.muted)
    }
}

/** Seek bar with times. While dragging, the left time shows where you would land. */
@Composable
private fun SeekRow(position: Long, buffered: Long, duration: Long, onDrag: (Boolean) -> Unit, onSeek: (Long) -> Unit) {
    val c = Velvet.colors
    var dragging by remember { mutableStateOf(false) }
    var at by remember { mutableFloatStateOf(0f) }
    val seek by rememberUpdatedState(onSeek)
    val drag by rememberUpdatedState(onDrag)
    val total by rememberUpdatedState(duration)
    val shown = if (dragging) at else if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
    val loaded = if (duration > 0) (buffered.toFloat() / duration).coerceIn(0f, 1f) else 0f
    val time = MaterialTheme.typography.bodySmall.tabular()
    val ink = if (c.dark) c.soft else c.muted
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(formatTime(if (dragging) (at * duration).toLong() else position), style = time, color = ink)
        Box(
            Modifier.weight(1f).height(28.dp).padding(horizontal = 12.dp)
                .semantics {
                    contentDescription = "Position"
                    progressBarRangeInfo = ProgressBarRangeInfo(shown, 0f..1f)
                    setProgress { seek((it * total).toLong()); true }
                }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        at = (down.position.x / size.width).coerceIn(0f, 1f)
                        dragging = true
                        drag(true)
                        try {
                            val finished = drag(down.id) { p ->
                                p.consume()
                                at = (p.position.x / size.width).coerceIn(0f, 1f)
                            }
                            if (finished) seek((at * total).toLong())
                        } finally { // also when the bar disappears under the finger
                            dragging = false
                            drag(false)
                        }
                    }
                }
                .drawBehind {
                    val h = 6.dp.toPx()
                    val y = (size.height - h) / 2
                    val r = CornerRadius(h / 2)
                    drawRoundRect(c.track, Offset(0f, y), Size(size.width, h), r)
                    drawRoundRect(c.track, Offset(0f, y), Size(size.width * loaded, h), r)
                    drawRoundRect(c.accent, Offset(0f, y), Size(size.width * shown, h), r)
                    drawCircle(c.cta, (if (dragging) 8.dp else 6.dp).toPx(), Offset(size.width * shown, size.height / 2))
                },
        )
        Text(formatTime(duration), style = time, color = ink)
    }
}

// ---------------- bottom bar ----------------

/** State and actions of the transport bar. A null action hides its button. */
class Transport(
    val playing: Boolean,
    val position: Long,
    val buffered: Long,
    val duration: Long,          // 0 = no seek bar (live, or not known yet)
    val zapper: Boolean?,        // null = nothing to zap to
    val tracksOpen: Boolean,
    val onPlayPause: () -> Unit,
    val onBack10: (() -> Unit)?,
    val onForward10: (() -> Unit)?,
    val stepLabel: String,       // "episode" or "channel"
    val onPrevious: (() -> Unit)?,
    val onNext: (() -> Unit)?,
    val showSteps: Boolean,
    val onZapper: () -> Unit,
    val onTracks: () -> Unit,
    val onDrag: (Boolean) -> Unit,
    val onSeek: (Long) -> Unit,
    val onTouch: () -> Unit,
)

@Composable
fun TransportBar(t: Transport) {
    Column(Modifier.fillMaxWidth().glassPanel(MaterialTheme.shapes.large, t.onTouch).padding(horizontal = 14.dp, vertical = 7.dp)) {
        if (t.duration > 0) SeekRow(t.position, t.buffered, t.duration, t.onDrag, t.onSeek)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // Split screen can make the bar too narrow for everything: words and ±10 go first.
            val narrow = maxWidth < 420.dp
            if (t.zapper != null) Box(Modifier.align(Alignment.CenterStart)) {
                PillControl(VelvetIcons.Epg, "Zapper", if (t.stepLabel == "channel") "Channel list" else "Episode list", t.zapper, !narrow, t.onZapper)
            }
            Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (t.showSteps) RoundControl(VelvetIcons.Previous, "Previous ${t.stepLabel}", t.onPrevious != null) { t.onPrevious?.invoke() }
                if (t.onBack10 != null && !(narrow && t.showSteps)) RoundControl(VelvetIcons.Rewind10, "Back 10 seconds", onClick = t.onBack10)
                RoundControl(if (t.playing) VelvetIcons.Pause else VelvetIcons.Play, if (t.playing) "Pause" else "Play", main = true, onClick = t.onPlayPause)
                if (t.onForward10 != null && !(narrow && t.showSteps)) RoundControl(VelvetIcons.Forward10, "Forward 10 seconds", onClick = t.onForward10)
                if (t.showSteps) RoundControl(VelvetIcons.Next, "Next ${t.stepLabel}", t.onNext != null) { t.onNext?.invoke() }
            }
            Box(Modifier.align(Alignment.CenterEnd)) {
                PillControl(VelvetIcons.Captions, "CC", "Subtitles, audio and speed", t.tracksOpen, !narrow, t.onTracks)
            }
        }
    }
}

// ---------------- zapper ----------------

/** One row of channels or episodes to jump to, with the current one in crimson. */
@Composable
fun ZapperStrip(labels: List<String>, current: Int, onPick: (Int) -> Unit, onTouch: () -> Unit) {
    val c = Velvet.colors
    val state = rememberLazyListState(initialFirstVisibleItemIndex = (current - 1).coerceAtLeast(0))
    val touch by rememberUpdatedState(onTouch)
    LaunchedEffect(current) { if (current >= 0) state.animateScrollToItem((current - 1).coerceAtLeast(0)) }
    LaunchedEffect(state.isScrollInProgress) { // keeps the controls up while browsing
        touch()
        while (state.isScrollInProgress) { delay(1000); touch() }
    }
    LazyRow(
        state = state, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().glassPanel(MaterialTheme.shapes.medium, onTouch),
    ) {
        itemsIndexed(labels) { i, label ->
            val on = i == current
            Text(
                label, style = MaterialTheme.typography.labelMedium.tabular(), color = if (on) c.onAccent else c.text, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 220.dp).clip(MaterialTheme.shapes.small).background(if (on) c.accent else c.button)
                    .selectable(on, role = Role.Tab) { onPick(i) }.padding(horizontal = 11.dp, vertical = 7.dp),
            )
        }
    }
}

// ---------------- tracks ----------------

class TrackOption(val label: String, val selected: Boolean, val pick: () -> Unit)

/** Subtitles, audio tracks and speed, behind the CC button. */
@Composable
fun TracksPanel(sections: List<Pair<String, List<TrackOption>>>, modifier: Modifier = Modifier, maxHeight: Dp = 260.dp) {
    val c = Velvet.colors
    Column(
        modifier.width(260.dp).heightIn(max = maxHeight).glassPanel(MaterialTheme.shapes.large).background(c.elev).verticalScroll(rememberScrollState()).padding(8.dp),
    ) {
        sections.forEach { (title, options) ->
            Text(title, style = MaterialTheme.typography.labelMedium, color = c.muted, modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 4.dp))
            options.forEach { o ->
                Row(
                    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).background(if (o.selected) c.accentSoft else Color.Transparent)
                        .selectable(o.selected, role = Role.RadioButton, onClick = o.pick).heightIn(min = 40.dp).padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(o.label, style = MaterialTheme.typography.bodySmall, color = if (o.selected) c.accentSoftText else c.text, modifier = Modifier.weight(1f))
                    if (o.selected) Icon(VelvetIcons.Check, null, Modifier.size(15.dp), tint = c.accentSoftText)
                }
            }
        }
    }
}
