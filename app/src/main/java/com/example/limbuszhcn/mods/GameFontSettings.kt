package com.example.limbuszhcn.mods

import android.content.Context
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.Path
import java.util.Locale

internal class GameFontSettings internal constructor(
    private val files: Path,
    private val openAsset: (String) -> InputStream
) {
    constructor(context: Context) : this(context.filesDir.toPath(), { context.assets.open(it) })

    data class Choice(val id: String, val name: String, val detail: String, val selected: Boolean, val bundled: Boolean)

    private data class Bundled(val id: String, val name: String, val file: String, val sha256: String, val detail: String)

    private val store = ModStore(files.resolve("mods"))
    private val directory = files.resolve("translation-cache/runtime-font")

    fun choices(): List<Choice> = synchronized(lock) {
        val items = store.list().filter { it.font != null }
        val active = if (GameFonts.enabled(files)) items.filter { it.fontRoles != 0 } else emptyList()
        val selected = active.singleOrNull()?.takeIf { it.fontRoles == GameFonts.BOTH }
        listOf(Choice(DEFAULT, DEFAULT_NAME, "内置 · 缺字回退字体", active.isEmpty(), true)) +
            bundled.map { face ->
                Choice(face.id, face.name, face.detail, selected?.font?.sha256 == face.sha256, true)
            } + items.filter { item -> bundled.none { it.sha256 == item.font?.sha256 } }.map { item ->
                Choice(item.id, item.name, "已导入 · ${item.format} · 标题与正文", item.id == selected?.id, false)
            }
    }

    fun currentName(): String = runCatching {
        choices().firstOrNull { it.selected }?.name ?: "已分别设置标题与正文字体"
    }.getOrDefault(DEFAULT_NAME)

    fun select(id: String) = synchronized(lock) {
        val selected = if (id == DEFAULT) null else {
            val face = bundled.firstOrNull { it.id == id }
            if (face == null) store.list().singleOrNull { it.id == id && it.font != null }
                ?: throw IllegalArgumentException("字体已不存在，请重新导入")
            else {
                val existing = store.list().firstOrNull { it.font?.sha256 == face.sha256 }
                existing ?: openAsset("fonts/${face.file}").use { input ->
                    val item = importFile(input, face.name + ".otf")
                    require(item.font?.sha256 == face.sha256) { "内置字体校验失败" }
                    item
                }
            }
        }
        store.changeSelection({
            if (selected == null) store.resetFonts() else store.setFontRoles(selected.id, GameFonts.BOTH)
        }, {
            check(GameFonts.prepare(store, directory, live = true)) { "字体校验失败，已保留之前的字体" }
            ExtensionGate.FONTS.set(files, selected != null)
        })
    }

    fun import(input: InputStream, name: String): Choice = synchronized(lock) {
        val item = input.use { importFile(it, name) }
        val id = bundled.firstOrNull { it.sha256 == item.font?.sha256 }?.id ?: item.id
        select(id)
        choices().single { it.id == id }
    }

    private fun importFile(input: InputStream, name: String): ModStore.Package {
        val base = name.substringAfterLast('/').substringAfterLast('\\')
        val extension = base.substringAfterLast('.', "").lowercase(Locale.ROOT)
        require(extension in GameFonts.formats) { "请选择 TTF、OTF 或 TTC 格式的字体文件" }
        val title = base.substringBeforeLast('.').trim().ifBlank { "导入字体" }
        ModName.checked(title)
        Files.createDirectories(files)
        val pending = Files.createTempFile(files, ".font-import-", ".$extension")
        try {
            ModStore.copyBounded(input, pending, 64L shl 20)
            GameFonts.validate("font.$extension", pending)
            return Files.newInputStream(pending).use { store.import(it, "$title.$extension").item }
        } finally { Files.deleteIfExists(pending) }
    }

    companion object {
        private val lock = Any()
        private const val DEFAULT = "sarasa"
        private const val DEFAULT_NAME = "更纱黑体（默认）"
        private val bundled = listOf(
            Bundled("source-han-sans", "思源黑体", "SourceHanSansSC-Regular.otf",
                "f1d8611151880c6c336aabeac4640ef434fa13cbfbf1ffe82d0a71b2a5637256", "内置 · 简体中文 · SIL OFL 1.1"),
            Bundled("source-han-serif", "思源宋体", "SourceHanSerifSC-Regular.otf",
                "78aa7a328fd974df2d688c8a9fd74a33d8334dfa84ab24d9d11efb2ffc464117", "内置 · 简体中文 · SIL OFL 1.1")
        )
    }
}
