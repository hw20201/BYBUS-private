package com.example.limbuszhcn.mods

import java.io.ByteArrayInputStream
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

    private fun settings(files: Path) = GameFontSettings(files) { Files.newInputStream(assets.resolve(it)) }

    @Test fun bundledChoicesReuseExistingFontStoreAndSurviveRestart() {
        val files = temporary.newFolder().toPath()
        val settings = settings(files)
        assertEquals(3, settings.choices().size)
        assertEquals("sarasa", settings.choices().single { it.selected }.id)
        for (id in listOf("source-han-sans", "source-han-serif")) {
            settings.select(id)
            assertEquals(id, settings(files).choices().single { it.selected }.id)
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
        }
        settings.select("sarasa")
        assertFalse(GameFonts.enabled(files))
        assertFalse(Files.exists(files.resolve("translation-cache/runtime-font/bybus-fonts.txt")))
        assertEquals("sarasa", settings(files).choices().single { it.selected }.id)
    }

    @Test fun customImportIsSelectedAndInvalidImportPreservesIt() {
        val files = temporary.newFolder().toPath()
        val settings = settings(files)
        val choice = settings.import(Files.newInputStream(assets.resolve("runtime/ChineseFont.ttf")), "自选.TTF")
        assertFalse(choice.bundled)
        assertTrue(choice.selected)
        val pointer = files.resolve("translation-cache/runtime-font/bybus-fonts.txt")
        val previous = Files.readAllBytes(pointer)
        for (name in listOf("bad.ttf", "bad.exe", "bad.ttc")) {
            assertThrows(IllegalArgumentException::class.java) {
                settings.import(ByteArrayInputStream(ByteArray(200)), name)
            }
            assertArrayEquals(previous, Files.readAllBytes(pointer))
            assertEquals(choice.id, settings(files).choices().single { it.selected }.id)
        }
        assertEquals(1, ModStore(files.resolve("mods")).list().size)
    }

    @Test fun corruptSelectionCannotReplaceWorkingFontOrSelection() {
        val files = temporary.newFolder().toPath()
        val settings = settings(files)
        val custom = settings.import(Files.newInputStream(assets.resolve("runtime/ChineseFont.ttf")), "自选.ttf")
        settings.select("source-han-sans")
        val store = ModStore(files.resolve("mods"))
        val broken = store.list().single { it.id == custom.id }
        Files.write(store.assetPath(broken, broken.font!!), byteArrayOf(1))
        val pointer = files.resolve("translation-cache/runtime-font/bybus-fonts.txt")
        val previous = Files.readAllBytes(pointer)
        assertThrows(IllegalArgumentException::class.java) { settings.select(custom.id) }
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
