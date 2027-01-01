package com.example.limbuszhcn.stamina

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.Process

/** Private handoff. Only the host process writes reminder state and schedules system alarms. */
class StaminaProvider : ContentProvider() {
    override fun onCreate() = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        if (Binder.getCallingUid() != Process.myUid() || method != "observe" || extras == null) return null
        val current = extras.getInt("current", -1)
        val maximum = extras.getInt("maximum", -1)
        if (current !in 0..999 || maximum !in 1..999) return null
        val app = context?.applicationContext ?: return null
        val token = Binder.clearCallingIdentity()
        try {
            StaminaReminders.observe(app, current, maximum)
            return Bundle().apply { putBoolean("accepted", true) }
        } finally {
            Binder.restoreCallingIdentity(token)
        }
    }

    override fun getType(uri: Uri): String? = null
    override fun query(uri: Uri, projection: Array<out String>?, selection: String?,
        selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0

    companion object {
        internal fun report(host: Context, hostPackage: String, current: Int, maximum: Int): Boolean {
            val values = Bundle().apply {
                putInt("current", current)
                putInt("maximum", maximum)
            }
            val uri = Uri.parse("content://$hostPackage.stamina")
            return host.contentResolver.call(uri, "observe", null, values)?.getBoolean("accepted") == true
        }
    }
}
