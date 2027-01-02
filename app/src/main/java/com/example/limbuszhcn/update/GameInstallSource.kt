package com.example.limbuszhcn.update

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

internal data class GameInstallSource(val packageName: String? = null, val label: String = "来源未知") {
    val canOpen: Boolean get() = packageName != null
}

/** Installer attribution is only a navigation hint, never a trust/compatibility decision. */
internal object GameStores {
    const val UPDATE_ACTION = "io.github.gravere.bybus.playtest.SHOW_GAME_UPDATES"
    private val systemInstallers = setOf("com.android.shell", "com.android.packageinstaller", "com.google.android.packageinstaller",
        "com.miui.packageinstaller", "com.vivo.packageinstaller", "com.samsung.android.packageinstaller")
    private val labels = mapOf("com.android.vending" to "Google Play")

    fun describe(installer: String?, visibleLabel: String?): GameInstallSource {
        if (installer == null) return GameInstallSource()
        if (installer == "io.github.gravere.bybus") return GameInstallSource(label = "上游 BYBUS 文件安装")
        if (installer.startsWith("com.apkpure.")) return GameInstallSource(label = "其他安装来源")
        if (installer in systemInstallers) return GameInstallSource(label = "本地安装")
        val name = labels[installer] ?: visibleLabel?.filterNot(Char::isISOControl)?.trim()?.take(40)
        return if (name.isNullOrBlank()) GameInstallSource(label = "其他安装来源") else GameInstallSource(installer, name)
    }

    fun installedSource(context: Context): GameInstallSource = runCatching {
        val pm = context.packageManager
        @Suppress("DEPRECATION")
        val installer = if (Build.VERSION.SDK_INT >= 30) pm.getInstallSourceInfo(PlayListing.PACKAGE).installingPackageName
            else pm.getInstallerPackageName(PlayListing.PACKAGE)
        val label = installer?.let { runCatching { pm.getApplicationLabel(pm.getApplicationInfo(it, 0)).toString() }.getOrNull() }
        describe(installer, label)
    }.getOrDefault(GameInstallSource())
}
