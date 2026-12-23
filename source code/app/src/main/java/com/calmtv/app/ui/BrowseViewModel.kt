package com.calmtv.app.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.calmtv.app.CalmApp
import com.calmtv.app.data.Category
import com.calmtv.app.data.Episode
import com.calmtv.app.data.Kind
import com.calmtv.app.data.LiveStream
import com.calmtv.app.data.Repository
import com.calmtv.app.data.SavedItem
import com.calmtv.app.data.SeriesInfo
import com.calmtv.app.data.SeriesItem
import com.calmtv.app.data.VodStream
import com.calmtv.app.player.PlayerActivity
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException

sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data class Error(val message: String) : Load<Nothing>
    data class Done<T>(val value: T) : Load<T>
}

data class BrowseState(
    val categories: Load<List<Category>> = Load.Loading,
    val selected: String? = null,
    val items: Load<List<Any>> = Load.Loading,
)

/** Categories + items of the selected category for one tab (Live, Movies or Series). */
class BrowseViewModel(private val repo: Repository, val kind: Kind) : ViewModel() {

    private val _state = MutableStateFlow(BrowseState())
    val state: StateFlow<BrowseState> = _state
    private var itemsJob: Job? = null

    init { loadCategories() }

    fun loadCategories() {
        _state.update { it.copy(categories = Load.Loading) }
        viewModelScope.launch {
            try {
                val cats = repo.categories(kind)
                _state.update { it.copy(categories = Load.Done(cats)) }
                val first = _state.value.selected ?: startCategory(cats)
                if (first != null) select(first) else _state.update { it.copy(items = Load.Done(emptyList())) }
                // Channel lists are small enough to count on every visit; films wait until the Hub asks.
                if (kind == Kind.LIVE) refreshCount(repo, kind)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(categories = Load.Error(e.message ?: "Something went wrong.")) }
            }
        }
    }

    /** Live opens on the starred channels once there are any. */
    private suspend fun startCategory(cats: List<Category>): String? {
        if (kind == Kind.LIVE && CalmApp.instance.store.favorites(repo.account.id).first().any { it.type == "live" }) return FAVORITES
        return cats.firstOrNull()?.id
    }

    fun select(categoryId: String) {
        if (categoryId == FAVORITES) { // comes from the phone, not the server
            itemsJob?.cancel()
            _state.update { it.copy(selected = categoryId, items = Load.Done(emptyList())) }
            return
        }
        _state.update { it.copy(selected = categoryId, items = Load.Loading) }
        itemsJob?.cancel()
        itemsJob = viewModelScope.launch {
            try {
                val items: List<Any> = when (kind) {
                    Kind.LIVE -> repo.live(categoryId)
                    Kind.MOVIE -> repo.movies(categoryId)
                    Kind.SERIES -> repo.series(categoryId)
                }
                _state.update { it.copy(items = Load.Done(items)) }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(items = Load.Error(e.message ?: "Something went wrong.")) }
            }
        }
    }
}

// ---------- shared "play" and "save" helpers ----------

fun LiveStream.toSaved() = SavedItem(type = "live", id = id, name = name, image = icon)
fun VodStream.toSaved() = SavedItem(type = "movie", id = id, name = name, image = poster, ext = ext)
fun SeriesItem.toSaved() = SavedItem(type = "series", id = id, name = name, image = cover, backdrop = backdrop)

/** "S1:E3 · Title", shown under the series name for an episode. */
fun Episode.episodeLabel() = if (title.isBlank()) "S$season:E$number" else "S$season:E$number · $title"

private val episodeNumber = Regex("S(\\d+)\\D+E(\\d+)")

/** Just "S1:E3" from a saved label. Also reads the "S1 · E3  Title" that older versions saved. */
fun SavedItem.shortEpisode(): String? = subtitle?.let { episodeNumber.find(it) }?.let { "S${it.groupValues[1]}:E${it.groupValues[2]}" }

/** [list] is the category the channel was opened from ([FAVORITES] or a category id), for zapping. */
fun playLive(context: Context, repo: Repository, item: SavedItem, list: String? = null) =
    PlayerActivity.start(context, repo.liveUrls(item.id), live = true, accountId = repo.account.id, item = item, list = list)

fun playMovie(context: Context, repo: Repository, item: SavedItem, startMs: Long) =
    PlayerActivity.start(
        context, listOf(repo.api.movieUrl(item.id, item.ext ?: "mp4")),
        live = false, accountId = repo.account.id, item = item, startMs = startMs,
    )

fun playEpisode(context: Context, repo: Repository, item: SavedItem, startMs: Long) =
    PlayerActivity.start(
        context, listOf(repo.api.episodeUrl(item.id, item.ext ?: "mp4")),
        live = false, accountId = repo.account.id, item = item, startMs = startMs,
    )

/** What is saved while watching [ep], so Continue watching can show it without the server. */
fun Episode.toSaved(series: SeriesInfo, seriesName: String) = SavedItem(
    type = "episode", id = id, name = seriesName, image = series.cover, ext = ext,
    seriesId = series.id, subtitle = episodeLabel(), backdrop = image ?: series.backdrop,
)

/** Refreshes the stored catalog size when it is missing or a day old. Failures keep the old number. */
suspend fun refreshCount(repo: Repository, kind: Kind, force: Boolean = false) {
    val store = CalmApp.instance.store
    val old = store.counts(repo.account.id).first()[kind]
    if (old != null && System.currentTimeMillis() - old.at < 24 * 3600_000L) return
    try {
        store.saveCount(repo.account.id, kind, repo.count(kind, force))
    } catch (_: IOException) {
        // Not shown as an error: the number simply stays as it was, or absent.
    }
}
