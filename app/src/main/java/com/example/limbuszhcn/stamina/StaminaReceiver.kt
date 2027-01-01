package com.example.limbuszhcn.stamina

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import java.util.concurrent.Executors

class StaminaReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val due = when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> null
            StaminaReminders.ACTION_DUE -> intent.data?.lastPathSegment?.toLongOrNull() ?: return
            else -> return
        }
        val pending = goAsync()
        worker.execute {
            try {
                if (due == null) StaminaReminders.restore(app) else StaminaReminders.deliver(app, due)
            } catch (failure: Exception) {
                Log.w("Stamina", "Unable to process reminder", failure)
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        val worker = Executors.newSingleThreadExecutor()
    }
}
