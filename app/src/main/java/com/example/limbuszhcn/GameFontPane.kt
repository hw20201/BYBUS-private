package com.example.limbuszhcn

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.limbuszhcn.mods.GameFontSettings
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.example.limbuszhcn.ui.theme.LauncherColors as C

@Composable
internal fun GameFontPane() {
    val context = LocalContext.current
    val settings = remember(context) { GameFontSettings(context.applicationContext) }
    val scope = rememberCoroutineScope()
    var choices by remember { mutableStateOf(emptyList<GameFontSettings.Choice>()) }
    var current by remember { mutableStateOf("正在读取") }
    var busy by remember { mutableStateOf(true) }
    var message by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    suspend fun reload() {
        val reading = withContext(Dispatchers.IO) { settings.choices() to settings.currentName() }
        choices = reading.first
        current = reading.second
    }
    fun work(action: suspend () -> String) {
        busy = true
        message = null
        failed = false
        scope.launch {
            try {
                message = action()
                reload()
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                message = error.message ?: "字体设置失败，请重试"
                failed = true
            } finally {
                busy = false
            }
        }
    }
    LaunchedEffect(settings) {
        try { reload() }
        catch (error: Exception) {
            if (error is CancellationException) throw error
            message = error.message ?: "无法读取字体"
            failed = true
        } finally { busy = false }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) work {
            withContext(Dispatchers.IO) {
                val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                } ?: uri.lastPathSegment ?: "自选字体.ttf"
                require(name.substringAfterLast('.', "").lowercase(Locale.ROOT) in setOf("ttf", "otf", "ttc")) {
                    "请选择 TTF、OTF 或 TTC 字体文件"
                }
                val imported = requireNotNull(context.contentResolver.openInputStream(uri)) { "无法打开字体文件" }
                    .use { settings.import(it, name) }
                "已导入并选用 ${imported.name}，完全重启游戏后生效"
            }
        }
    }
    DetailCard {
        Text("游戏字体", style = MaterialTheme.typography.titleLarge)
        DetailRow("当前字体", current)
        Text("默认更纱黑体随应用提供；思源黑体、思源宋体首次选用时下载并保存到应用内，之后离线可用。也可以从系统文件选择器导入 TTF、OTF、TTC。", color = C.Muted)
        Text("更换字体后，请结束游戏进程，再从归途巴士启动；仅返回首页不会生效。", color = C.Muted)
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        message?.let { Text(it, color = if (failed) C.Error else C.Accent) }
    }
    DetailActionSection("选择字体") {
        choices.forEachIndexed { index, choice ->
            if (index > 0) DetailActionDivider()
            SheetAction(if (choice.selected) Glyph.Check else Glyph.File, choice.name, !busy,
                subtitle = listOf(choice.detail,
                    if (choice.selected) "当前选用" else "").filter { it.isNotBlank() }.joinToString(" · ")) {
                work {
                    withContext(Dispatchers.IO) { settings.select(choice.id) }
                    "已选用 ${choice.name}，完全重启游戏后生效"
                }
            }
        }
        DetailActionDivider()
        SheetAction(Glyph.Import, "导入字体", !busy, subtitle = "TTF / OTF / TTC") {
            runCatching { importer.launch(arrayOf("*/*")) }.onFailure {
                message = it.message ?: "无法打开系统文件选择器"
                failed = true
            }
        }
    }
}
