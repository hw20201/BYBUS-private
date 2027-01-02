package com.example.limbuszhcn

import com.example.limbuszhcn.update.GameOffer
import com.example.limbuszhcn.update.GameChannelCheck
import com.example.limbuszhcn.update.GameDownloadTarget
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.runtime.mutableStateOf

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.limbuszhcn.update.IndependentChannel
import com.example.limbuszhcn.update.GameStores
import com.example.limbuszhcn.update.GameUpdateSource
import com.example.limbuszhcn.update.GameUpdateState
import com.example.limbuszhcn.update.GameVersion
import java.text.DateFormat
import java.util.Date
import com.example.limbuszhcn.ui.theme.LauncherColors as C

@Composable
internal fun GameUpdatesPane(state: LauncherUiState, onCheck: () -> Unit,
    onSelect: (GameUpdateSource) -> Unit, onPage: (String) -> Unit, onOriginalStore: () -> Unit,
    onImport: () -> Unit, onInstall: () -> Unit, onCancel: () -> Unit,
    onChangeMode: (Boolean) -> Unit = {}, onImportPrivate: () -> Unit = {},
    onCheckIndependent: () -> Unit = {}, onDownloadIndependent: (GameOffer) -> Unit = {},
    onCancelIndependent: () -> Unit = {}, onRemoveIndependent:(Long)->Unit={},
    onCheckAurora: () -> Unit = {}) {
    val selected = state.preferredGameSource ?: GameStores.sourceFor(state.installSource) ?: GameUpdateSource.GooglePlay
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (state.busy) {
            OperationProgress(state)
            if (state.onlineDownloading) TextButton(onClick = onCancelIndependent, modifier = Modifier.align(Alignment.End)) {
                Text("取消下载")
            }
        }
        if (state.failed) Text(state.message, color = C.Error, style = MaterialTheme.typography.bodyMedium)
        InstallConfirmation(state, onInstall, onCancel)
        if (state.gameInstallReview == null && !state.gameInstallPending) {
            if (!state.busy && !state.onlineChecking && state.onlineGame == null && state.onlineIssue == null) {
                LaunchedEffect(state.downloadTarget) { onCheckIndependent() }
            }
            if (state.canCheckAurora && !state.onlineDownloading) {
                AuroraUpdateCard(state, onCheckAurora, onDownloadIndependent)
            }
            IndependentUpdateCard(state, onCheckIndependent, onDownloadIndependent)
            if (state.failed && state.networkFailure) PartnerHelp(PartnerTip.Connection)
            else if (!state.failed && (state.onlineDownloading || !state.busy)) PartnerHelp(PartnerTip.Download)
        }

        GameSourceCard(state, onChangeMode, onImportPrivate, onRemoveIndependent)
        if (state.nativeCompatibilityIssue != null) {
            Text("当前游戏版本需要适配，账号与资源已保留。", color = C.Error, style = MaterialTheme.typography.bodyMedium)
        }

        DetailSection("桌面原版 · 商店版本", action = {
            ActionIconButton(Glyph.Refresh, "刷新渠道版本", onCheck, busy = state.gameUpdate.loading)
        }) {
            Column(Modifier.padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                SourceTabs(GameUpdateSource.entries, selected, { it.label }, "更新渠道", onSelect, trackColor = C.Panel)
                Crossfade(selected, animationSpec = tween(180), label = "channel details") { source ->
                    ChannelVersion(state.gameUpdate.channels.getValue(source), state.desktopName)
                }
                Text("以下商店链接只更新桌面原版。要更新独立副本，请使用上方的下载选项。",
                    color = C.Muted, style = MaterialTheme.typography.bodyMedium)
                // The label and navigation target use the same selection; querying never changes it.
                FilledTonalButton(onClick = { onPage(selected.page) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = C.AccentSoft, contentColor = C.OnAccentSoft),
                    shape = RoundedCornerShape(16.dp), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
                    Crossfade(selected, animationSpec = tween(180), modifier = Modifier.weight(1f), label = "store action") { source ->
                        Text("前往 ${source.label}", style = MaterialTheme.typography.labelLarge)
                    }
                    Spacer(Modifier.width(12.dp))
                    LauncherGlyph(Glyph.External, C.OnAccentSoft, Modifier.size(18.dp))
                }
            }
        }

        val hasOriginalStore = state.installSource.canOpen && GameStores.sourceFor(state.installSource) == null
        if (!state.independent || hasOriginalStore) {
            DetailActionSection("其他方式") {
                if (!state.independent) {
                    SheetAction(Glyph.Folder, "更新桌面原版", !state.busy && !state.gameInstallPending && state.gameInstallReview == null,
                        subtitle = "选择安装包，交给系统安装", navigation = true, onClick = onImport)
                }
                if (hasOriginalStore) {
                    if (!state.independent) DetailActionDivider()
                    SheetAction(Glyph.Store, "原安装商店 · ${state.installSource.label}", external = true, onClick = onOriginalStore)
                }
            }
        }
    }
}

/** Opening the panel must never contact Aurora or request Play delivery links. */
@Composable
private fun AuroraUpdateCard(state: LauncherUiState, onCheck: () -> Unit, onDownload: (GameOffer) -> Unit) {
    val result = state.auroraGame
    val target = state.downloadTarget
    val offer = result?.updateFor(target)
    val active = !state.busy && !state.auroraChecking
    DetailSection("独立副本 · Google Play") {
        Column(Modifier.fillMaxWidth().padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (offer == null) {
                Text(when {
                    state.auroraChecking -> "正在向 Google Play 查询本机版本可用的更新…"
                    state.auroraIssue != null -> state.auroraIssue
                    result == null -> "点击检查后，通过 Aurora 接口匿名向 Google Play 查询当前独立副本的更新，无需登录。"
                    result.latestCode <= target.current -> "Google Play 暂无更高版本。"
                    else -> "Google Play 暂未提供适用的 ARM64 安装包。"
                }, color = if (state.auroraIssue == null) C.Muted else C.Error, style = MaterialTheme.typography.bodyMedium)
                OutlinedButton(onClick = onCheck, enabled = active, shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)) {
                    Text(if (state.auroraChecking) "正在检查" else "检查 Google Play 更新")
                }
            } else {
                val size = android.text.format.Formatter.formatFileSize(LocalContext.current, offer.downloadBytes)
                val kind = if (offer.incremental) "增量更新" else "完整下载"
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("${state.installedVersionName ?: target.current} → ${offer.name}", style = MaterialTheme.typography.titleMedium)
                        Text("$kind · 预计下载 $size", color = C.Muted, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (active) ActionIconButton(Glyph.Refresh, "重新检查 Google Play", onCheck)
                }
                Text("校验原厂签名和分包后，游戏空闲时自动导入独立副本，否则先请你确认。桌面原版不变。",
                    color = C.Muted, style = MaterialTheme.typography.bodyMedium)
                FilledTonalButton(onClick = { onDownload(offer) }, enabled = active,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp), shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = C.AccentSoft, contentColor = C.OnAccentSoft)) {
                    Text("下载并更新独立副本")
                }
            }
        }
    }
}

@Composable
private fun GameBuildPicker(result: GameChannelCheck, target: GameDownloadTarget, selected: GameOffer?,
    onDismiss: () -> Unit, onSelect: (GameOffer?) -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text("选择更新方式") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                @Composable
                fun option(item: GameOffer?, title: String, detail: String) {
                    val enabled = item == null || result.updateFor(target, item) != null
                    val checked = selected == item
                    Surface(shape = RoundedCornerShape(16.dp), color = if (checked) C.AccentSoft else C.Panel) {
                        Row(Modifier.fillMaxWidth().selectable(selected = checked, enabled = enabled,
                            role = Role.RadioButton, onClick = { onSelect(item) }).padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            RadioButton(selected = checked, onClick = null, enabled = enabled)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(title, style = MaterialTheme.typography.titleSmall)
                                Text(detail, style = MaterialTheme.typography.bodyMedium, color = C.Muted)
                            }
                        }
                    }
                }
                option(null, "自动选择", "优先最新 ARM64 版本，同版优先增量下载")
                for (item in result.offers.filter(target::accepts)) {
                    val size = android.text.format.Formatter.formatFileSize(LocalContext.current, item.downloadBytes)
                    val kind = if (item.incremental) "增量下载" else "完整下载"
                    option(item, "$kind · $size", "${item.mirror} · ${item.name} · ARM64")
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } })
}

@Composable
private fun IndependentUpdateCard(state: LauncherUiState, onCheck: () -> Unit, onDownload: (GameOffer) -> Unit) {
    val result = state.onlineGame
    val target = state.downloadTarget
    val manual = remember(result, target) { mutableStateOf<GameOffer?>(null) }
    val choosing = remember(result, target) { mutableStateOf(false) }
    val offer = result?.updateFor(target, manual.value)
    if (choosing.value && result != null) {
        GameBuildPicker(result, target, manual.value, onDismiss = { choosing.value = false }) {
            manual.value = it
            choosing.value = false
        }
    }
    val installed = state.installedVersionName ?: state.installedVersion?.toString()
    val active = !state.busy && !state.onlineChecking
    val caption = when {
        state.onlineChecking -> "正在检查可直接下载的 ARM64 原版…"
        state.onlineIssue != null -> state.onlineIssue
        result == null -> "在归途巴士内下载并校验原版，无需安装应用商店。"
        offer != null && !state.independent -> "下载后核对原厂签名和分包。确认后启用独立副本，保留账号和资源，桌面原版不变。"
        offer?.incremental == true -> {
            val saved = android.text.format.Formatter.formatFileSize(LocalContext.current, offer.size - offer.downloadBytes)
            "可复用 $saved 本地文件。只下载变化的部分，核对原厂签名后再确认更新。"
        }
        offer != null -> "已找到 ${offer.mirror} 的 64 位版本。下载后将校验原厂签名和分包，再由你确认。"
        result.latest.code < target.current -> "下载源版本低于本机记录，已阻止降级。请稍后重试或导入新版安装包。"
        !state.independent -> "桌面原版已是下载源提供的最新版本。也可在下方从桌面创建独立副本。"
        else -> "已是本次检查可用的最新版本。"
    }
    DetailSection("游戏本体") {
        Column(Modifier.fillMaxWidth().padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(color = C.AccentSoft, shape = RoundedCornerShape(14.dp)) {
                    LauncherGlyph(Glyph.Upgrade, C.OnAccentSoft, Modifier.padding(11.dp).size(22.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(when {
                        offer == null -> installed?.let { "当前版本 $it" } ?: "未安装游戏"
                        installed == null -> "可安装 ${offer.name}"
                        else -> "$installed → ${offer.name}"
                    },
                        style = MaterialTheme.typography.titleMedium)
                    Text(if (offer == null) IndependentChannel.NAME else "${offer.mirror} · ARM64", color = C.Muted, style = MaterialTheme.typography.bodyMedium)
                }
                if (offer != null && active) ActionIconButton(Glyph.Refresh, "重新检查本体", onCheck)
            }
            Text(caption, color = if (state.onlineIssue == null) C.Muted else C.Error, style = MaterialTheme.typography.bodyMedium)
            if (result != null && result.offers.count(target::accepts) > 1 && !state.onlineDownloading) {
                Surface(onClick = { choosing.value = true }, enabled = active,
                    color = C.Panel, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(when {
                            manual.value == null -> "自动选择更新方式"
                            offer?.incremental == true -> "增量下载 · ${offer.mirror}"
                            else -> "完整下载 · ${manual.value?.mirror}"
                        },
                            Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                        Text("切换  ›", color = C.Muted, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            result?.unavailable?.takeIf { it.isNotEmpty() }?.let {
                Text("${it.joinToString("、")} 暂不可用，已显示其他来源的结果。", color = C.Muted, style = MaterialTheme.typography.bodyMedium)
            }
            if (!state.onlineDownloading) {
                val size = offer?.let { android.text.format.Formatter.formatFileSize(LocalContext.current, it.downloadBytes) }
                FilledTonalButton(onClick = { if (offer == null) onCheck() else onDownload(offer) }, enabled = active,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).guideTarget("本体下载"), shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = C.AccentSoft, contentColor = C.OnAccentSoft)) {
                    Text(when {
                        state.onlineChecking -> "正在检查本体更新"
                        offer?.incremental == true -> "增量下载 · $size"
                        offer != null -> "完整下载 · $size"
                        result == null && state.onlineIssue == null -> "检查本体更新"
                        else -> "重新检查"
                    })
                }
            }
        }
    }
}

@Composable
private fun ChannelVersion(result: GameUpdateState, installed: String?) {
    val checked = remember(result.checkedAt) {
        result.checkedAt.takeIf { it > 0 }?.let {
            DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(it))
        }
    }
    val comparison = GameVersion.compare(result.latestVersion, installed)
    val status = when {
        result.loading -> "检查中"
        result.issue != null -> "暂未刷新"
        result.latestVersion == null -> "尚未查询"
        comparison == 0 -> "与本机一致"
        comparison != null && comparison > 0 -> "有新版本"
        comparison != null && comparison < 0 -> "本机版本较新"
        else -> "渠道版本"
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(result.latestVersion ?: "—", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            Text(status, color = C.Muted, style = MaterialTheme.typography.labelMedium, modifier = Modifier.widthIn(max = 108.dp))
        }
        Text(when {
            result.loading -> "正在获取渠道版本…"
            result.issue != null -> if (checked != null) "上次记录 $checked · 可前往商店查看" else "查询失败，可前往商店查看"
            checked != null -> "检查于 $checked"
            else -> "可刷新版本或直接前往商店"
        }, color = C.Muted, style = MaterialTheme.typography.bodyMedium)
        if (!result.loading && result.issue == null && comparison != null && comparison > 0) {
            Text("新版本的兼容性仍需确认", color = C.Muted, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun InstallConfirmation(state: LauncherUiState, onInstall: () -> Unit, onCancel: () -> Unit) {
    val review = state.gameInstallReview
    if (review == null && !state.gameInstallPending) return
    Surface(color = C.AccentSoft, shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(when {
                review == null -> "系统安装待完成"
                review.independent -> "导入独立副本 ${review.version}"
                else -> "安装 ${review.version}"
            }, style = MaterialTheme.typography.titleMedium)
            if (review != null) {
                Text("${review.apkCount} 个文件 · ${android.text.format.Formatter.formatFileSize(LocalContext.current, review.bytes)}",
                    color = C.Muted, style = MaterialTheme.typography.bodyMedium)
                Text(when {
                    !review.independent -> "系统会安装或更新桌面原版，保留账号和资源。"
                    state.auroraReview != null -> "未能确认游戏空闲。请先保存进度并停止巡航。确认后将退出游戏并更新独立副本，桌面原版不变。"
                    state.canResumeGame -> "请先保存进度并停止巡航。确认后会退出游戏并启用独立副本，桌面原版保持不变。"
                    else -> "仅导入 归途巴士 并启用独立模式，桌面原版不变。"
                }, color = C.Muted, style = MaterialTheme.typography.bodyMedium)
            }
            OutlinedButton(onClick = onInstall, enabled = !state.busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                shape = RoundedCornerShape(14.dp)) {
                Text(when {
                    review == null -> "继续安装确认"
                    !review.independent -> "交给系统安装"
                    state.canResumeGame || state.auroraReview != null -> "退出游戏并更新独立副本"
                    else -> "导入独立副本"
                })
            }
            TextButton(onClick = onCancel, enabled = !state.busy, modifier = Modifier.align(Alignment.End)) { Text(if (review?.independent == true) "取消导入" else "取消本次安装") }
        }
    }
}

@Composable
private fun GameSourceCard(state: LauncherUiState, onChange: (Boolean) -> Unit, onImport: () -> Unit,onRemove:(Long)->Unit) {
    var removal by remember { mutableStateOf<Long?>(null) }
    val independent = state.independent
    val active = !state.busy && !state.gameInstallPending && state.gameInstallReview == null
    val request = remember { androidx.compose.runtime.mutableStateOf<Boolean?>(null) }
    val canSync = state.desktopVersion != null && state.desktopVersion >= (state.container?.importedVersionCode ?: 0L)
    val desktop = state.desktopName ?: state.desktopVersion?.toString() ?: "未安装"
    DetailSection("运行方式") {
        Column(Modifier.padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SourceTabs(listOf(false, true), independent, { if (it) "独立副本" else "跟随系统" }, "运行方式",
                { if (active && !state.canResumeGame && it != independent) {
                    if (it && !canSync) onImport() else request.value = it
                } }, trackColor = C.Panel)
            Text(if (independent) "独立副本可单独运行。重新安装同版或更高版本的桌面原版后，可切回「跟随系统」。"
                else if (state.desktopVersion == null) "可在上方直接下载游戏，也可导入完整安装包。"
                else "启动时同步桌面原版。使用上方的本体下载可直接更新为独立副本。", color = C.Muted,
                style = MaterialTheme.typography.bodyMedium)
            Row(Modifier.fillMaxWidth().guideTarget("游戏版本对比"),horizontalArrangement=Arrangement.spacedBy(14.dp)) {
                listOf("当前游戏" to (state.installedVersionName ?: "未导入"), "桌面原版" to desktop).forEach { (title,build) ->
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                        Text(title,style=MaterialTheme.typography.bodyMedium,color=C.Muted)
                        Text(build,style=MaterialTheme.typography.titleMedium)
                    }
                }
            }
            if (state.desktopVersion != null) DetailRow("桌面版来源", state.installSource.label)
            if (state.canResumeGame) Text("请先退出游戏再切换或导入。", color = C.Muted)
        }
    }
    DetailActionSection("独立游戏") {
        SheetAction(Glyph.Sync, if (independent) "从桌面同步" else "从桌面创建副本",
            active && canSync && !state.canResumeGame,
            subtitle = when {
                state.desktopVersion == null -> "未检测到桌面原版，可从文件导入"
                !canSync -> "桌面原版较旧，请先更新"
                else -> "复制 $desktop · 保留 归途巴士 中的数据"
            }, navigation = true, onClick = { request.value = true })
        DetailActionDivider()
        SheetAction(Glyph.Folder, "导入独立安装包", active && !state.canResumeGame,
            subtitle = "完整 APK、分包或 XAPK / APKS", navigation = true, onClick = onImport)
        if(independent) {
            DetailActionDivider()
            SheetAction(Glyph.Delete,"删除独立安装包",active && !state.canResumeGame && !state.onlineDownloading,
                subtitle="保留账号、已下载资源和 归途巴士 配置",destructive=true) {removal=state.container?.importedVersionCode}
        }
    }
    removal?.let { version->
        BybusDialog(onDismissRequest={removal=null},title={Text("删除独立安装包？")},
            text={Text("只移除 归途巴士 中的独立安装包，不卸载桌面游戏。账号、资源、汉化和编队都会保留。"+
                if(canSync)"下次启动将跟随桌面版。" else "下次启动前请安装或更新桌面版，也可以重新导入独立安装包。")},
            confirmButton={TextButton({removal=null;onRemove(version)},enabled=active && independent && !state.canResumeGame) {
                Text("删除安装包",color=C.Error)
            }},dismissButton={TextButton({removal=null}){Text("取消")}})
    }
    request.value?.let { useCopy ->
        val ready = canSync && !state.canResumeGame
        AlertDialog(onDismissRequest = { request.value = null },
            title = { Text(if (!useCopy) "跟随桌面原版" else if (independent) "同步独立副本" else "创建独立副本") },
            text = { Text(when {
                state.canResumeGame -> "请先退出正在运行的游戏。"
                state.desktopVersion == null -> "重新安装原版后就能切回。归途巴士 的账号和资源会保留。"
                !canSync -> "桌面原版版本较低。请先更新到独立副本的版本或更高版本。"
                useCopy -> "将 $desktop 复制到 归途巴士，保留现有账号和游戏资源。复制需要额外空间，请暂时保留桌面原版。"
                else -> "今后启动时会自动同步桌面原版，已有游戏数据继续使用。"
            }) },
            confirmButton = { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (ready) Button(onClick = { request.value = null; onChange(useCopy) }, enabled = active) {
                    Text(if (useCopy) "确认同步" else "切换")
                }
                TextButton(onClick = { request.value = null }) { Text(if (ready) "取消" else "知道了") }
            } })
    }
}
