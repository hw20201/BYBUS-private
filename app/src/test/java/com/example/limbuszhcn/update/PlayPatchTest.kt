package com.example.limbuszhcn.update

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.IOException
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.util.concurrent.CancellationException
import java.util.zip.CRC32
import java.util.zip.GZIPOutputStream

class PlayPatchTest {
    @get:Rule val folder = TemporaryFolder()
    private val base by lazy { Files.write(folder.newFile("old.apk").toPath(), "abcdefg".toByteArray()) }
    private val patch by lazy { folder.newFile("patch").toPath() }
    private val output by lazy { folder.root.toPath().resolve("rebuilt.apk") }

    private fun stream(block: DataOutputStream.() -> Unit): ByteArray = ByteArrayOutputStream().apply {
        DataOutputStream(this).use(block)
    }.toByteArray()

    private fun gzip(bytes: ByteArray) = ByteArrayOutputStream().apply {
        GZIPOutputStream(this).use { it.write(bytes) }
    }.toByteArray()

    private fun gdiff(block: DataOutputStream.() -> Unit) = stream {
        writeInt(0xd1ffd1ff.toInt())
        writeByte(4)
        block()
    }

    private fun bsdiff(size: Long, block: DataOutputStream.() -> Unit) = stream {
        writeBytes("ENDSLEY/BSDIFF43")
        offset(size)
        block()
    }

    private fun DataOutputStream.offset(value: Long) {
        writeLong(java.lang.Long.reverseBytes(if (value < 0) -value or Long.MIN_VALUE else value))
    }

    private fun DataOutputStream.record(diff: Long, extra: Long, seek: Long) {
        offset(diff)
        offset(extra)
        offset(seek)
    }

    private fun rebuild(bytes: ByteArray, size: Long, format: Int? = null, cancelled: () -> Boolean = { false }) {
        Files.write(patch, bytes)
        if (format == null) PlayPatch.apply(base, patch, output, size, cancelled)
        else PlayPatch.apply(base, patch, output, size, format, cancelled)
    }

    private fun reject(bytes: ByteArray, size: Long = 1, format: Int? = null) {
        val failure = runCatching { rebuild(bytes, size, format) }.exceptionOrNull()
        assertTrue("Expected a rejected patch, got $failure", failure is IllegalArgumentException || failure is IOException)
        assertFalse(Files.exists(output))
    }

    @Test fun playResourceSplitAcceptsEveryGdiffDataAndCopyWidth() {
        val literals = ByteArray(70_000) { it.toByte() }
        val bytes = gdiff {
            writeByte(1)
            writeBytes("A")
            writeByte(247)
            writeShort(2)
            writeBytes("BC")
            writeByte(248)
            writeInt(literals.size)
            write(literals)
            for (op in 249..255) {
                writeByte(op)
                val position = 255 - op
                when (op) {
                    in 249..251 -> writeShort(position)
                    in 252..254 -> writeInt(position)
                    else -> writeLong(position.toLong())
                }
                when (op) {
                    249, 252 -> writeByte(1)
                    250, 253 -> writeShort(1)
                    else -> writeInt(1)
                }
            }
            writeByte(0)
        }
        val expected = "ABC".toByteArray() + literals + "gfedcba".toByteArray()
        rebuild(gzip(bytes), expected.size.toLong(), 2)
        assertArrayEquals(expected, Files.readAllBytes(output))
        assertArrayEquals("abcdefg".toByteArray(), Files.readAllBytes(base))
    }

    @Test fun gdiffCopySpansMultipleBuffersAndUsesUnsignedOffsetsAndLengths() {
        val old = ByteArray(220_000) { it.toByte() }
        Files.write(base, old)
        val bytes = gdiff {
            writeByte(250)
            writeShort(65_535)
            writeShort(65_535)
            writeByte(254)
            writeInt(70_000)
            writeInt(150_000)
            writeByte(0)
        }
        rebuild(bytes, 215_535, 1)
        assertArrayEquals(old.copyOfRange(65_535, 131_070) + old.copyOfRange(70_000, 220_000), Files.readAllBytes(output))
    }

    @Test fun gdiffRejectsNegativeLengthsOverflowingPositionsAndOutOfRangeCopies() {
        reject(gdiff { writeByte(255); writeLong(Long.MAX_VALUE); writeInt(1); writeByte(0) })
        reject(gdiff { writeByte(252); writeInt(-1); writeByte(1); writeByte(0) })
        reject(gdiff { writeByte(249); writeShort(6); writeByte(2); writeByte(0) }, 2)
        reject(gdiff { writeByte(248); writeInt(-1); writeByte(0) })
        reject(gdiff { writeByte(247); writeShort(0); writeByte(0) })
        reject(gdiff { writeByte(1); writeByte(7); writeByte(1); writeByte(1); writeByte(0) })
    }

    @Test fun gdiffRequiresVersionFourExactLengthAndOneEndMarker() {
        val valid = gdiff { writeByte(1); writeByte(42); writeByte(0) }
        reject(valid.copyOf().apply { this[4] = 5 })
        reject(valid.copyOf(valid.size - 1))
        reject(valid.copyOf(valid.size - 2))
        reject(valid + 0.toByte())
        reject(valid, 2)
        reject(gdiff { writeByte(0) })
    }

    @Test fun playArm64BsdiffPermitsSeekOnlyRecordAndSignedRelativeSeeks() {
        val bytes = bsdiff(6) {
            record(0, 0, 5)
            record(2, 2, -7)
            write(byteArrayOf(1, -1))
            writeBytes("!?")
            record(2, 0, 0)
            write(byteArrayOf(-1, 1))
        }
        rebuild(gzip(bytes), 6, 3)
        assertArrayEquals("gf!?`c".toByteArray(), Files.readAllBytes(output))
    }

    @Test fun consecutiveRelativeSeeksInPlayArm64PatchAreCumulative() {
        val bytes = bsdiff(4) {
            record(1, 0, 2)
            writeByte(0)
            record(0, 0, -2)
            record(0, 0, 3)
            record(3, 0, 0)
            write(byteArrayOf(0, 0, 0))
        }
        rebuild(gzip(bytes), 4, 3)
        assertArrayEquals("aefg".toByteArray(), Files.readAllBytes(output))
    }

    @Test fun bsdiffTreatsBytesBeforeAndAfterBaseAsZerosAndWrapsBytes() {
        Files.write(base, byteArrayOf(-1, 1))
        val bytes = bsdiff(4) {
            record(0, 0, -1)
            record(4, 0, 0)
            write(byteArrayOf(42, 1, 1, 17))
        }
        rebuild(bytes, 4)
        assertArrayEquals(byteArrayOf(42, 0, 2, 17), Files.readAllBytes(output))
    }

    @Test fun bsdiffRejectsNonProgressOverflowAndBadRecordSizes() {
        reject(bsdiff(1) { record(0, 0, 0) })
        reject(bsdiff(1) { record(0, 0, 1); record(0, 0, -1) })
        reject(bsdiff(1) { record(0, 0, 1); record(0, 0, Long.MAX_VALUE); record(0, 1, 0); writeByte(1) })
        reject(bsdiff(1) { record(1, 0, Long.MAX_VALUE); writeByte(1) })
        reject(bsdiff(1) { record(-1, 1, 0); writeByte(1) })
        reject(bsdiff(1) { record(1, Long.MAX_VALUE, 0); writeByte(1) })
        reject(bsdiff(1) { record(0, 1, 0) })
        reject(bsdiff(2) { record(0, 1, 0); writeByte(1) })
        reject(bsdiff(1) { record(0, 1, 0); writeShort(1) })
        reject(bsdiff(1) { record(0, 1, 0); writeByte(1) }.apply { this[4] = 5 })
    }

    @Test fun requestedFormatMustMatchCompressionAndPatchMagic() {
        val g = gdiff { writeByte(1); writeByte(1); writeByte(0) }
        val b = bsdiff(1) { record(0, 1, 0); writeByte(1) }
        reject(gzip(g), format = 3)
        reject(gzip(b), format = 2)
        reject(g, format = 2)
        reject(b, format = 3)
        reject(gzip(g), format = 1)
        reject(gzip(b), format = 4)
    }

    @Test fun gzipChecksHeaderTrailerAndRejectsTrailingBytesAndMultipleMembers() {
        val valid = gzip(gdiff { writeByte(1); writeByte(7); writeByte(0) })
        for (i in listOf(2, 3, valid.size - 8, valid.size - 4)) {
            reject(valid.copyOf().apply { this[i] = (this[i].toInt() xor 0x80).toByte() })
        }
        reject(valid + 0.toByte())
        reject(valid + valid)
        for (length in valid.indices) reject(valid.copyOf(length))
    }

    @Test fun gzipSupportsOptionalExtraNameCommentAndHeaderChecksum() {
        val valid = gzip(gdiff { writeByte(1); writeByte(7); writeByte(0) })
        val header = valid.copyOf(10).apply { this[3] = 30 } + byteArrayOf(2, 0, 7, 8, 65, 0, 66, 0)
        val crc = CRC32().apply { update(header) }.value.toInt()
        val full = header + byteArrayOf(crc.toByte(), (crc ushr 8).toByte()) + valid.copyOfRange(10, valid.size)
        reject(full.copyOf().apply { this[12] = 1 })
        rebuild(full, 1)
        assertArrayEquals(byteArrayOf(7), Files.readAllBytes(output))
    }

    @Test fun cancellationDuringLargeGdiffCopyDeletesPartialOutputAndPreservesSource() {
        val old = ByteArray(200_000) { it.toByte() }
        Files.write(base, old)
        val bytes = gzip(gdiff { writeByte(254); writeInt(0); writeInt(old.size); writeByte(0) })
        assertThrows(CancellationException::class.java) {
            rebuild(bytes, old.size.toLong(), 2) { Files.exists(output) && Files.size(output) > 0 }
        }
        assertFalse(Files.exists(output))
        assertArrayEquals(old, Files.readAllBytes(base))
    }

    @Test fun neverOverwritesOrDeletesAnExistingDestination() {
        val existing = byteArrayOf(5, 4, 3)
        Files.write(output, existing)
        assertThrows(FileAlreadyExistsException::class.java) {
            rebuild(bsdiff(1) { record(0, 1, 0); writeByte(1) }, 1)
        }
        assertArrayEquals(existing, Files.readAllBytes(output))
    }

    @Test fun invalidFileSizesAndPrecancelledOperationsNeverProduceAnApk() {
        val bytes = gdiff { writeByte(1); writeByte(8); writeByte(0) }
        reject(bytes, 0)
        reject(bytes, GamePackageFiles.MAX_BYTES + 1)
        reject(byteArrayOf())
        assertThrows(CancellationException::class.java) { rebuild(bytes, 1) { true } }
        Files.write(base, byteArrayOf())
        reject(bytes)
    }
}
