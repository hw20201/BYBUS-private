/*
 * Adapted from Aurora Store 4.8.6, util/BsPatch.kt.
 * SPDX-FileCopyrightText: 2026 Aurora OSS
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.example.limbuszhcn.update

import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.io.SequenceInputStream
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.util.concurrent.CancellationException
import java.util.zip.CRC32
import java.util.zip.CheckedInputStream
import java.util.zip.Inflater
import java.util.zip.InflaterInputStream

/** Rebuilds one signed APK in private staging. The caller must verify its digest and signer. */
internal object PlayPatch {
    private const val CHUNK = 64 * 1024
    private const val MAX_RECORDS = 4_194_304
    private const val GDIFF = 1
    private const val GZIPPED_GDIFF = 2
    private const val GZIPPED_BSDIFF = 3
    private const val GDIFF_MAGIC = 0xd1ffd1ff.toInt()
    private val magic = "ENDSLEY/BSDIFF43".toByteArray(Charsets.US_ASCII)

    fun apply(base: Path, patch: Path, output: Path, expectedSize: Long, cancelled: () -> Boolean) =
        apply(base, patch, output, expectedSize, null, cancelled)

    fun apply(base: Path, patch: Path, output: Path, expectedSize: Long, format: Int?, cancelled: () -> Boolean) {
        fun checkpoint() {
            if (Thread.currentThread().isInterrupted || cancelled()) throw CancellationException()
        }
        checkpoint()
        require(expectedSize in 1..GamePackageFiles.MAX_BYTES &&
            Files.size(patch) in 1..GamePackageFiles.MAX_BYTES) { "增量包或目标大小异常" }
        var created = false
        try {
            RandomAccessFile(base.toFile(), "r").use { old ->
                require(old.length() in 1..GamePackageFiles.MAX_BYTES) { "原安装包大小异常" }
                Files.newInputStream(patch).buffered(CHUNK).use { raw ->
                    raw.mark(2)
                    val gzip = raw.read() == 0x1f && raw.read() == 0x8b
                    raw.reset()
                    require(format == null || if (gzip) format == GZIPPED_GDIFF || format == GZIPPED_BSDIFF
                        else format == GDIFF) { "增量包压缩格式不匹配" }
                    Files.newOutputStream(output, StandardOpenOption.CREATE_NEW).use { file ->
                        created = true
                        file.buffered(CHUNK).use { out ->
                            fun rebuild(input: InputStream) {
                                val data = DataInputStream(input.buffered(CHUNK))
                                data.mark(4)
                                if (data.readInt() == GDIFF_MAGIC) {
                                    require(format != GZIPPED_BSDIFF && data.readUnsignedByte() == 4) {
                                        "增量包格式或版本不匹配"
                                    }
                                    replayGdiff(old, data, out, expectedSize, ::checkpoint)
                                } else {
                                    require(format == null || format == GZIPPED_BSDIFF) { "增量包格式不匹配" }
                                    data.reset()
                                    replayBsdiff(old, data, out, expectedSize, ::checkpoint)
                                }
                                require(data.read() == -1) { "增量包末尾有多余数据" }
                            }
                            if (gzip) readGzip(raw, ::checkpoint, ::rebuild) else rebuild(raw)
                        }
                    }
                }
            }
            checkpoint()
        } catch (failure: Throwable) {
            if (created) runCatching { Files.deleteIfExists(output) }.onFailure(failure::addSuppressed)
            throw failure
        }
    }

    // GDIFF v4 (https://www.w3.org/TR/NOTE-gdiff-19970901). Play serves this for
    // Unity data splits. DATA appends literals and COPY reads an absolute old-file range.
    private fun replayGdiff(old: RandomAccessFile, input: DataInputStream, out: OutputStream,
        size: Long, checkpoint: () -> Unit) {
        val bytes = ByteArray(CHUNK)
        val oldSize = old.length()
        var left = size
        var records = 0
        while (true) {
            checkpoint()
            val command = input.readUnsignedByte()
            if (command == 0) {
                require(left == 0L) { "增量包提前结束" }
                return
            }
            require(++records <= MAX_RECORDS) { "增量包指令过多" }
            val position = when (command) {
                in 249..251 -> input.readUnsignedShort().toLong()
                in 252..254 -> input.readInt().toLong()
                255 -> input.readLong()
                else -> null
            }
            var length = when (command) {
                249, 252 -> input.readUnsignedByte()
                247, 250, 253 -> input.readUnsignedShort()
                248, 251, 254, 255 -> input.readInt()
                else -> command
            }
            require(length > 0 && length <= left) { "增量包指令超出目标大小" }
            if (position != null) {
                require(position in 0..(oldSize - length)) { "增量包复制范围超出原安装包" }
                old.seek(position)
            }
            while (length > 0) {
                checkpoint()
                val count = minOf(length, CHUNK)
                if (position == null) input.readFully(bytes, 0, count) else old.readFully(bytes, 0, count)
                out.write(bytes, 0, count)
                left -= count
                length -= count
            }
        }
    }

    // BSDIFF43 uses sign-magnitude little-endian 64-bit integers.
    private fun DataInputStream.offset(): Long {
        val bits = java.lang.Long.reverseBytes(readLong())
        return if (bits < 0) -(bits and Long.MAX_VALUE) else bits
    }

    private fun replayBsdiff(old: RandomAccessFile, input: DataInputStream, out: OutputStream,
        size: Long, checkpoint: () -> Unit) {
        val header = ByteArray(magic.size)
        input.readFully(header)
        require(header.contentEquals(magic) && input.offset() == size) { "增量包格式或目标大小不匹配" }
        val data = ByteArray(CHUNK)
        val source = ByteArray(CHUNK)
        val oldSize = old.length()
        var cursor = 0L
        var left = size
        var records = 0
        while (left > 0) {
            checkpoint()
            require(++records <= MAX_RECORDS) { "增量包指令过多" }
            val add = input.offset()
            val copy = input.offset()
            val seek = input.offset()
            require(add in 0..left && copy in 0..(left - add)) { "增量包指令超出目标大小" }
            // Play's 511 -> 517 ARM64 patch has consecutive relative seeks. Each
            // consumes a control triple and counts against MAX_RECORDS, even without output.
            require(add != 0L || copy != 0L || seek != 0L) { "增量包指令未推进" }

            // A BSDIFF run can straddle either edge of the old file. Out-of-file bytes
            // contribute zero. Bound the relative seek before adding untrusted integers.
            val after = cursor + add
            require(seek in (-size - after)..(oldSize + size - after)) { "增量包偏移异常" }
            var diff = add
            var extra = copy
            while (diff > 0 || extra > 0) {
                checkpoint()
                val count = minOf(if (diff > 0) diff else extra, CHUNK.toLong()).toInt()
                input.readFully(data, 0, count)
                if (diff > 0) {
                    val start = maxOf(cursor, 0L)
                    val end = minOf(cursor + count, oldSize)
                    if (start < end) {
                        val length = (end - start).toInt()
                        val at = (start - cursor).toInt()
                        old.seek(start)
                        old.readFully(source, 0, length)
                        for (i in 0 until length) data[at + i] = (data[at + i] + source[i]).toByte()
                    }
                    cursor += count
                    diff -= count
                } else extra -= count
                out.write(data, 0, count)
                left -= count
            }
            cursor += seek
        }
    }

    // GZIPInputStream can silently accept junk after a member. Validate exactly one
    // RFC 1952 member, including any trailer bytes already buffered by the inflater.
    private fun readGzip(raw: InputStream, checkpoint: () -> Unit, consume: (InputStream) -> Unit) {
        val crc = CRC32()
        val header = DataInputStream(CheckedInputStream(raw, crc))
        require(header.readUnsignedShort() == 0x1f8b && header.readUnsignedByte() == 8)
        val flags = header.readUnsignedByte()
        require(flags and 0xe0 == 0)
        repeat(6) { header.readUnsignedByte() }
        if (flags and 4 != 0) {
            val length = header.readUnsignedByte() or (header.readUnsignedByte() shl 8)
            repeat(length) { header.readUnsignedByte() }
        }
        for (flag in intArrayOf(8, 16)) if (flags and flag != 0) {
            var count = 0
            while (header.readUnsignedByte() != 0) require(++count <= CHUNK)
        }
        if (flags and 2 != 0) {
            val expected = crc.value.toInt() and 0xffff
            require(expected == (header.readUnsignedByte() or (header.readUnsignedByte() shl 8)))
        }
        crc.reset()
        val inflater = Inflater(true)
        try {
            val body = object : InflaterInputStream(raw, inflater, CHUNK) {
                override fun fill() {
                    checkpoint()
                    super.fill()
                }
                fun trailer(): DataInputStream {
                    val unread = inflater.remaining
                    return DataInputStream(SequenceInputStream(ByteArrayInputStream(buf, len - unread, unread), raw))
                }
            }
            consume(CheckedInputStream(body, crc))
            require(inflater.finished())
            val footer = body.trailer()
            require(Integer.reverseBytes(footer.readInt()) == crc.value.toInt() &&
                Integer.reverseBytes(footer.readInt()) == inflater.bytesWritten.toInt() &&
                footer.read() == -1) { "增量包压缩校验失败或有多余数据" }
        } finally {
            inflater.end()
        }
    }
}
