package com.example.limbuszhcn.update

import android.content.ContextWrapper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.DataOutputStream
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import java.util.concurrent.CancellationException
import java.util.zip.GZIPOutputStream
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PlayPatchDeviceTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext
    @get:Rule val folder = TemporaryFolder(app.cacheDir)

    @Test fun androidRebuildsBothGzipFormatsAndDiscardsCancelledOutput() {
        val old = folder.newFile().apply { writeText("abcdefg") }
        val patch = folder.newFile()
        val output = File(folder.root, "rebuilt.apk")
        fun rebuild(format: Int, cancel: () -> Boolean = { false }) =
            PlayPatch.apply(old.toPath(), patch.toPath(), output.toPath(), 3, format, cancel)
        DataOutputStream(GZIPOutputStream(patch.outputStream())).use {
            it.writeInt(0xd1ffd1ff.toInt())
            it.writeByte(4)
            it.writeByte(249)
            it.writeShort(2)
            it.writeByte(3)
            it.writeByte(0)
        }
        rebuild(2)
        assertEquals("cde", output.readText())
        Files.delete(output.toPath())
        DataOutputStream(GZIPOutputStream(patch.outputStream())).use {
            it.writeBytes("ENDSLEY/BSDIFF43")
            for (number in longArrayOf(3, 0, 0, 1, 0, 0, 2, 3, 0, 0)) {
                it.writeLong(java.lang.Long.reverseBytes(number))
            }
            it.write(byteArrayOf(0, 0, 0))
        }
        rebuild(3)
        assertEquals("def", output.readText())
        Files.delete(output.toPath())
        val failure = runCatching { rebuild(3) { output.exists() } }.exceptionOrNull()
        assertTrue(failure is CancellationException)
        assertFalse(output.exists())
        assertEquals("abcdefg", old.readText())
    }

    @Test fun cancelledAndStaleDownloadsClearOnlyStagingWithoutInstalling() {
        val isolated = object : ContextWrapper(app) {
            override fun getFilesDir(): File = folder.root
        }
        val installer = GamePackageInstaller(isolated)
        val stage = File(folder.root, "game-package-update/current")
        val target = GameDownloadTarget(true, 514, 514)
        val parts = listOf("base", "UnityDataAssetPack", "config.arm64_v8a").map { name ->
            val old = folder.newFile().apply { writeText(name) }
            val hash = MessageDigest.getInstance("SHA-256").digest(old.readBytes()).toLowerHex()
            PlayPart(name, "https://play.googleapis.com/test", 100, "a".repeat(64), 10,
                PlayPatchBase(old.toPath(), hash, if (name == "UnityDataAssetPack") 2 else 3))
        }
        val offer = GameOffer(517, "1.122.1", 300, true, GameMirror.AuroraPlay, play = PlayPlan(514, parts))
        fun attempt(current: GameDownloadTarget, cancel: Boolean) = runCatching {
            installer.prepareOnline(offer, current, { cancel }, { _, _ -> fail("Unexpected transfer") }, {})
        }.exceptionOrNull().also {
            assertFalse(stage.exists())
            assertFalse(installer.hasSession())
        }
        assertTrue(attempt(target, true) is CancellationException)
        assertTrue(attempt(GameDownloadTarget(true, 517, 517), false) is IllegalArgumentException)
        assertTrue(attempt(target.copy(independent = false), false) is IllegalArgumentException)
        parts.last().patch!!.path.toFile().writeText("new-generation")
        assertTrue(attempt(target, false) is IllegalArgumentException)
        assertEquals(listOf("base", "UnityDataAssetPack", "new-generation"),
            parts.map { it.patch!!.path.toFile().readText() })
    }
}
