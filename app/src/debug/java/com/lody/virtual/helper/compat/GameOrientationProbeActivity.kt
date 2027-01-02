package com.lody.virtual.helper.compat

import android.app.Activity
import android.content.pm.ActivityInfo
import android.os.Binder
import android.os.Bundle

/** Exercise the guest lifecycle policy with a real window and a synthetic game token. */
class GameOrientationProbeActivity : Activity() {
    private val token = Binder()
    private val game = ActivityInfo().apply {
        packageName = "com.ProjectMoon.LimbusCompany"
        name = "com.ProjectMoon.LimbusCompany.LimbusCompanyActivity"
        screenOrientation = ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE
    }
    private val default = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    val requests = mutableListOf<Int>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val initial = LimbusGameOrientation.initialDirection(game.packageName, game.name, game.screenOrientation, default)
        if (initial != default) requestedOrientation = initial
        LimbusGameOrientation.applyDirection(this, game, token, default, false)
        val unity = intent.getIntExtra("unity", default)
        if (unity != default) requestedOrientation = unity
        LimbusGameOrientation.applyDirection(this, game, token, default, false)
    }

    override fun onResume() {
        super.onResume()
        LimbusGameOrientation.applyDirection(this, game, token, default, true)
    }

    override fun setRequestedOrientation(value: Int) {
        requests.add(value)
        super.setRequestedOrientation(value)
    }

    override fun onDestroy() {
        LimbusGameOrientation.forget(token)
        super.onDestroy()
    }
}
