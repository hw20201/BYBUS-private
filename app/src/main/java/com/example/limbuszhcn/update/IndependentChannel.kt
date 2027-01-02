package com.example.limbuszhcn.update

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Path
import java.util.concurrent.CancellationException

internal data class GameOffer(val code: Long, val name: String, val size: Long, val play: PlayPlan? = null) {
    val downloadBytes: Long get() = play?.files?.sumOf { it.downloadBytes } ?: 0L
    val incremental: Boolean get() = play != null && play.files.isNotEmpty() &&
        play.files.all { it.downloadBytes in 1 until it.size } && downloadBytes in 1 until size
}

internal data class GameDownloadTarget(val independent: Boolean, val installed: Long?, val imported: Long?) {
    val current: Long get() = maxOf(installed ?: 0L, imported ?: 0L)

    fun accepts(offer: GameOffer): Boolean = canCheckAurora && offer.code > current &&
        offer.play?.from == current && offer.incremental
}

/** A listing without a full set of applicable patches is informational only. */
internal data class GameChannelCheck(val latest: GameOffer) {
    fun updateFor(target: GameDownloadTarget): GameOffer? = latest.takeIf(target::accepts)
}

internal object IndependentChannel {
    private val rangeFormat = Regex("""bytes (\d+)-(\d+)/(\d+)""")

    private fun open(address: String, range: String? = null): HttpURLConnection {
        var url = URL(address)
        repeat(5) {
            require(AuroraGameSource.allowed(url)) { "安装包下载地址不在允许的渠道内" }
            val connection = url.openConnection() as HttpURLConnection
            try {
                connection.instanceFollowRedirects = false
                connection.useCaches = false
                connection.connectTimeout = 9000
                connection.readTimeout = 18000
                connection.setRequestProperty("Accept-Encoding","identity")
                connection.setRequestProperty("User-Agent","Mozilla/5.0 BYBUS/1")
                if (range != null) connection.setRequestProperty("Range", range)
                if (connection.responseCode !in listOf(301,302,303,307,308)) return connection
                val target = URL(url, requireNotNull(connection.getHeaderField("Location")))
                require(AuroraGameSource.allowed(target))
                url = target
            } catch (e: Exception) {
                connection.disconnect()
                throw e
            }
            connection.disconnect()
        }
        error("更新源跳转次数过多")
    }

    fun checkedRange(header: String?): LongRange {
        val match = requireNotNull(rangeFormat.matchEntire(header.orEmpty()))
        val (first,last,total) = match.groupValues.drop(1).map(String::toLong)
        require(total in 1..GamePackageFiles.MAX_BYTES && first in 0 until total && last == total-1)
        return first..last
    }

    fun requireSpace(directory: Path, size: Long) {
        require(size in 1..GamePackageFiles.MAX_BYTES)
        // Android's NIO provider may not implement Files.getFileStore.
        require(directory.toFile().usableSpace > size * 2 + 512L * 1024 * 1024) {
            "剩余空间不足以下载并校验游戏，请腾出空间后重试。"
        }
    }

    fun transfer(file: Path, size: Long, cancelled: () -> Boolean,
        address: String, onBytes: (Long) -> Unit) {
        var written = 0L
        fun checkActive() {
            if (cancelled() || Thread.currentThread().isInterrupted) throw CancellationException("下载已取消")
        }
        // Retry only a bounded number of times. Resume at the first missing byte of this
        // same version. The full APK signatures and version must still pass after assembly.
        for (attempt in 0..2) {
            checkActive()
            try {
                val c = open(address, if (written>0) "bytes=$written-" else null)
                try {
                    if (c.responseCode==200) { written=0L }
                    else if (c.responseCode==206) {
                        val range=checkedRange(c.getHeaderField("Content-Range"))
                        check(range.first==written && range.last+1==size)
                    } else throw IOException()
                    check(c.contentLengthLong<0 || c.contentLengthLong==size-written)
                    c.inputStream.use { input ->
                        file.toFile().outputStreamForUpdate(written).use { out ->
                            val buf=ByteArray(128*1024)
                            var reported=-1
                            while(true) {
                                checkActive()
                                val n=input.read(buf)
                                if(n<0)break
                                check(n <= size-written)
                                out.write(buf,0,n)
                                written+=n
                                val done=(written/1048576).toInt()
                                if (done!=reported) { onBytes(written); reported=done }
                            }
                        }
                    }
                    if(written!=size) throw IOException()
                    checkActive()
                    return
                } finally { c.disconnect() }
            } catch (error: CancellationException) { throw error }
            catch (_: IOException) {
                if (attempt==2 || written==size) break
            } catch (_: Exception) { break }
        }
        error("下载未完成或源文件发生变化，请重新检查。原有游戏仍可用。")
    }

    private fun java.io.File.outputStreamForUpdate(offset:Long): java.io.FileOutputStream {
        check(offset==0L || length()==offset)
        return java.io.FileOutputStream(this, offset>0)
    }
}
