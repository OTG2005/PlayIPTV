package com.calmtv.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.ResponseBody
import java.io.IOException
import java.util.concurrent.TimeUnit

object Net {
    const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36"

    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .addInterceptor { chain ->
                val req = chain.request()
                chain.proceed(
                    if (req.header("User-Agent") == null || req.header("User-Agent")!!.startsWith("okhttp"))
                        req.newBuilder().header("User-Agent", USER_AGENT).build()
                    else req,
                )
            }
            .build()
    }
}

class XtreamException(message: String) : IOException(message)

/** Thin client for one account's `player_api.php`. */
class XtreamApi(private val server: String, private val username: String, private val password: String) {

    private fun apiUrl(action: String?, vararg params: Pair<String, String>): HttpUrl {
        val b = "$server/player_api.php".toHttpUrl().newBuilder()
            .addQueryParameter("username", username)
            .addQueryParameter("password", password)
        if (action != null) b.addQueryParameter("action", action)
        params.forEach { (k, v) -> b.addQueryParameter(k, v) }
        return b.build()
    }

    /** Runs the request and [read]s the answer off the main thread, with every failure put in plain words. */
    private suspend fun <T> fetch(url: HttpUrl, read: (ResponseBody) -> T): T = withContext(Dispatchers.IO) {
        val resp = try {
            Net.client.newCall(Request.Builder().url(url).build()).execute()
        } catch (e: IOException) {
            android.util.Log.w("PlayIPTV", "Request failed: ${url.host}", e)
            throw XtreamException("Can't reach the server. Check the link and your connection.")
        }
        resp.use { r ->
            if (r.code == 401 || r.code == 403) throw XtreamException("The server refused access (${r.code}).")
            if (!r.isSuccessful) throw XtreamException("The server answered with an error (${r.code}).")
            try {
                read(r.body)
            } catch (e: XtreamException) {
                throw e
            } catch (e: IOException) {
                throw XtreamException("The connection broke off. Try again.")
            } catch (e: OutOfMemoryError) {
                throw XtreamException("This list is too big for this phone's memory.")
            } catch (e: Exception) {
                throw XtreamException("The server's answer could not be read. Is this an Xtream Codes link?")
            }
        }
    }

    private suspend fun get(url: HttpUrl): JsonElement = fetch(url) { body ->
        val text = body.string()
        if (text.isBlank()) throw XtreamException("The server sent an empty answer.")
        XtreamParser.parse(text)
    }

    /** All entries of one list, or only those of [categoryId]. */
    private suspend fun <T : Any, K> list(action: String, categoryId: String?, item: (JsonElement) -> T?, key: (T) -> K): List<T> =
        fetch(apiUrl(action, *(if (categoryId == null) emptyArray() else arrayOf("category_id" to categoryId)))) { body ->
            XtreamParser.streamList(body.byteStream(), item).distinctBy(key)
        }

    suspend fun login(): LoginResult = XtreamParser.login(get(apiUrl(null)))

    suspend fun categories(kind: Kind): List<Category> = XtreamParser.categories(
        get(apiUrl(when (kind) {
            Kind.LIVE -> "get_live_categories"
            Kind.MOVIE -> "get_vod_categories"
            Kind.SERIES -> "get_series_categories"
        })),
    )

    suspend fun live(categoryId: String?) = list("get_live_streams", categoryId, XtreamParser::liveStream) { it.id }
    suspend fun movies(categoryId: String?) = list("get_vod_streams", categoryId, XtreamParser::vodStream) { it.id }
    suspend fun series(categoryId: String?) = list("get_series", categoryId, XtreamParser::seriesItem) { it.id }

    suspend fun vodInfo(id: String, name: String) = XtreamParser.vodInfo(id, get(apiUrl("get_vod_info", "vod_id" to id)), name)
    suspend fun seriesInfo(id: String, name: String) =
        XtreamParser.seriesInfo(id, get(apiUrl("get_series_info", "series_id" to id)), name)

    suspend fun shortEpg(streamId: String, limit: Int = 4) =
        XtreamParser.shortEpg(get(apiUrl("get_short_epg", "stream_id" to streamId, "limit" to limit.toString())))

    // ---------- stream urls ----------

    fun liveUrls(streamId: String, formats: List<String>): List<String> {
        val hls = "$server/live/$username/$password/$streamId.m3u8"
        val ts = "$server/live/$username/$password/$streamId.ts"
        // Prefer HLS when the panel allows it, but keep the other as a fallback.
        return if (formats.isEmpty() || formats.any { it.equals("m3u8", true) }) listOf(hls, ts) else listOf(ts, hls)
    }

    fun movieUrl(streamId: String, ext: String) = "$server/movie/$username/$password/$streamId.$ext"
    fun episodeUrl(episodeId: String, ext: String) = "$server/series/$username/$password/$episodeId.$ext"
}
