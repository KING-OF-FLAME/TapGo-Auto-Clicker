package io.github.kingofflame.tapgo.core.engine

import java.time.ZoneId

/** Device signals the engine reads while checking stop rules. Implemented by the app on Android. */
interface RunEnvironment {
    fun nowMs(): Long

    fun zone(): ZoneId

    /** 0–100, or null if unknown. Unknown battery never triggers a battery rule. */
    fun batteryPercent(): Int?

    fun isCharging(): Boolean

    /** Clock only; battery unknown. Used by tests and when no device signals are available. */
    object System : RunEnvironment {
        override fun nowMs(): Long = java.lang.System.currentTimeMillis()
        override fun zone(): ZoneId = ZoneId.systemDefault()
        override fun batteryPercent(): Int? = null
        override fun isCharging(): Boolean = false
    }
}
