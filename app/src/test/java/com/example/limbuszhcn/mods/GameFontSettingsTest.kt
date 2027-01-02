package com.example.limbuszhcn.mods

import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class GameFontSettingsTest {
    @get:Rule val temporary = TemporaryFolder()
    private val assets = Paths.get("src/main/assets")
    private val defaultFont = assets.resolve("runtime/ChineseFont.ttf")

    // 用随包默认字体冒充一个按需下载预设，避免测试依赖已移出 APK 的思源字体文件。
    private fun preset() = GameFontSettings.Preset(
        "source-han-sans", "思源黑体", "SourceHanSansSC-Regular.otf",
        ModStore.digest(defaultFont), Files.size(defaultFont))

    private fun settings(
        files: Path,
        presets: List<GameFontSettings.Preset> = listOf(preset()),
        fetch: (GameFontSettings.Preset) -> InputStream = { Files.newInputStream(defaultFont) }
    ) = GameFontSettings(files, fetch, presets)

    @Test fun presetDownloadsOnceThenReusesFontStoreAndSurvivesRestart() {
        val files = temporary.newFolder().toPath()
        var fetches = 0
        val settings = settings(files) { fetches++; Files.newInputStream(defaultFont) }
        assertEquals(2, settings.choices().size)
        assertEquals("sarasa", settings.choices().single { it.selected }.id)
        assertTrue(settings.choices().single { it.id == "source-han-sans" }.detail.contains("需下载"))

        settings.select("source-han-sans")
        assertEquals(1, fetches)
        assertEquals("source-han-sans", settings(files).choices().single { it.selected }.id)
        assertTrue(settings(files).choices().single { it.id == "source-han-sans" }.detail.contains("已下载"))
        assertTrue(ExtensionGate.FONTS.enabled(files))
        assertFalse(ExtensionGate.MODS.enabled(files))
        val store = ModStore(files.resolve("mods"))
        val active = store.list().single { it.fontRoles != 0 }
        assertEquals(GameFonts.BOTH, active.fontRoles)
        val directory = files.resolve("translation-cache/runtime-font")
        assertTrue(GameFonts.prepare(store, directory))
        val names = Files.readAllLines(directory.resolve("bybus-fonts.txt"))
        assertEquals(2, names.size)
        assertEquals(names[0], names[1])
        assertEquals(active.font!!.sha256, ModStore.digest(directory.resolve(names[0])))

        // 已下载后再次选用不再联网，老用户升级后同样直接复用。
        settings.select("sarasa")
        settings(files) { throw IOException("offline") }.select("source-han-sans")
        assertEquals(1, fetches)
        assertEquals("source-han-sans", settings(files).choices().single { it.selected }.id)

        settings.select("sarasa")
        assertFalse(GameFonts.enabled(files))
        assertFalse(Files.exists(files.resolve("translation-cache/runtime-font/bybus-fonts.txt")))
        assertEquals("sarasa", settings(files).choices().single { it.selected }.id)
    }

    @Test fun downloadFailureKeepsDefaultFontAndRetryWorks() {
        val files = temporary.newFolder().toPath()
        var online = false
        val settings = settings(files) {
            if (!online) throw IOException("offline")
            Files.newInputStream(defaultFont)
        }
        val error = assertThrows(IllegalStateException::class.java) { settings.select("source-han-sans") }
        assertTrue(error.message!!.contains("重试"))
        assertEquals("sarasa", settings(files).choices().single { it.selected }.id)
        assertTrue(ModStore(files.resolve("mods")).list().isEmpty())

        online = true
        settings.select("source-han-sans")
        assertEquals("source-han-sans", settings(files).choices().single { it.selected }.id)
    }

    @Test fun corruptDownloadIsRejectedBeforeEnteringFontStore() {
        val files = temporary.newFolder().toPath()
        val settings = settings(files) { ByteArrayInputStream(ByteArray(200)) }
        assertThrows(IllegalArgumentException::class.java) { settings.select("source-han-sans") }
        assertEquals("sarasa", settings(files).choices().single { it.selected }.id)
        assertTrue(ModStore(files.resolve("mods")).list().isEmpty())
    }

    @Test fun customImportIsSelectedAndInvalidImportPreservesIt() {
        val files = temporary.newFolder().toPath()
        val settings = settings(files, presets = emptyList())
        val choice = settings.import(Files.newInputStream(defaultFont), "自选.TTF")
        assertFalse(choice.bundled)
        assertTrue(choice.selected)
        val pointer = files.resolve("translation-cache/runtime-font/bybus-fonts.txt")
        val previous = Files.readAllBytes(pointer)
        for (name in listOf("bad.ttf", "bad.exe", "bad.ttc")) {
            assertThrows(IllegalArgumentException::class.java) {
                settings.import(ByteArrayInputStream(ByteArray(200)), name)
            }
            assertArrayEquals(previous, Files.readAllBytes(pointer))
            assertEquals(choice.id, settings(files, presets = emptyList()).choices().single { it.selected }.id)
        }
        assertEquals(1, ModStore(files.resolve("mods")).list().size)
    }

    @Test fun corruptSelectionCannotReplaceWorkingFontOrSelection() {
        val files = temporary.newFolder().toPath()
        val settings = settings(files, presets = emptyList())
        val custom = settings.import(Files.newInputStream(defaultFont), "自选.ttf")
        val withPreset = settings(files)
        withPreset.select("source-han-sans")
        val store = ModStore(files.resolve("mods"))
        val broken = store.list().single { it.id == custom.id }
        Files.write(store.assetPath(broken, broken.font!!), byteArrayOf(1))
        val pointer = files.resolve("translation-cache/runtime-font/bybus-fonts.txt")
        val previous = Files.readAllBytes(pointer)
        assertThrows(IllegalArgumentException::class.java) { withPreset.select(custom.id) }
        assertArrayEquals(previous, Files.readAllBytes(pointer))
        assertEquals("source-han-sans", settings(files).choices().single { it.selected }.id)
        assertTrue(ExtensionGate.FONTS.enabled(files))
    }

    @Test fun defaultFontDoesNotDisableOtherMods() {
        val files = temporary.newFolder().toPath()
        ExtensionGate.MODS.set(files, true)
        val settings = settings(files)
        settings.select("source-han-sans")
        settings.select("sarasa")
        assertTrue(ExtensionGate.MODS.enabled(files))
        assertFalse(ExtensionGate.FONTS.enabled(files))
        assertTrue(ModStore(files.resolve("mods")).list().all { it.fontRoles == 0 })
        assertFalse(Files.exists(files.resolve("translation-cache/runtime-font/bybus-fonts.txt")))
    }
}
