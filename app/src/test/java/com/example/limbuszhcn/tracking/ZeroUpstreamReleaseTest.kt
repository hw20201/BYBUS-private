package com.example.limbuszhcn.tracking

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class ZeroUpstreamReleaseTest {
    private fun response(tag:String) = ZeroUpstreamRelease.fetch { url ->
        if (url.endsWith("/latest")) ZeroUpstreamRelease.Page("${ZeroGitHub.RELEASES}/tag/$tag",
            """<relative-time datetime="2026-11-28T05:51:27Z">now</relative-time>""")
        else ZeroUpstreamRelease.Page(url,"""<li><a href="/LocalizeLimbusCompany/LocalizeLimbusCompany/releases/download/$tag/LimbusLocalize_$tag.7z">file</a><clipboard-copy value="sha256:${"a".repeat(64)}"></clipboard-copy></li>""")
    }
    @Test fun directUpstreamCanAdvanceWithoutScheduledFeed() {
        assertEquals("2026112801",JSONObject(response("2026112801")).getString("tag_name"))
        assertEquals("2026112901",JSONObject(response("2026112901")).getString("tag_name"))
        assertEquals("sha256:${"a".repeat(64)}",JSONObject(response("2026112801")).getJSONArray("assets").getJSONObject(0).getString("digest"))
    }
    @Test fun rejectsWrongRepositoryAndMissingAsset() {
        assertThrows(IllegalArgumentException::class.java) { ZeroUpstreamRelease.fetch { ZeroUpstreamRelease.Page("https://github.com/other/tag/2026112801", "") } }
        assertThrows(NoSuchElementException::class.java) { ZeroUpstreamRelease.fetch { url ->
            ZeroUpstreamRelease.Page(if (url.endsWith("/latest")) "${ZeroGitHub.RELEASES}/tag/2026112801" else url, if(url.endsWith("/latest")) "<relative-time datetime=\"2026-11-28T05:51:27Z\">" else "")
        } }
    }

    @Test fun releaseTimeIgnoresCommitVerificationAndOtherDates() {
        val tag = "2027010101"
        val stamp = """<relative-time datetime="2026-12-25 14:39:38 UTC"></relative-time>"""
        val header = """released this
            <relative-time class="no-wrap" prefix="" datetime="2027-01-01T05:46:37Z">now</relative-time>"""
        for (html in listOf("$stamp $header", "$header Verified $stamp")) {
            val result = ZeroUpstreamRelease.fetch { url ->
                if (url.endsWith("/latest")) ZeroUpstreamRelease.Page("${ZeroGitHub.RELEASES}/tag/$tag", html)
                else ZeroUpstreamRelease.Page(url, """<li><a href="/LocalizeLimbusCompany/LocalizeLimbusCompany/releases/download/$tag/LimbusLocalize_$tag.7z">asset</a><clipboard-copy value="sha256:${"f".repeat(64)}"></clipboard-copy></li>""")
            }
            assertEquals("2027-01-01T05:46:37Z", JSONObject(result).getString("published_at"))
        }
    }

    @Test fun ambiguousPageOrFailedRequestUsesOnlyTheOfficialCheckedAsset() {
        val valid = JSONObject(response("2026112801"))
        val asset = valid.getJSONArray("assets").getJSONObject(0).put("size", 12345)
        valid.getJSONArray("assets").put(JSONObject().put("name", "unrelated.zip"))
        fun fallback(payload: String, offline: Boolean = false) = ZeroUpstreamRelease.latest { url ->
            if (url == ZeroGitHub.API) ZeroUpstreamRelease.Page(url, payload)
            else if (offline) throw java.io.IOException("offline")
            else ZeroUpstreamRelease.Page("${ZeroGitHub.RELEASES}/tag/2026112801",
                """<relative-time datetime="2026-09-01T00:00:00Z"><relative-time datetime="2026-10-01T00:00:00Z">""")
        }
        val json = valid.toString()
        for (failed in listOf(false, true))
            assertEquals("2026112801", JSONObject(fallback(json, failed)).getString("tag_name"))
        for (bad in listOf(json.replace("sha256:", "broken:"), json.replace("LocalizeLimbusCompany", "other"),
            json.replace("12345", "0"), json.replace("download", "wrong"),
            JSONObject(json).put("prerelease", true).toString())) {
            assertThrows(Exception::class.java) { fallback(bad) }
        }
        valid.getJSONArray("assets").put(asset)
        assertThrows(Exception::class.java) { fallback(valid.toString()) }
    }

    @Test fun cancellationAndQuotaWaitDoNotTriggerMoreRequests() {
        for (failure in listOf(java.util.concurrent.CancellationException(),
            com.example.limbuszhcn.selfupdate.UpdateHttpException(429, 60_000))) {
            var calls = 0
            assertSame(failure, assertThrows(Exception::class.java) {
                ZeroUpstreamRelease.latest { calls++; throw failure }
            })
            assertEquals(1, calls)
        }
    }
}
