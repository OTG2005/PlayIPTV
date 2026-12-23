package com.calmtv.app.data

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** One searchable entry, kept slim so that full catalogs fit in memory. */
data class SearchEntry(val kind: Kind, val id: String, val name: String, val image: String?, val ext: String?) {
    val lower = name.lowercase()
}

/**
 * In-memory caches over [XtreamApi], scoped to one account.
 * A new instance is made whenever the active account changes.
 */
class Repository(val account: Account) {

    val api = XtreamApi(account.server, account.username, account.password)

    private val categoryCache = ConcurrentHashMap<Kind, List<Category>>()
    private val liveCache = ConcurrentHashMap<String, List<LiveStream>>()
    private val movieCache = ConcurrentHashMap<String, List<VodStream>>()
    private val seriesCache = ConcurrentHashMap<String, List<SeriesItem>>()
    private val epgCache = ConcurrentHashMap<String, Pair<Long, List<EpgEntry>>>()
    private val epgLimiter = Semaphore(4)

    private val searchMutex = Mutex()
    @Volatile private var searchIndex: List<SearchEntry>? = null

    suspend fun categories(kind: Kind): List<Category> =
        categoryCache[kind] ?: api.categories(kind).also { categoryCache[kind] = it }

    suspend fun live(categoryId: String) = liveCache[categoryId] ?: api.live(categoryId).also { liveCache[categoryId] = it }
    suspend fun movies(categoryId: String) = movieCache[categoryId] ?: api.movies(categoryId).also { movieCache[categoryId] = it }
    suspend fun series(categoryId: String) = seriesCache[categoryId] ?: api.series(categoryId).also { seriesCache[categoryId] = it }

    fun cachedEpg(streamId: String): List<EpgEntry>? = epgCache[streamId]?.second

    /** Now/next for a channel. Cached for 5 minutes, at most 4 requests in flight. */
    suspend fun epg(streamId: String): List<EpgEntry> {
        val now = System.currentTimeMillis()
        epgCache[streamId]?.let { (at, list) -> if (now - at < 5 * 60_000) return list }
        val list = epgLimiter.withPermit {
            runCatching { api.shortEpg(streamId) }.getOrDefault(emptyList())
        }
        val nowSec = now / 1000
        val current = list.filter { it.end > nowSec }
        epgCache[streamId] = now to current
        return current
    }

    /** Builds (once) a name index over all channels, movies and series. */
    suspend fun searchIndex(): List<SearchEntry> {
        searchIndex?.let { return it }
        return searchMutex.withLock {
            // One list at a time: big panels have tens of thousands of entries per list.
            searchIndex ?: buildList {
                runCatching { api.live(null) }.getOrDefault(emptyList())
                    .forEach { add(SearchEntry(Kind.LIVE, it.id, it.name, it.icon, null)) }
                runCatching { api.movies(null) }.getOrDefault(emptyList())
                    .forEach { add(SearchEntry(Kind.MOVIE, it.id, it.name, it.poster, it.ext)) }
                runCatching { api.series(null) }.getOrDefault(emptyList())
                    .forEach { add(SearchEntry(Kind.SERIES, it.id, it.name, it.cover, null)) }
            }.distinctBy { it.kind to it.id }.also { if (it.isNotEmpty()) searchIndex = it }
        }
    }

    fun liveUrls(streamId: String) = api.liveUrls(streamId, account.formats)

    companion object {
        /** Validates the login against the server and returns a ready-to-save account. */
        suspend fun signIn(name: String, serverInput: String, username: String, password: String, existingId: String?): Account {
            val parsed = XtreamParser.normalizeServer(serverInput)
                ?: throw XtreamException("That server link doesn't look right.")
            val user = username.trim().ifEmpty { parsed.username.orEmpty() }
            val pass = password.trim().ifEmpty { parsed.password.orEmpty() }
            if (user.isEmpty() || pass.isEmpty()) throw XtreamException("Enter a username and password.")
            val result = XtreamApi(parsed.base, user, pass).login()
            if (!result.ok) throw XtreamException(result.message)
            val host = parsed.base.substringAfter("://").substringBefore("/").substringBefore(":")
            return Account(
                id = existingId ?: UUID.randomUUID().toString(),
                name = name.trim().ifEmpty { host },
                server = parsed.base,
                username = user,
                password = pass,
                formats = result.formats,
                expires = result.expires,
            )
        }
    }
}
