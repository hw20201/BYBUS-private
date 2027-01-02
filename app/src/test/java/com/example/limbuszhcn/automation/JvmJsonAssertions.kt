package com.example.limbuszhcn.automation

import org.json.JSONObject

// Kotlin 2.3 can resolve the Android SDK's JSONObject before the JVM test
// dependency. Keep the JVM library's recursive comparison (including numbers).
internal fun JSONObject.similar(other: Any?): Boolean =
    JSONObject::class.java.getMethod("similar", Any::class.java).invoke(this, other) as Boolean

internal fun JSONObject.keySet(): Set<String> = keys().asSequence().toSet()
