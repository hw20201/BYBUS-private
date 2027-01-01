package com.example.limbuszhcn

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import com.example.limbuszhcn.stamina.StaminaPlan
import com.example.limbuszhcn.stamina.StaminaReminders
import com.example.limbuszhcn.ui.theme.LauncherColors as C
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class NotificationAccess { Allowed, Request, AppBlocked, ChannelBlocked }

private fun notificationAccess(context: Context): NotificationAccess {
    if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
        != PackageManager.PERMISSION_GRANTED) return NotificationAccess.Request
    val manager = context.getSystemService(NotificationManager::class.java)
    if (!manager.areNotificationsEnabled()) return NotificationAccess.AppBlocked
    val channel = manager.getNotificationChannel(StaminaReminders.CHANNEL_ID)
    return if (channel?.importance == NotificationManager.IMPORTANCE_NONE) NotificationAccess.ChannelBlocked
    else NotificationAccess.Allowed
}

private fun openNotificationSettings(context: Context, access: NotificationAccess): Boolean {
    val app = context.packageName
    val intents = buildList {
        if (access == NotificationAccess.ChannelBlocked) {
            add(Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, app)
                .putExtra(Settings.EXTRA_CHANNEL_ID, StaminaReminders.CHANNEL_ID))
        }
        add(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, app))
        add(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$app")))
    }
    return intents.any { runCatching { context.startActivity(it) }.isSuccess }
}

@Composable
internal fun StaminaReminderPane() {
    val context = LocalContext.current
    val app = context.applicationContext
    val scope = rememberCoroutineScope()
    val resumed by rememberLifecycleAtLeast(LocalLifecycleOwner.current.lifecycle, Lifecycle.State.RESUMED)
    val revision by StaminaReminders.revision.collectAsState()
    var snapshot by remember { mutableStateOf<StaminaPlan?>(null) }
    var access by remember { mutableStateOf(NotificationAccess.Request) }
    var requested by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }

    // Re-read after returning from the game, the permission prompt or Android settings.
    LaunchedEffect(resumed, revision, refresh) {
        if (!resumed) return@LaunchedEffect
        try {
            val result = withContext(Dispatchers.IO) { StaminaReminders.snapshot(app) to notificationAccess(app) }
            snapshot = result.first
            access = result.second
        } catch (failure: Exception) {
            if (failure is CancellationException) throw failure
            error = "无法读取提醒设置，请重试。"
        }
    }

    fun save(change: () -> Boolean) {
        if (saving) return
        saving = true
        error = null
        scope.launch {
            try {
                // Closing the panel after tapping Save must not cancel an accepted write.
                if (withContext(Dispatchers.IO + NonCancellable) { change() }) editing = false
                else error = "未能设置提醒，请检查通知权限和体力数值。"
            } catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                error = "未能保存提醒设置，请重试。"
            } finally {
                saving = false
                refresh++
            }
        }
    }
    fun enable() = save {
        if (notificationAccess(app) != NotificationAccess.Allowed) false
        else {
            StaminaReminders.setEnabled(app, true)
            true
        }
    }
    fun settings() {
        error = if (openNotificationSettings(context, access)) null
        else "请在系统设置中找到归途巴士，允许发送体力满通知。"
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) enable() else refresh++
    }
    val state = snapshot
    if (state == null) {
        DetailCard {
            if (error == null) LinearProgressIndicator(Modifier.fillMaxWidth())
            else TextButton(onClick = { error = null; refresh++ }) { Text("读取失败，点此重试") }
        }
        return
    }

    DetailCard {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).guideTarget("开启提醒")
            .toggleable(state.enabled, enabled = !saving, role = Role.Switch) { checked ->
                when {
                    !checked -> save { StaminaReminders.setEnabled(app, false); true }
                    access == NotificationAccess.Allowed -> enable()
                    access == NotificationAccess.Request && Build.VERSION.SDK_INT >= 33 -> {
                        requested = true
                        runCatching { permission.launch(Manifest.permission.POST_NOTIFICATIONS) }
                            .onFailure { settings() }
                    }
                    else -> settings()
                }
            }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("开启提醒", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Switch(checked = state.enabled, onCheckedChange = null, enabled = !saving)
        }
        Text("在归途巴士里消耗或补充体力时，本机会更新回满提醒。仅保留最近一次，系统省电可能让通知延迟。",
            color = C.Muted, style = MaterialTheme.typography.bodyMedium)
        if (access != NotificationAccess.Allowed && (access != NotificationAccess.Request || requested || state.enabled)) {
            Text(if (access == NotificationAccess.ChannelBlocked) "系统已关闭「体力满通知」频道。"
                else "请先允许归途巴士发送通知。", color = C.Error)
            TextButton(onClick = ::settings) { Text("打开通知设置") }
        }
        if (state.enabled) {
            HorizontalDivider(color = C.Line)
            val due = state.dueAtMillis
            DetailRow("预计回满", if (due == null) "暂无提醒" else DateUtils.formatDateTime(context, due,
                DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME))
            if (due != null) {
                DetailRow("时间来源", if (state.manual) "手动校准" else "游戏记录")
                if (state.current != null && state.maximum != null) DetailRow("上次记录", "${state.current} / ${state.maximum}")
            }
        }
        if (!editing) error?.let { Text(it, color = C.Error) }
    }
    if (state.enabled) {
        DetailActionSection("提醒管理") {
            SheetAction(Glyph.Edit, "手动校准", !saving && access == NotificationAccess.Allowed,
                subtitle = "没读到体力或换设备游玩后，按游戏数值重新估算", navigation = true) { error = null; editing = true }
            if (state.dueAtMillis != null) {
                DetailActionDivider()
                SheetAction(Glyph.Stop, "取消本次提醒", !saving) { save { StaminaReminders.cancel(app); true } }
            }
        }
        if (editing) {
            StaminaCalibrationDialog(state.maximum, saving, error, onDismiss = { editing = false; error = null }) { value, max, next ->
                save { StaminaReminders.scheduleManual(app, value, max, next) }
            }
        }
    }
}

@Composable
private fun StaminaCalibrationDialog(lastMax: Int?, saving: Boolean, error: String?, onDismiss: () -> Unit,
    onSave: (Int, Int, Int?) -> Unit) {
    var current by rememberSaveable { mutableStateOf("") }
    var maximum by rememberSaveable { mutableStateOf(lastMax?.toString().orEmpty()) }
    var seconds by rememberSaveable { mutableStateOf("") }
    val value = current.toIntOrNull()
    val max = maximum.toIntOrNull()
    val next = seconds.toIntOrNull()
    val validMax = max != null && max in 1..999
    val validCurrent = value != null && value >= 0 && (max == null || value < max)
    val validTime = seconds.isEmpty() || (next != null && next in 1..360)
    BybusDialog(onDismissRequest = { if (!saving) onDismiss() }, title = { Text("手动校准体力") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("每 6 分钟恢复 1 点。下一点的剩余秒数可留空，留空按 6 分钟算。保存后替换本次提醒。")
                StaminaField("当前体力", current, current.isNotEmpty() && !validCurrent) { current = it }
                StaminaField("体力上限", maximum, maximum.isNotEmpty() && !validMax) { maximum = it }
                StaminaField("距下一点（秒）", seconds, !validTime, last = true) { seconds = it }
                val problem = when {
                    maximum.isNotEmpty() && !validMax -> "体力上限应在 1 到 999 之间。"
                    current.isNotEmpty() && !validCurrent -> "当前体力应从 0 起，已满时无需校准。"
                    !validTime -> "请输入 1 到 360 秒，或留空。"
                    else -> error
                }
                problem?.let { Text(it, color = C.Error) }
            }
        },
        confirmButton = {
            Button(onClick = { if (value != null && max != null) onSave(value, max, next) },
                enabled = !saving && validMax && validCurrent && validTime) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !saving) { Text("取消") } })
}

@Composable
private fun StaminaField(label: String, text: String, invalid: Boolean, last: Boolean = false, change: (String) -> Unit) {
    OutlinedTextField(value = text, onValueChange = change, modifier = Modifier.fillMaxWidth(),
        label = { Text(label) }, singleLine = true, isError = invalid,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number,
            imeAction = if (last) ImeAction.Done else ImeAction.Next))
}
