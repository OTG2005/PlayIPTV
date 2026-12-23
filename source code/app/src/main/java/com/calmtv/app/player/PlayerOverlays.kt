package com.calmtv.app.player

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.calmtv.app.ui.formatTime
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * A tall, quiet slider for brightness or volume. Drag along it or tap a spot to set the
 * level; [highlighted] brightens it while a swipe on the video is changing the value.
 */
@Composable
fun VerticalLevel(
    icon: ImageVector,
    label: String,
    value: Float,
    highlighted: Boolean,
    onChange: (Float) -> Unit,
    onDragStart: () -> Unit,
    onDragEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val change by rememberUpdatedState(onChange)
    val start by rememberUpdatedState(onDragStart)
    val end by rememberUpdatedState(onDragEnd)
    val accent = MaterialTheme.colorScheme.primary
    Column(
        modifier
            .clip(RoundedCornerShape(28.dp))
            .background(Color.Black.copy(alpha = if (highlighted) 0.55f else 0.35f))
            .padding(vertical = 12.dp, horizontal = 6.dp)
            .semantics { contentDescription = "$label ${(value * 100).roundToInt()} percent" },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(20.dp))
        Box(
            Modifier
                .width(36.dp)
                .height(150.dp)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        start()
                        change(1f - down.position.y / size.height)
                        drag(down.id) { c ->
                            c.consume()
                            change(1f - c.position.y / size.height)
                        }
                        end()
                    }
                },
            contentAlignment = Alignment.BottomCenter,
        ) {
            // The visible track is thinner than the touch area.
            Box(
                Modifier
                    .width(6.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color.White.copy(alpha = 0.25f)),
                contentAlignment = Alignment.BottomCenter,
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(value.coerceIn(0f, 1f))
                        .background(if (highlighted) accent else Color.White),
                )
            }
        }
        Text("${(value * 100).roundToInt()}", color = Color.White, style = MaterialTheme.typography.labelMedium)
    }
}

data class SeekPreview(val target: Long, val delta: Long, val duration: Long)

/** The "+0:30" bubble shown in the middle of the video while swiping to seek. */
@Composable
fun SeekBubble(preview: SeekPreview, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Color.Black.copy(alpha = 0.6f))
            .padding(horizontal = 24.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val sign = if (preview.delta < 0) "−" else "+"
        Text("$sign${formatTime(abs(preview.delta))}", color = Color.White, style = MaterialTheme.typography.headlineSmall)
        Text(
            "${formatTime(preview.target)} / ${formatTime(preview.duration)}",
            color = Color.White.copy(alpha = 0.75f),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
