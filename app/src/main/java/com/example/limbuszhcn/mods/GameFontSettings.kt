package com.example.limbuszhcn.mods

import android.content.Context
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import java.nio.file.Path
import java.util.Locale
import kotlin.math.roundToLong

/**
 * 游戏字体选择。默认更纱黑体随应用提供；思源黑体/宋体不再打进 APK，
 * 首次选用时从自家 GitHub 字体资产 Release 下载、校验后存入字体库，
 * 之后离线可用。已下载（或旧版已导入）的字体直接复用，不重复下载。
 */
internal class GameFontSettings internal constructor(
    private val files: Path,
    private val fetch: (Preset) -> InputStream,
    private val presets: List<Preset> = PRESETS
) {
    constructor(context: Context) : this(context.filesDir.toPath(), ::download)

    data class Choice(val id: String, val name: String, val detail: String, val selected: Boolean, val bundled: Boolean)

    internal data class Preset(val id: String, val name: String, val file: String, val sha256: String, val size: Long)

    private val store = ModStore(files.resolve("mods"))
    private val directory = files.resolve("translation-cache/runtime-font")

    fun choices(): List<Choice> = synchronized(lock) {
        val items = store.list().filter { it.font != null }
        val active = if (GameFonts.enabled(files)) items.filter { it.fontRoles != 0 } else emptyList()
        val selected = active.singleOrNull()?.takeIf { it.fontRoles == GameFonts.BOTH }
        listOf(Choice(DEFAULT, DEFAULT_NAME, "内置 · 缺字回退字体", active.isEmpty(), true)) +
            presets.map { face ->
                val downloaded = items.any { it.font?.sha256 == face.sha256 }
                val detail = if (downloaded) "已下载 · 简体中文 · SIL OFL 1.1"
                    else "首次选用需下载约 ${(face.size / 1_000_000.0).roundToLong()} MB · 简体中文 · SIL OFL 1.1"
                Choice(face.id, face.name, detail, selected?.font?.sha256 == face.sha256, true)
            } + items.filter { item -> presets.none { it.sha256 == item.font?.sha256 } }.map { item ->
                Choice(item.id, item.name, "已导入 · ${item.format} · 标题与正文", item.id == selected?.id, false)
            }
    }

    fun currentName(): String = runCatching {
        choices().firstOrNull { it.selected }?.name ?: "已分别设置标题与正文字体"
    }.getOrDefault(DEFAULT_NAME)

    fun select(id: String) = synchronized(lock) {
        val selected = if (id == DEFAULT) null else {
            val face = presets.firstOrNull { it.id == id }
            if (face == null) store.list().singleOrNull { it.id == id && it.font != null }
                ?: throw IllegalArgumentException("字体已不存在，请重新导入")
            else store.list().firstOrNull { it.font?.sha256 == face.sha256 } ?: downloadPreset(face)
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
        val id = presets.firstOrNull { it.sha256 == item.font?.sha256 }?.id ?: item.id
        select(id)
        choices().single { it.id == id }
    }

    /** 下载到临时文件并校验大小与 SHA-256，通过后才进字体库；失败不影响当前字体。 */
    private fun downloadPreset(face: Preset): ModStore.Package {
        Files.createDirectories(files)
        val pending = Files.createTempFile(files, ".font-download-", ".otf")
        try {
            val copied = try {
                fetch(face).use { ModStore.copyBounded(it, pending, face.size) }
            } catch (error: Exception) {
                throw IllegalStateException(
                    "下载${face.name}失败，请检查网络后重新点按重试；默认字体不受影响", error)
            }
            require(copied == face.size && ModStore.digest(pending) == face.sha256) {
                "下载的${face.name}校验失败，请重新点按重试"
            }
            return Files.newInputStream(pending).use { importFile(it, face.name + ".otf") }
        } finally { Files.deleteIfExists(pending) }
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
        private const val FONT_ASSET_BASE =
            "https://github.com/hw20201/BYBUS-private/releases/download/fonts-v1"
        private val PRESETS = listOf(
            Preset("source-han-sans", "思源黑体", "SourceHanSansSC-Regular.otf",
                "f1d8611151880c6c336aabeac4640ef434fa13cbfbf1ffe82d0a71b2a5637256", 16_529_832),
            Preset("source-han-serif", "思源宋体", "SourceHanSerifSC-Regular.otf",
                "78aa7a328fd974df2d688c8a9fd74a33d8334dfa84ab24d9d11efb2ffc464117", 24_543_332)
        )

        private fun download(face: Preset): InputStream {
            val connection = URL("$FONT_ASSET_BASE/${face.file}").openConnection() as HttpURLConnection
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("User-Agent", "GuituBus-Font")
            val code = connection.responseCode
            if (code !in 200..299) {
                connection.disconnect()
                throw IOException("字体下载 HTTP $code")
            }
            return connection.inputStream
        }
    }
}
