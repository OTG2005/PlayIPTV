package com.calmtv.app.data

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.DecodeSequenceMode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeToSequence
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.BufferedInputStream
import java.io.IOException
import java.io.InputStream
import java.io.PushbackInputStream
import java.util.Base64

/**
 * Xtream panels return messy JSON: ids as strings or numbers, `[]` where an object is
 * expected, nulls everywhere. Everything here is parsed leniently from JsonElement.
 */
object XtreamParser {

    val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun parse(text: String): JsonElement = json.parseToJsonElement(text)

    // ---------- lenient helpers ----------

    fun JsonElement?.asObj(): JsonObject? = this as? JsonObject

    /** Arrays, or objects whose values are the items (some panels do this). */
    fun JsonElement?.asList(): List<JsonElement> = when (this) {
        is JsonArray -> this
        is JsonObject -> this.values.toList()
        else -> emptyList()
    }

    fun JsonObject.str(vararg keys: String): String? {
        for (k in keys) {
            val p = this[k] as? JsonPrimitive ?: continue
            if (p is JsonNull) continue
            val s = p.content.trim()
            if (s.isNotEmpty() && s != "null") return s
        }
        return null
    }

    fun JsonObject.int(vararg keys: String): Int? = str(*keys)?.toDoubleOrNull()?.toInt()
    fun JsonObject.long(vararg keys: String): Long? = str(*keys)?.toDoubleOrNull()?.toLong()

    private fun JsonObject.firstImage(vararg keys: String): String? {
        for (k in keys) {
            when (val v = this[k]) {
                is JsonArray -> v.firstOrNull()?.let { (it as? JsonPrimitive)?.content }?.takeIf { it.isNotBlank() }?.let { return it }
                is JsonPrimitive -> if (v !is JsonNull && v.content.isNotBlank()) return v.content
                else -> {}
            }
        }
        return null
    }

    private fun cleanRating(r: String?): String? {
        val d = r?.toDoubleOrNull() ?: return null
        if (d <= 0.0) return null
        return if (d == d.toInt().toDouble()) d.toInt().toString() else "%.1f".format(java.util.Locale.US, d)
    }

    private fun yearOf(s: String?): String? = s?.let { Regex("(19|20)\\d{2}").find(it)?.value }

    fun decodeBase64(s: String?): String {
        if (s.isNullOrBlank()) return ""
        return try {
            String(Base64.getMimeDecoder().decode(s), Charsets.UTF_8)
        } catch (_: IllegalArgumentException) {
            s
        }
    }

    // ---------- endpoints ----------

    fun login(root: JsonElement): LoginResult {
        val user = root.asObj()?.get("user_info").asObj()
            ?: return LoginResult(false, "The server did not return account details. Check the server link.", emptyList(), null)
        val auth = user.int("auth") ?: 0
        if (auth != 1) return LoginResult(false, "Wrong username or password.", emptyList(), null)
        val status = user.str("status") ?: "Active"
        val formats = user["allowed_output_formats"].asList().mapNotNull { (it as? JsonPrimitive)?.content }
        val expires = user.long("exp_date")?.takeIf { it > 0 }
        if (!status.equals("Active", ignoreCase = true)) {
            return LoginResult(false, "This account is $status.", formats, expires)
        }
        return LoginResult(true, "OK", formats, expires)
    }

    fun categories(root: JsonElement): List<Category> = root.asList().mapNotNull {
        val o = it.asObj() ?: return@mapNotNull null
        val id = o.str("category_id") ?: return@mapNotNull null
        Category(id, o.str("category_name") ?: "Untitled")
    }.distinctBy { it.id }

    fun liveStreams(root: JsonElement): List<LiveStream> = root.asList().mapNotNull(::liveStream).distinctBy { it.id }
    fun vodStreams(root: JsonElement): List<VodStream> = root.asList().mapNotNull(::vodStream).distinctBy { it.id }
    fun series(root: JsonElement): List<SeriesItem> = root.asList().mapNotNull(::seriesItem).distinctBy { it.id }

    fun liveStream(e: JsonElement): LiveStream? {
        val o = e.asObj() ?: return null
        val id = o.str("stream_id") ?: return null
        return LiveStream(id, o.str("name") ?: "Channel $id", o.str("stream_icon"), o.str("epg_channel_id"), o.str("category_id"))
    }

    fun vodStream(e: JsonElement): VodStream? {
        val o = e.asObj() ?: return null
        val id = o.str("stream_id") ?: return null
        return VodStream(
            id, o.str("name", "title") ?: "Movie $id", o.str("stream_icon", "cover"),
            cleanRating(o.str("rating")), o.str("container_extension") ?: "mp4", o.str("category_id"),
        )
    }

    fun seriesItem(e: JsonElement): SeriesItem? {
        val o = e.asObj() ?: return null
        val id = o.str("series_id") ?: return null
        return SeriesItem(
            id, o.str("name", "title") ?: "Series $id", o.str("cover"), cleanRating(o.str("rating")),
            o.str("plot"), yearOf(o.str("releaseDate", "release_date", "year")), o.str("category_id"),
            o.firstImage("backdrop_path"),
        )
    }

    /**
     * Reads a list straight from the network, one entry at a time. A full catalog can be 100 MB
     * of text, far too much to hold as a string and a tree. Lists sent as an object (some panels
     * do that) are small enough to read whole.
     */
    @OptIn(ExperimentalSerializationApi::class)
    fun <T : Any> streamList(input: InputStream, item: (JsonElement) -> T?): List<T> {
        val stream = PushbackInputStream(BufferedInputStream(input), 1)
        var first = stream.read()
        while (first == ' '.code || first == '\n'.code || first == '\r'.code || first == '\t'.code || first == 0xEF || first == 0xBB || first == 0xBF) first = stream.read()
        if (first == -1) throw IOException("empty")
        stream.unread(first)
        return if (first == '['.code) json.decodeToSequence(stream, JsonElement.serializer(), DecodeSequenceMode.ARRAY_WRAPPED).mapNotNull(item).toList()
        else parse(stream.reader().readText()).asList().mapNotNull(item)
    }

    fun vodInfo(id: String, root: JsonElement, fallbackName: String = ""): VodInfo {
        val r = root.asObj()
        val info = r?.get("info").asObj() ?: JsonObject(emptyMap())
        val data = r?.get("movie_data").asObj() ?: JsonObject(emptyMap())
        val video = info["video"].asObj()
        val audio = info["audio"].asObj()
        return VodInfo(
            id = id,
            name = data.str("name") ?: info.str("name", "o_name") ?: fallbackName,
            poster = info.firstImage("movie_image", "cover_big"),
            backdrop = info.firstImage("backdrop_path"),
            plot = info.str("plot", "description"),
            genre = info.str("genre"),
            cast = info.str("cast", "actors"),
            director = info.str("director"),
            year = yearOf(info.str("releasedate", "release_date", "year")),
            duration = info.str("duration"),
            rating = cleanRating(info.str("rating")),
            ext = data.str("container_extension") ?: "mp4",
            quality = video?.let { Labels.quality(it.int("width") ?: 0, it.int("height") ?: 0) },
            audio = Labels.audio(audio?.int("channels")),
        )
    }

    fun seriesInfo(id: String, root: JsonElement, fallbackName: String = ""): SeriesInfo {
        val r = root.asObj()
        val info = r?.get("info").asObj() ?: JsonObject(emptyMap())
        val seasons = sortedMapOf<Int, MutableList<Episode>>()

        fun addEpisode(e: JsonElement, seasonHint: Int?) {
            val o = e.asObj() ?: return
            val epId = o.str("id") ?: return
            val season = o.int("season") ?: seasonHint ?: 1
            val num = o.int("episode_num") ?: (seasons[season]?.size ?: 0) + 1
            val ei = o["info"].asObj() ?: JsonObject(emptyMap())
            seasons.getOrPut(season) { mutableListOf() } += Episode(
                id = epId,
                title = o.str("title") ?: "Episode $num",
                season = season,
                number = num,
                ext = o.str("container_extension") ?: "mp4",
                plot = ei.str("plot"),
                image = ei.str("movie_image", "cover_big"),
                duration = ei.str("duration"),
            )
        }

        when (val eps = r?.get("episodes")) {
            is JsonObject -> eps.forEach { (k, v) -> v.asList().forEach { addEpisode(it, k.toIntOrNull()) } }
            is JsonArray -> eps.forEach { el ->
                if (el is JsonArray) el.forEach { addEpisode(it, null) } else addEpisode(el, null)
            }
            else -> {}
        }

        return SeriesInfo(
            id = id,
            name = info.str("name") ?: fallbackName,
            cover = info.firstImage("cover", "movie_image"),
            backdrop = info.firstImage("backdrop_path"),
            plot = info.str("plot"),
            genre = info.str("genre"),
            cast = info.str("cast"),
            year = yearOf(info.str("releaseDate", "release_date", "year")),
            rating = cleanRating(info.str("rating")),
            seasons = seasons.mapValues { (_, l) -> l.distinctBy { it.id }.sortedBy { it.number } },
        )
    }

    fun shortEpg(root: JsonElement): List<EpgEntry> =
        root.asObj()?.get("epg_listings").asList().mapNotNull {
            val o = it.asObj() ?: return@mapNotNull null
            val start = o.long("start_timestamp") ?: return@mapNotNull null
            val end = o.long("stop_timestamp", "end_timestamp") ?: return@mapNotNull null
            EpgEntry(decodeBase64(o.str("title")).trim(), decodeBase64(o.str("description")).trim(), start, end)
        }.sortedBy { it.start }

    // ---------- server link ----------

    data class ServerInput(val base: String, val username: String?, val password: String?)

    /**
     * Accepts what people actually paste: `host:port`, `http://host:port/`,
     * `.../player_api.php?...` or a full `get.php?username=..&password=..` M3U link.
     */
    fun normalizeServer(input: String): ServerInput? {
        var s = input.trim()
        if (s.isEmpty()) return null
        if (!s.startsWith("http://", true) && !s.startsWith("https://", true)) s = "http://$s"
        val url = s.toHttpUrlOrNull() ?: return null
        val segments = url.pathSegments.filter { it.isNotEmpty() }.toMutableList()
        if (segments.isNotEmpty() && segments.last().endsWith(".php", ignoreCase = true)) segments.removeAt(segments.lastIndex)
        val path = if (segments.isEmpty()) "" else "/" + segments.joinToString("/")
        val defaultPort = (url.scheme == "http" && url.port == 80) || (url.scheme == "https" && url.port == 443)
        val base = "${url.scheme}://${url.host}${if (defaultPort) "" else ":${url.port}"}$path"
        return ServerInput(base, url.queryParameter("username"), url.queryParameter("password"))
    }
}
