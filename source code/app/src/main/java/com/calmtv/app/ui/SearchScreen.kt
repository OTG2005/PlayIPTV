package com.calmtv.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.calmtv.app.data.Kind
import com.calmtv.app.data.Repository
import com.calmtv.app.data.SavedItem
import com.calmtv.app.data.SearchEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun SearchScreen(repo: Repository, actions: HomeActions, onBack: () -> Unit) {
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    var attempt by remember { mutableIntStateOf(0) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    val index by produceState<Load<List<SearchEntry>>>(Load.Loading, attempt) {
        value = try {
            val list = repo.searchIndex()
            if (list.isEmpty()) Load.Error("The server returned nothing to search.") else Load.Done(list)
        } catch (e: Exception) {
            Load.Error(e.message ?: "Something went wrong.")
        }
    }

    val results by produceState(emptyList<SearchEntry>(), query, index) {
        val idx = (index as? Load.Done)?.value ?: return@produceState
        val q = query.trim().lowercase()
        if (q.length < 2) { value = emptyList(); return@produceState }
        delay(200) // wait for the typing to settle
        value = withContext(Dispatchers.Default) {
            idx.asSequence().filter { it.lower.contains(q) }
                .sortedWith(compareBy({ !it.lower.startsWith(q) }, { it.kind.ordinal }, { it.name.length }))
                .take(150).toList()
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
            TextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Channels, movies, series") },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, "Clear") }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                shape = MaterialTheme.shapes.extraLarge,
                colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedIndicatorColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                ),
                modifier = Modifier.weight(1f).focusRequester(focus),
            )
        }

        when (val idx = index) {
            Load.Loading -> Column(
                Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
            ) {
                androidx.compose.material3.CircularProgressIndicator(strokeWidth = 3.dp)
                Text(
                    "Getting your full library ready for search…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(24.dp),
                )
            }
            is Load.Error -> MessageState("Search isn't available", idx.message, action = "Try again", onAction = { attempt++ })
            is Load.Done -> when {
                query.trim().length < 2 -> MessageState(
                    "Find something to watch",
                    "${idx.value.size} titles across live TV, movies and series.",
                    icon = Icons.Rounded.Search,
                )
                results.isEmpty() -> MessageState("No matches", "Try a shorter or different word.", icon = Icons.Rounded.Search)
                else -> LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                    items(results, key = { "${it.kind}:${it.id}" }) { r ->
                        SearchRow(r) {
                            when (r.kind) {
                                Kind.LIVE -> playLive(context, repo, SavedItem(type = "live", id = r.id, name = r.name, image = r.image))
                                Kind.MOVIE -> actions.openMovie(r.id, r.name)
                                Kind.SERIES -> actions.openSeries(r.id, r.name)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchRow(r: SearchEntry, onClick: () -> Unit) {
    val live = r.kind == Kind.LIVE
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(width = if (live) 56.dp else 40.dp, height = if (live) 40.dp else 60.dp).clip(MaterialTheme.shapes.small)) {
            Artwork(r.image, r.name, Modifier.fillMaxSize(), contentScale = if (live) ContentScale.Fit else ContentScale.Crop)
        }
        Column(Modifier.padding(start = 14.dp)) {
            Text(r.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                when (r.kind) { Kind.LIVE -> "Live channel"; Kind.MOVIE -> "Movie"; Kind.SERIES -> "Series" },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
