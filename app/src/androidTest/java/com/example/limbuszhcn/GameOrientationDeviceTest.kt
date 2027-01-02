package com.example.limbuszhcn

import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.SystemClock
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.lody.virtual.helper.compat.GameOrientationProbeActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GameOrientationDeviceTest {
    @Test fun unityChoosesReverseLandscapeWithoutAnIntermediateRequest() =
        checkWindow(ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE, ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE)

    @Test fun silentGameFallsBackToManifestOnce() =
        checkWindow(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE)

    private fun checkWindow(unity: Int, expected: Int) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val intent = Intent(context, GameOrientationProbeActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("unity", unity)
        ActivityScenario.launch<GameOrientationProbeActivity>(intent).use { scenario ->
            val deadline = SystemClock.elapsedRealtime() + 8000
            var landscape = false
            while (!landscape && SystemClock.elapsedRealtime() < deadline) {
                scenario.onActivity { landscape = it.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE }
                if (!landscape) SystemClock.sleep(50)
            }
            assertTrue("Expected a landscape window", landscape)
            scenario.onActivity {
                assertEquals(listOf(expected), it.requests)
                assertEquals(expected, it.requestedOrientation)
                it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
            scenario.moveToState(Lifecycle.State.STARTED).moveToState(Lifecycle.State.RESUMED)
            scenario.onActivity {
                assertEquals(listOf(expected, ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED), it.requests)
            }
        }
    }
}
