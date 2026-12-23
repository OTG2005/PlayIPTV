package com.calmtv.app.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** One searchable entry, kept slim so that full catalogs fit in memory. */
data class SearchEntry(
    val kind: Kind, val id: String, val name: String, val image: String?, val ext: String?, val categoryId: String? = null,
) {
    val lower = name.lowercase()
}

/** Everything that could be loaded for searching, and the lists the server didn't deliver. */
data class SearchIndex(val entries: List<SearchEntry>, val failed: List<Kind>)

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

    private val entryCache = ConcurrentHashMap<Kind, List<SearchEntry>>()
    private val entryJobs = HashMap<Kind, Deferred<List<SearchEntry>>>()
    private val entryFailures = ConcurrentHashMap<Kind, Long>()
    private val entryMutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val infoCache = ConcurrentHashMap<String, Pair<Long, Any>>()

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
            // Only real failures count as "no guide"; a cancelled request must not be cached as one.
            try { api.shortEpg(streamId) } catch (e: IOException) { emptyList() }
        }
        val nowSec = now / 1000
        val current = list.filter { it.end > nowSec }
        epgCache[streamId] = now to current
        return current
    }

    /**
     * The whole catalog of one kind, across all categories. Big panels have tens of thousands of
     * entries per list, so lists load one at a time and are kept. The download belongs to the
     * repository, not to the page that asked: leaving the page doesn't waste it, and the next
     * page joins it. A list that failed is asked for again after a few minutes, or on [force].
     */
    private suspend fun entries(kind: Kind, force: Boolean): List<SearchEntry> {
        entryCache[kind]?.let { return it }
        val job = synchronized(entryJobs) {
            val old = entryJobs[kind]
            val failedAt = entryFailures[kind] ?: 0L
            val reuse = old != null && (!old.isCompleted || (!force && System.currentTimeMillis() - failedAt < 3 * 60_000))
            if (old != null && reuse) old else scope.async {
                try {
                    entryMutex.withLock { loadEntries(kind) }.also { entryCache[kind] = it }
                } catch (e: IOException) {
                    entryFailures[kind] = System.currentTimeMillis()
                    throw e
                }
            }.also { entryJobs[kind] = it }
        }
        return job.await()
    }

    private suspend fun loadEntries(kind: Kind): List<SearchEntry> = when (kind) {
        Kind.LIVE -> api.live(null).map { SearchEntry(kind, it.id, it.name, it.icon, null, it.categoryId) }
        Kind.MOVIE -> api.movies(null).map { SearchEntry(kind, it.id, it.name, it.poster, it.ext, it.categoryId) }
        Kind.SERIES -> api.series(null).map { SearchEntry(kind, it.id, it.name, it.cover, null, it.categoryId) }
    }

    /** Names of all channels, movies and series, and which lists are missing because they failed. */
    suspend fun searchIndex(force: Boolean): SearchIndex {
        val failed = mutableListOf<Kind>()
        val all = Kind.entries.flatMap { kind ->
            try { entries(kind, force) } catch (e: IOException) { failed += kind; emptyList() }
        }
        return SearchIndex(all, failed)
    }

    suspend fun count(kind: Kind, force: Boolean): CatalogCount = withContext(Dispatchers.Default) {
        val list = entries(kind, force)
        CatalogCount(
            total = list.size,
            byCategory = list.mapNotNull { it.categoryId }.groupingBy { it }.eachCount(),
            at = System.currentTimeMillis(),
        )
    }

    // ---------- details ----------

    /** Details are reused for 10 minutes, so the featured banner and the details page share one request. */
    private suspend fun <T : Any> cached(key: String, load: suspend () -> T): T {
        val now = System.currentTimeMillis()
        @Suppress("UNCHECKED_CAST")
        infoCache[key]?.let { (at, value) -> if (now - at < 10 * 60_000) return value as T }
        return load().also { infoCache[key] = now to it }
    }

    suspend fun movieInfo(id: String, name: String): VodInfo = cached("m$id") { api.vodInfo(id, name) }
    suspend fun seriesInfo(id: String, name: String): SeriesInfo = cached("s$id") { api.seriesInfo(id, name) }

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
