package com.calmtv.app.data

import kotlinx.serialization.Serializable

/** A saved Xtream Codes login. */
@Serializable
data class Account(
    val id: String,
    val name: String,
    val server: String,          // normalized base, e.g. http://host:8080
    val username: String,
    val password: String,
    val formats: List<String> = emptyList(), // allowed_output_formats from the server
    val expires: Long? = null,   // epoch seconds, null = unlimited/unknown
)

enum class Kind(val key: String) { LIVE("live"), MOVIE("movie"), SERIES("series") }

data class Category(val id: String, val name: String)

data class LiveStream(
    val id: String,
    val name: String,
    val icon: String?,
    val epgChannelId: String?,
    val categoryId: String?,
)

data class VodStream(
    val id: String,
    val name: String,
    val poster: String?,
    val rating: String?,
    val ext: String,
    val categoryId: String?,
)

data class SeriesItem(
    val id: String,
    val name: String,
    val cover: String?,
    val rating: String?,
    val plot: String?,
    val year: String?,
    val categoryId: String?,
    val backdrop: String? = null,
)

data class VodInfo(
    val id: String,
    val name: String,
    val poster: String?,
    val backdrop: String?,
    val plot: String?,
    val genre: String?,
    val cast: String?,
    val director: String?,
    val year: String?,
    val duration: String?,
    val rating: String?,
    val ext: String,
    val quality: String? = null, // from the panel's video info, e.g. "FHD"
    val audio: String? = null,   // e.g. "5.1 Surround"
)

data class Episode(
    val id: String,
    val title: String,
    val season: Int,
    val number: Int,
    val ext: String,
    val plot: String?,
    val image: String?,
    val duration: String?,
)

data class SeriesInfo(
    val id: String,
    val name: String,
    val cover: String?,
    val backdrop: String?,
    val plot: String?,
    val genre: String?,
    val cast: String?,
    val year: String?,
    val rating: String?,
    val seasons: Map<Int, List<Episode>>,
)

data class EpgEntry(val title: String, val description: String, val start: Long, val end: Long)

data class LoginResult(val ok: Boolean, val message: String, val formats: List<String>, val expires: Long?)

/**
 * Something the user starred or started watching. Small and self-contained so that
 * Favorites and Continue-watching rows can be drawn without any network call.
 */
@Serializable
data class SavedItem(
    val type: String,            // live | movie | series | episode
    val id: String,              // stream id / series id / episode id
    val name: String,
    val image: String? = null,
    val ext: String? = null,     // container extension for movie/episode
    val seriesId: String? = null,
    val subtitle: String? = null, // e.g. "S1 · E3"
    val position: Long = 0,      // ms
    val duration: Long = 0,      // ms
    val updatedAt: Long = 0,
    val backdrop: String? = null, // wide artwork for the Continue watching cards
) {
    val key get() = "$type:$id"
    val progress get() = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
}

/** The four selectable backgrounds. */
enum class Texture(val label: String) {
    WAVES("Silk Waves"), WEAVE("Acoustic Weave"), PRISM("Prism Grid"), SPOTLIGHT("Velvet Spotlight"),
}

enum class ThemeMode(val label: String) { SYSTEM("Auto"), DARK("Dark"), LIGHT("Light") }

/** What the user picked under Hub: background and theme. */
data class Look(val texture: Texture = Texture.WAVES, val mode: ThemeMode = ThemeMode.SYSTEM)

/** How many titles one catalog (live, movies or series) holds, in total and per category. */
@Serializable
data class CatalogCount(val total: Int, val byCategory: Map<String, Int>, val at: Long)
