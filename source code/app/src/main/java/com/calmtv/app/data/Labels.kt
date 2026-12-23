package com.calmtv.app.data

import java.util.Locale

/** Turns raw names, sizes and durations into the short labels shown on cards. */
object Labels {

    private val uhd = Regex("\\b(4K|UHD|2160p?)\\b", RegexOption.IGNORE_CASE)
    private val fhd = Regex("\\b(FHD|FULL ?HD|1080[pi]?)\\b", RegexOption.IGNORE_CASE)
    private val hd = Regex("\\b(HD|720p?)\\b", RegexOption.IGNORE_CASE)
    private val sd = Regex("\\b(SD|576[pi]?|480[pi]?)\\b", RegexOption.IGNORE_CASE)

    /** Quality as written in a channel or movie name, or null when the name doesn't say. */
    fun quality(name: String): String? = when {
        uhd.containsMatchIn(name) -> "4K"
        fhd.containsMatchIn(name) -> "FHD"
        hd.containsMatchIn(name) -> "HD"
        sd.containsMatchIn(name) -> "SD"
        else -> null
    }

    /** Quality of a real video size. Wide films have fewer lines, so either side may decide. */
    fun quality(width: Int, height: Int): String? = when {
        width <= 0 || height <= 0 -> null
        width >= 3200 || height >= 2000 -> "4K"
        width >= 1800 || height >= 1000 -> "FHD"
        width >= 1200 || height >= 700 -> "HD"
        else -> "SD"
    }

    fun audio(channels: Int?): String? = when {
        channels == null || channels <= 0 -> null
        channels >= 8 -> "7.1 Surround"
        channels >= 6 -> "5.1 Surround"
        channels == 2 -> "Stereo"
        else -> null
    }

    /** "1h 54m", "18m" or "40s". */
    fun short(ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0)
        return when {
            s >= 3600 -> "${s / 3600}h" + (if (s % 3600 / 60 > 0) " ${s % 3600 / 60}m" else "")
            s >= 60 -> "${s / 60}m"
            else -> "${s}s"
        }
    }

    /** Panels send "01:54:00", "54:10", "114" (minutes) or free text. */
    fun duration(raw: String?): String? {
        val t = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val parts = t.split(":").map { it.toLongOrNull() }
        if (parts.any { it == null }) return t
        val p = parts.filterNotNull()
        val seconds = when (p.size) {
            3 -> p[0] * 3600 + p[1] * 60 + p[2]
            2 -> p[0] * 60 + p[1]
            1 -> p[0] * 60
            else -> return t
        }
        return if (seconds > 0) short(seconds * 1000) else null
    }

    private val noise = Regex("\\b(4K|UHD|FHD|HD|SD|HEVC|H265|1080[pi]?|720p?|RAW|VIP)\\b", RegexOption.IGNORE_CASE)
    private val prefix = Regex("^\\s*[\\[(|]?\\s*[A-Z]{2,3}\\s*[])|:]\\s*")

    /** Two letters for a channel without a logo: "Sky News HD" gives "SN". */
    fun initials(name: String): String {
        val words = name.replace(prefix, "").replace(noise, " ")
            .split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
        val s = when {
            words.size >= 2 -> words[0].take(1) + words[1].take(1)
            words.size == 1 -> words[0].take(2)
            else -> name.trim().take(2)
        }
        return s.uppercase(Locale.getDefault()).ifEmpty { "•" }
    }

    fun number(n: Int): String = "%,d".format(Locale.US, n)
}
