package com.example.limbuszhcn.tracking

import com.example.limbuszhcn.selfupdate.UpdateHttpException
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.util.concurrent.CancellationException

/** Prefer the official JSON endpoint. A page fallback does not consume REST quota. */
internal object ZeroUpstreamRelease {
    data class Page(val url: String, val text: String)

    fun latest(report: (String) -> Unit = {}, read: (String) -> Page = ::read): String {
        val started = System.nanoTime()
        fun log(message: String) {
            runCatching { report("$message elapsedMs=${(System.nanoTime() - started) / 1_000_000}") }
        }
        val primary = try {
            return apiRelease(read).also { log("api=ok") }
        } catch (error: Exception) {
            if (error is CancellationException || Thread.currentThread().isInterrupted) throw error
            log("api=${error.javaClass.simpleName} status=${(error as? UpdateHttpException)?.status ?: 0}")
            error
        }
        try {
            return fetch(read).also {
                GitHubSnapshotCodec.parseResponse(it, System.currentTimeMillis())
                log("page=ok")
            }
        } catch (error: Exception) {
            if (error is CancellationException || Thread.currentThread().isInterrupted) throw error
            log("page=${error.javaClass.simpleName} status=${(error as? UpdateHttpException)?.status ?: 0}")
            if (error is UpdateHttpException && error.retryAfterMillis > 0) throw error
            if (primary !== error) primary.addSuppressed(error)
            throw primary
        }
    }

    private fun apiRelease(read: (String) -> Page): String {
        val response = read(ZeroGitHub.API)
        require(response.url == ZeroGitHub.API)
        val snapshot = GitHubSnapshotCodec.parseResponse(response.text, System.currentTimeMillis())
        val release = JSONObject(response.text)
        val assets = release.getJSONArray("assets")
        val name = "LimbusLocalize_${snapshot.tag}.7z"
        val asset = (0 until assets.length()).mapNotNull { assets.optJSONObject(it) }
            .single { it.optString("name") == name }
        require(asset.getString("browser_download_url") == "${ZeroGitHub.RELEASES}/download/${snapshot.tag}/$name")
        require(asset.getString("digest").matches(Regex("sha256:[a-fA-F0-9]{64}")))
        require(asset.getLong("size") in 1..64L * 1024 * 1024)
        return response.text
    }

    // A signed tag also renders the commit's verification time. Only the release header
    // identifies the publication. Older layouts have just one timestamp.
    private fun publishedAt(html: String): String {
        val time = """<relative-time\b[^>]*\bdatetime="([^"]+)"[^>]*>"""
        val header = Regex("""released\s+this\s*""" + time, RegexOption.IGNORE_CASE)
            .findAll(html).map { it.groupValues[1] }.toList()
        val date = if (header.isNotEmpty()) header.single()
            else Regex(time, RegexOption.IGNORE_CASE).findAll(html).single().groupValues[1]
        return Instant.parse(date).toString()
    }

    fun fetch(read: (String) -> Page = ::read): String {
        val page = read("${ZeroGitHub.RELEASES}/latest")
        require(page.url.startsWith("${ZeroGitHub.RELEASES}/tag/"))
        val tag = page.url.removePrefix("${ZeroGitHub.RELEASES}/tag/")
        require(tag.matches(Regex("[0-9]{1,18}")) && tag.toLong() > 0)
        val published = publishedAt(page.text)
        val assetsUrl = "${ZeroGitHub.RELEASES}/expanded_assets/$tag"
        val assets = read(assetsUrl)
        require(assets.url == assetsUrl)
        val name = "LimbusLocalize_$tag.7z"
        val path = "/LocalizeLimbusCompany/LocalizeLimbusCompany/releases/download/$tag/$name"
        val row = Regex("<li\\b[^>]*>[\\s\\S]*?</li>", RegexOption.IGNORE_CASE).findAll(assets.text)
            .map { it.value }.single { it.contains("href=\"$path\"") }
        val digest = Regex("\\bvalue=\"(sha256:[a-fA-F0-9]{64})\"").findAll(row)
            .map { it.groupValues[1] }.toList().single()
        return JSONObject().apply {
            put("tag_name", tag); put("published_at", published)
            put("html_url", "${ZeroGitHub.RELEASES}/tag/$tag")
            put("draft", false); put("prerelease", false)
            put("assets", JSONArray().put(JSONObject().apply {
                put("name", name); put("browser_download_url", "https://github.com$path"); put("digest", digest)
            }))
        }.toString()
    }

    internal fun read(address: String): Page {
        val api = address == ZeroGitHub.API
        var url = if (api) address else com.example.limbuszhcn.update.FreshMetadataRequest.address(address)
        val deadline = System.nanoTime() + 20_000_000_000L
        repeat(4) {
            val original = com.example.limbuszhcn.update.FreshMetadataRequest.original(url)
            if (api) require(original == ZeroGitHub.API)
            else require(original.matches(Regex(Regex.escape(ZeroGitHub.RELEASES) + "/(?:latest|tag/[0-9]{1,18}|expanded_assets/[0-9]{1,18})")))
            val connection = URL(url).openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "GET"
                connection.instanceFollowRedirects = false
                connection.useCaches = false
                connection.connectTimeout = if (api) 8_000 else 5_000
                connection.readTimeout = if (api) 12_000 else 7_000
                connection.setRequestProperty("Cache-Control", "no-cache")
                connection.setRequestProperty("User-Agent", ZeroGitHub.USER_AGENT)
                connection.setRequestProperty("Accept", if (api) "application/vnd.github+json" else "text/html")
                val status = connection.responseCode
                if (!api && status in listOf(301, 302, 303, 307, 308)) {
                    url = URL(URL(url), connection.getHeaderField("Location") ?: throw IOException("发布地址失效")).toString()
                    return@repeat
                }
                if (status != 200) throw UpdateHttpException.fromResponse(status,
                    connection.getHeaderField("X-RateLimit-Remaining"), connection.getHeaderField("X-RateLimit-Reset"),
                    connection.getHeaderField("Retry-After"), connection.getHeaderField("Date"), "", System.currentTimeMillis())
                require(connection.contentLengthLong <= 1024 * 1024)
                val bytes = java.io.ByteArrayOutputStream()
                connection.inputStream.use { input ->
                    val buffer = ByteArray(8192)
                    while (true) {
                        if (Thread.currentThread().isInterrupted || System.nanoTime() > deadline) throw IOException("GitHub 查询超时")
                        val count = input.read(buffer)
                        if (count < 0) break
                        require(bytes.size() + count <= 1024 * 1024)
                        bytes.write(buffer, 0, count)
                    }
                }
                return Page(original, bytes.toString("UTF-8"))
            } finally { connection.disconnect() }
        }
        throw IOException("发布地址跳转过多")
    }
}
