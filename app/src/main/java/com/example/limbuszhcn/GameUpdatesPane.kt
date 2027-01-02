package com.example.limbuszhcn

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.limbuszhcn.update.GameOffer
import com.example.limbuszhcn.ui.theme.LauncherColors as C

@Composable
internal fun GameUpdatesPane(state: LauncherUiState, onInstall: () -> Unit, onCancel: () -> Unit,
    onChangeMode: (Boolean) -> Unit = {}, onImportPrivate: () -> Unit = {},
    onDownloadIndependent: (GameOffer) -> Unit = {}, onCancelIndependent: () -> Unit = {},
    onRemoveIndependent: (Long) -> Unit = {}, onCheckAurora: () -> Unit = {}) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (state.busy) {
            OperationProgress(state)
            if (state.onlineDownloading) TextButton(onClick = onCancelIndependent, modifier = Modifier.align(Alignment.End)) {
                Text("取消下载")
            }
        }
        if (state.failed) Text(state.message, color = C.Error, style = MaterialTheme.typography.bodyMedium)
        InstallConfirmation(state, onInstall, onCancel)
        if (state.gameInstallReview == null && !state.gameInstallPending && !state.onlineDownloading) {
            AuroraUpdateCard(state, onCheckAurora, onDownloadIndependent, onChangeMode, onImportPrivate)
        }
        GameSourceCard(state, onChangeMode, onImportPrivate, onRemoveIndependent)
        if (state.nativeCompatibilityIssue != null) {
            Text("当前游戏版本需要适配，账号与资源已保留。", color = C.Error, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** Opening the panel must never contact Aurora or request Play delivery links. */
@Composable
private fun AuroraUpdateCard(state: LauncherUiState, onCheck: () -> Unit, onDownload: (GameOffer) -> Unit,
    onChange: (Boolean) -> Unit, onImport: () -> Unit) {
    val result = state.auroraGame
    val target = state.downloadTarget
    val offer = result?.updateFor(target)
    val active = !state.busy && !state.auroraChecking
    DetailSection("Google Play 增量更新") {
        Column(Modifier.fillMaxWidth().padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!state.canCheckAurora) {
                val canCopy = state.desktopVersion != null && state.desktopVersion >= (state.container?.importedVersionCode ?: 0L)
                Text(when {
                    state.canResumeGame -> "请先退出游戏，再准备独立副本。"
                    state.independent -> "独立副本尚未就绪，请重新同步或导入完整的 ARM64 安装包。"
                    canCopy -> "先把桌面原版复制到归途巴士，再检查增量更新。桌面游戏保持不变。"
                    else -> "请先导入原厂签名的 ARM64 安装包，创建独立副本后即可检查补丁。"
                }, color = C.Muted, style = MaterialTheme.typography.bodyMedium)
                FilledTonalButton(onClick = { if (canCopy) onChange(true) else onImport() },
                    enabled = active && !state.canResumeGame && !state.probing,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp), shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = C.AccentSoft, contentColor = C.OnAccentSoft)) {
                    Text(if (!canCopy) "导入安装包创建副本" else if (state.independent) "重新同步副本" else "从桌面创建副本")
                }
            } else if (offer == null) {
                Text(when {
                    state.auroraChecking -> "正在向 Google Play 查询本机版本可用的更新…"
                    state.auroraIssue != null -> state.auroraIssue
                    result == null -> "点击检查后，通过 Aurora 接口匿名向 Google Play 查询当前独立副本的更新，无需登录。"
                    result.latestCode <= target.current -> "Google Play 暂无更高版本。"
                    else -> "Google Play 暂无匹配此副本的增量补丁，未下载任何文件。"
                }, color = if (state.auroraIssue == null) C.Muted else C.Error, style = MaterialTheme.typography.bodyMedium)
                OutlinedButton(onClick = onCheck, enabled = active, shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)) {
                    Text(if (state.auroraChecking) "正在检查" else "检查 Google Play 更新")
                }
            } else {
                val size = android.text.format.Formatter.formatFileSize(LocalContext.current, offer.downloadBytes)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("${state.installedVersionName ?: target.current} → ${offer.name}", style = MaterialTheme.typography.titleMedium)
                        Text("增量更新 · 预计下载 $size", color = C.Muted, style = MaterialTheme.typography.bodyMedium)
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
    val active = !state.busy && !state.auroraChecking && !state.gameInstallPending && state.gameInstallReview == null
    val canSync = state.desktopVersion != null && state.desktopVersion >= (state.container?.importedVersionCode ?: 0L)
    val desktop = state.desktopName ?: state.desktopVersion?.toString() ?: "未安装"
    DetailSection("运行方式") {
        Column(Modifier.padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SourceTabs(listOf(false, true), independent, { if (it) "独立副本" else "跟随系统" }, "运行方式",
                { if (active && !state.canResumeGame && it != independent) {
                    if (it && !canSync) onImport() else if (canSync) onChange(it)
                } }, trackColor = C.Panel)
            Text(if (independent && canSync) "独立副本单独更新，桌面原版保持不变。"
                else if (independent) "桌面原版缺失或版本较低，暂时无法切换为跟随系统。"
                else if (state.desktopVersion == null) "可导入完整的 ARM64 安装包。"
                else "启动时同步桌面原版。创建独立副本后即可使用 Google Play 增量更新。", color = C.Muted,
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
        if (independent && state.canCheckAurora) {
            SheetAction(Glyph.Sync, "从桌面同步", active && canSync && !state.canResumeGame,
                subtitle = when {
                    state.desktopVersion == null -> "未检测到桌面原版，可从文件导入"
                    !canSync -> "桌面原版较旧"
                    else -> "复制 $desktop · 保留已有游戏数据"
                }, onClick = { onChange(true) })
            DetailActionDivider()
        }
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
}
