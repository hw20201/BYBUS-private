package com.example.limbuszhcn.stamina

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.util.Log
import com.example.limbuszhcn.MainActivity
import com.example.limbuszhcn.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** All mutations run off the UI thread in the host process, including provider calls. */
internal object StaminaReminders {
    const val CHANNEL_ID = "stamina_full"
    const val ACTION_DUE = "com.example.limbuszhcn.stamina.DUE"
    private const val NOTICE_ID = 4110
    private val changes = MutableStateFlow(0L)
    val revision = changes.asStateFlow()

    fun ensureChannel(app: Context) {
        app.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "体力满通知", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "体力预计回满时提醒一次"
            }
        )
    }

    private fun store(app: Context) = StaminaStore(app.noBackupFilesDir.toPath())

    @Synchronized
    fun snapshot(app: Context) = store(app).read()

    fun setEnabled(app: Context, enabled: Boolean) {
        if (enabled) ensureChannel(app)
        update(app) { if (enabled) it.copy(enabled = true) else StaminaPlan() }
    }

    fun cancel(app: Context) {
        update(app) { it.cancel() }
    }

    fun observe(app: Context, current: Int, maximum: Int) {
        update(app) { it.observe(current, maximum, System.currentTimeMillis()) }
    }

    fun scheduleManual(app: Context, current: Int, maximum: Int, nextSeconds: Int?): Boolean =
        update(app) { it.calibrate(current, maximum, nextSeconds, System.currentTimeMillis()) }

    @Synchronized
    private fun update(app: Context, change: (StaminaPlan) -> StaminaPlan?): Boolean {
        val store = store(app)
        val old = store.read()
        val plan = change(old) ?: return false
        if (plan == old) return true
        val replaced = old.dueAtMillis != plan.dueAtMillis
        // Keep the old alarm usable if scheduling or persisting its replacement fails.
        val newDue = plan.dueAtMillis?.takeIf { replaced }
        try {
            if (newDue != null) schedule(app, newDue)
            store.write(plan)
        } catch (failure: Exception) {
            if (newDue != null) clearAlarm(app, newDue)
            throw failure
        }
        changes.value++
        if (replaced) old.dueAtMillis?.let { clearAlarm(app, it) }
        app.getSystemService(NotificationManager::class.java).cancel(NOTICE_ID)
        return true
    }

    // Extras do not distinguish PendingIntents. A delayed broadcast must carry its original due time.
    fun alarmIntent(app: Context, due: Long) = Intent(app, StaminaReceiver::class.java)
        .setAction(ACTION_DUE)
        .setData(Uri.parse("bybus-stamina://due/$due"))

    private fun schedule(app: Context, due: Long) {
        val alarm = PendingIntent.getBroadcast(app, 0, alarmIntent(app, due), PendingIntent.FLAG_IMMUTABLE)
        app.getSystemService(AlarmManager::class.java)
            .setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, due, alarm)
    }

    private fun clearAlarm(app: Context, due: Long) {
        // A stale alarm is harmless after the durable plan has changed.
        try {
            val alarm = PendingIntent.getBroadcast(app, 0, alarmIntent(app, due),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_NO_CREATE) ?: return
            app.getSystemService(AlarmManager::class.java).cancel(alarm)
            alarm.cancel()
        } catch (failure: RuntimeException) {
            Log.w("Stamina", "Unable to remove old alarm", failure)
        }
    }

    @Synchronized
    fun restore(app: Context) {
        val due = snapshot(app).dueAtMillis ?: return
        if (due <= System.currentTimeMillis()) deliver(app, due) else schedule(app, due)
    }

    @Synchronized
    fun deliver(app: Context, due: Long) {
        val plan = snapshot(app)
        if (plan.dueAtMillis != due) return
        if (!plan.canDeliver(due, System.currentTimeMillis())) {
            schedule(app, due)
            return
        }
        // Consume before posting so boot, launch and a queued broadcast cannot announce it twice.
        store(app).write(plan.cancel())
        changes.value++
        clearAlarm(app, due)
        ensureChannel(app)
        val manager = app.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 33 && app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED) return
        if (!manager.areNotificationsEnabled() ||
            manager.getNotificationChannel(CHANNEL_ID)?.importance == NotificationManager.IMPORTANCE_NONE) return

        val open = PendingIntent.getActivity(app, NOTICE_ID, Intent(app, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE)
        manager.notify(NOTICE_ID, Notification.Builder(app, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_bus)
            .setCategory(Notification.CATEGORY_REMINDER)
            .setContentTitle("体力预计已回满")
            .setContentText("点击打开归途巴士，实际体力请以游戏为准。")
            .setAutoCancel(true)
            .setContentIntent(open)
            .build())
    }
}
