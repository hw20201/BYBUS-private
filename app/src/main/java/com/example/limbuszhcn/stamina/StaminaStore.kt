package com.example.limbuszhcn.stamina

import com.example.limbuszhcn.storage.AtomicFiles
import java.nio.file.Files
import java.nio.file.Path
import java.util.Properties

/** One host writer. The game process can read the opt-in without starting the host. */
internal class StaminaStore(directory: Path) {
    val path: Path = directory.resolve("stamina-reminder.properties")

    fun read(): StaminaPlan = runCatching {
        if (!Files.isRegularFile(path) || Files.size(path) !in 1..2048) return StaminaPlan()
        val data = AtomicFiles.readProperties(path)
        StaminaPlan(
            enabled = data.getProperty("enabled").toBooleanStrict(),
            current = data.getProperty("current")?.toInt(),
            maximum = data.getProperty("maximum")?.toInt(),
            observedAtMillis = data.getProperty("observedAt").toLong(),
            dueAtMillis = data.getProperty("due")?.toLong(),
            manual = data.getProperty("manual").toBooleanStrict()
        )
    }.getOrDefault(StaminaPlan())

    fun write(plan: StaminaPlan) {
        if (!plan.enabled) {
            Files.deleteIfExists(path)
            return
        }
        AtomicFiles.properties(path, Properties().apply {
            setProperty("enabled", plan.enabled.toString())
            plan.current?.let { setProperty("current", it.toString()) }
            plan.maximum?.let { setProperty("maximum", it.toString()) }
            setProperty("observedAt", plan.observedAtMillis.toString())
            plan.dueAtMillis?.let { setProperty("due", it.toString()) }
            setProperty("manual", plan.manual.toString())
        })
    }
}
