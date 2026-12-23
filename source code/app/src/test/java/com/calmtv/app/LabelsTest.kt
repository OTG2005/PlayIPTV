package com.calmtv.app

import com.calmtv.app.data.Labels
import com.calmtv.app.data.XtreamParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LabelsTest {

    @Test fun qualityFromName() {
        assertEquals("FHD", Labels.quality("Sky News FHD"))
        assertEquals("HD", Labels.quality("UK | Sky News HD"))
        assertEquals("4K", Labels.quality("Sports 4K HDR"))
        assertEquals("FHD", Labels.quality("Film 1080p"))
        assertNull(Labels.quality("Shadow of the Hdra"))
        assertNull(Labels.quality("Cinema Prime"))
    }

    @Test fun qualityFromSize() {
        assertEquals("4K", Labels.quality(3840, 1600))
        assertEquals("FHD", Labels.quality(1920, 800))
        assertEquals("HD", Labels.quality(1280, 720))
        assertEquals("SD", Labels.quality(720, 576))
        assertNull(Labels.quality(0, 0))
    }

    @Test fun durations() {
        assertEquals("1h 54m", Labels.duration("01:54:00"))
        assertEquals("48m", Labels.duration("00:48:10"))
        assertEquals("54m", Labels.duration("54:10"))
        assertEquals("2h", Labels.duration("120"))
        assertEquals("40s", Labels.duration("00:00:40"))
        assertEquals("1h 54min", Labels.duration("1h 54min"))
        assertNull(Labels.duration("00:00:00"))
        assertNull(Labels.duration(" "))
    }

    @Test fun shortTimes() {
        assertEquals("1h 30m", Labels.short(90 * 60_000L))
        assertEquals("18m", Labels.short(18 * 60_000L + 5_000))
        assertEquals("0s", Labels.short(-5))
    }

    @Test fun initials() {
        assertEquals("SN", Labels.initials("Sky News HD"))
        assertEquals("CP", Labels.initials("Cinema Prime"))
        assertEquals("S1", Labels.initials("UK: Sports 1 FHD"))
        assertEquals("EU", Labels.initials("Euronews"))
        assertEquals("HD", Labels.initials("HD"))
        assertEquals("•", Labels.initials(""))
        assertEquals("ال", Labels.initials("الجزيرة"))
    }

    @Test fun movieQualityAndAudio() {
        fun info(video: String, audio: String) = XtreamParser.vodInfo("1", XtreamParser.parse("""{"info":{"name":"F","video":$video,"audio":$audio}}"""))
        val full = info("""{"width":1920,"height":"804"}""", """{"channels":6}""")
        assertEquals("FHD", full.quality)
        assertEquals("5.1 Surround", full.audio)
        // Panels send [] when they don't know.
        val none = info("[]", "[]")
        assertNull(none.quality)
        assertNull(none.audio)
    }

    @Test fun seriesBackdrop() {
        val s = XtreamParser.series(XtreamParser.parse("""[{"series_id":1,"name":"A","backdrop_path":["b.jpg"]},{"series_id":2,"name":"B","backdrop_path":[]}]"""))
        assertEquals("b.jpg", s[0].backdrop)
        assertNull(s[1].backdrop)
    }
}
