package com.calmtv.app

import com.calmtv.app.data.XtreamParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class XtreamParserTest {

    private fun p(s: String) = XtreamParser.parse(s)

    @Test fun loginOkWithStringAuth() {
        val r = XtreamParser.login(p("""{"user_info":{"auth":"1","status":"Active","exp_date":"1767225600","allowed_output_formats":["m3u8","ts"]},"server_info":{}}"""))
        assertTrue(r.ok)
        assertEquals(listOf("m3u8", "ts"), r.formats)
        assertEquals(1767225600L, r.expires)
    }

    @Test fun loginRejected() {
        assertFalse(XtreamParser.login(p("""{"user_info":{"auth":0}}""")).ok)
        assertFalse(XtreamParser.login(p("""{"user_info":{"auth":1,"status":"Expired"}}""")).ok)
        assertFalse(XtreamParser.login(p("""[]""")).ok)
    }

    @Test fun loginNullExpiry() {
        val r = XtreamParser.login(p("""{"user_info":{"auth":1,"status":"Active","exp_date":null}}"""))
        assertTrue(r.ok); assertNull(r.expires)
    }

    @Test fun streamsWithMixedTypes() {
        val live = XtreamParser.liveStreams(p("""[
            {"stream_id":101,"name":"News","stream_icon":null,"category_id":"5"},
            {"stream_id":"102","name":"Sport","stream_icon":"","category_id":5},
            {"name":"no id"}
        ]"""))
        assertEquals(2, live.size)
        assertEquals("101", live[0].id)
        assertNull(live[0].icon)
        assertNull(live[1].icon)
        assertEquals("5", live[1].categoryId)

        val vod = XtreamParser.vodStreams(p("""[{"stream_id":7,"name":"Film","rating":"7.40","container_extension":"mkv"},{"stream_id":8,"name":"B","rating":0}]"""))
        assertEquals("7.4", vod[0].rating)
        assertEquals("mkv", vod[0].ext)
        assertNull(vod[1].rating)
        assertEquals("mp4", vod[1].ext)
    }

    @Test fun duplicateIdsAreDropped() {
        val live = XtreamParser.liveStreams(p("""[{"stream_id":1,"name":"A"},{"stream_id":"1","name":"A again"},{"stream_id":2,"name":"B"}]"""))
        assertEquals(listOf("1", "2"), live.map { it.id })
        val s = XtreamParser.seriesInfo("9", p("""{"episodes":{"1":[{"id":"5","episode_num":1},{"id":"5","episode_num":1}]}}"""))
        assertEquals(1, s.seasons[1]!!.size)
    }

    @Test fun seriesInfoEpisodesAsObject() {
        val s = XtreamParser.seriesInfo("9", p("""{
            "info":{"name":"Show","cover":"c.jpg","backdrop_path":["b.jpg"],"releaseDate":"2019-03-01","rating":"8"},
            "episodes":{"2":[{"id":"22","episode_num":"1","title":"Two-one","container_extension":"mp4","info":[]}],
                        "1":[{"id":"12","episode_num":2,"title":"One-two","info":{"duration":"00:42:00"}},
                             {"id":"11","episode_num":1,"title":"One-one"}]}
        }"""))
        assertEquals(listOf(1, 2), s.seasons.keys.toList())
        assertEquals(listOf("11", "12"), s.seasons[1]!!.map { it.id })
        assertEquals("00:42:00", s.seasons[1]!![1].duration)
        assertEquals("b.jpg", s.backdrop)
        assertEquals("2019", s.year)
    }

    @Test fun seriesInfoEpisodesAsArrayAndEmptyInfo() {
        val s = XtreamParser.seriesInfo("9", p("""{"info":[],"episodes":[[{"id":"1","season":3,"episode_num":1}]]}"""), "Fallback")
        assertEquals("Fallback", s.name)
        assertEquals(listOf(3), s.seasons.keys.toList())
        val empty = XtreamParser.seriesInfo("9", p("""{"info":{},"episodes":[]}"""))
        assertTrue(empty.seasons.isEmpty())
    }

    @Test fun vodInfoWithEmptyInfoArray() {
        val v = XtreamParser.vodInfo("5", p("""{"info":[],"movie_data":{"stream_id":5,"name":"Film","container_extension":"avi"}}"""))
        assertEquals("Film", v.name)
        assertEquals("avi", v.ext)
    }

    @Test fun epgBase64() {
        val e = XtreamParser.shortEpg(p("""{"epg_listings":[
            {"title":"TW9ybmluZyBOZXdz","description":"VG9wIHN0b3JpZXM=","start_timestamp":"200","stop_timestamp":"300"},
            {"title":"RWFybHk=","description":"","start_timestamp":100,"stop_timestamp":200}
        ]}"""))
        assertEquals(listOf("Early", "Morning News"), e.map { it.title })
        assertEquals("Top stories", e[1].description)
        assertTrue(XtreamParser.shortEpg(p("""{"epg_listings":[]}""")).isEmpty())
    }

    @Test fun normalizeServer() {
        assertEquals("http://host.tv:8080", XtreamParser.normalizeServer("host.tv:8080")!!.base)
        assertEquals("http://host.tv:8080", XtreamParser.normalizeServer(" http://host.tv:8080/ ")!!.base)
        assertEquals("https://host.tv", XtreamParser.normalizeServer("https://host.tv/player_api.php?username=a&password=b")!!.base)
        val m3u = XtreamParser.normalizeServer("http://host.tv:80/get.php?username=me&password=secret&type=m3u_plus")!!
        assertEquals("http://host.tv", m3u.base)
        assertEquals("me", m3u.username)
        assertEquals("secret", m3u.password)
        assertEquals("http://host.tv/sub", XtreamParser.normalizeServer("host.tv/sub/")!!.base)
        assertNull(XtreamParser.normalizeServer("   "))
    }

    @Test fun streamedListsMatchParsedOnes() {
        fun names(json: String) = XtreamParser.streamList(json.byteInputStream(), XtreamParser::liveStream).map { it.name }
        assertEquals(listOf("A", "Ünï"), names("""[{"stream_id":1,"name":"A"},{"name":"no id"},{"stream_id":"2","name":"Ünï","x":{"y":[1,2]}}]"""))
        assertEquals(listOf("A"), names(" \n[{\"stream_id\":1,\"name\":\"A\"}]"))
        assertEquals(listOf("A"), names("\uFEFF[{\"stream_id\":1,\"name\":\"A\"}]"))
        // Some panels send an object instead of a list, or false when there is nothing.
        assertEquals(listOf("A"), names("""{"0":{"stream_id":1,"name":"A"}}"""))
        assertTrue(names("[]").isEmpty())
        assertTrue(names("false").isEmpty())
        assertTrue(runCatching { names("") }.isFailure)
        assertTrue(runCatching { names("""[{"stream_id":1,"na""") }.isFailure)
    }
}
