package com.calmtv.app.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.calmtv.app.data.Category
import com.calmtv.app.data.Episode
import com.calmtv.app.data.Kind
import com.calmtv.app.data.LiveStream
import com.calmtv.app.data.Repository
import com.calmtv.app.data.SavedItem
import com.calmtv.app.data.SeriesItem
import com.calmtv.app.data.VodStream
import com.calmtv.app.player.PlayerActivity
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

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
class BrowseViewModel(private val repo: Repository, private val kind: Kind) : ViewModel() {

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
                val first = _state.value.selected ?: cats.firstOrNull()?.id
                if (first != null) select(first) else _state.update { it.copy(items = Load.Done(emptyList())) }
            } catch (e: Exception) {
                _state.update { it.copy(categories = Load.Error(e.message ?: "Something went wrong.")) }
            }
        }
    }

    fun select(categoryId: String) {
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
fun SeriesItem.toSaved() = SavedItem(type = "series", id = id, name = name, image = cover)

/** "S1 · E3  Title", shown under the series name for an episode. */
fun Episode.episodeLabel() = "S$season · E$number  $title".trim()

fun playLive(context: Context, repo: Repository, item: SavedItem) =
    PlayerActivity.start(context, repo.liveUrls(item.id), live = true, accountId = repo.account.id, item = item)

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
