package com.napplock.app.protection

/** Pure timing rules for temporary unlocks; zero means unlock until the app is left. */
object UnlockTimeoutPolicy {
    fun deadline(nowMillis: Long, timeoutSeconds: Int): Long {
        val safeSeconds = timeoutSeconds.coerceIn(0, 3600)
        return if (safeSeconds == 0) 0L else nowMillis + safeSeconds * 1_000L
    }

    fun isExpired(deadlineMillis: Long, nowMillis: Long): Boolean =
        deadlineMillis > 0L && nowMillis >= deadlineMillis
}
