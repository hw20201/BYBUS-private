package com.example.limbuszhcn.stamina

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import com.lody.virtual.client.NativeEngine
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/** Registered once by VClient for the game's main process, independently of cruise mode. */
internal class StaminaMonitor private constructor(host: Context, hostPackage: String) :
    Application.ActivityLifecycleCallbacks {
    private val worker = Executors.newSingleThreadScheduledExecutor { task ->
        Thread(task, "bybus-stamina").apply { isDaemon = true }
    }
    private val store by lazy { StaminaStore(host.noBackupFilesDir.toPath()) }
    private val samples = StaminaSampling(
        enabled = { store.read().enabled },
        read = { NativeEngine.readLimbusStamina(it) },
        report = { current, maximum -> StaminaProvider.report(host, hostPackage, current, maximum) }
    )
    private var resumed = 0
    private var polling: ScheduledFuture<*>? = null

    override fun onActivityResumed(activity: Activity) {
        if (++resumed == 1) {
            polling = worker.scheduleWithFixedDelay(samples::poll, 0, 2, TimeUnit.SECONDS)
        }
    }

    override fun onActivityPaused(activity: Activity) {
        if (resumed > 0 && --resumed == 0) {
            polling?.cancel(false)
            polling = null
            worker.execute(samples::pause)
        }
    }

    override fun onActivityCreated(activity: Activity, state: Bundle?) = Unit
    override fun onActivityStarted(activity: Activity) = Unit
    override fun onActivityStopped(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit

    companion object {
        fun start(guest: Application, host: Context, hostPackage: String) {
            guest.registerActivityLifecycleCallbacks(StaminaMonitor(host, hostPackage))
        }
    }
}
