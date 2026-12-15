package com.napplock.app.protection

/** Pure timing rules for temporary unlocks; zero means unlock until the app is left. */
object UnlockTimeoutPolicy {
    fun deadline(nowMillis: Long, timeoutSeconds: Int): Long {
        val safeSeconds = timeoutSeconds.coerceIn(0, 3600)
        if (safeSeconds == 0) return 0L
        val durationMillis = safeSeconds * 1_000L
        return if (nowMillis > Long.MAX_VALUE - durationMillis) Long.MAX_VALUE
        else nowMillis + durationMillis
    }

    fun isExpired(deadlineMillis: Long, nowMillis: Long): Boolean =
        deadlineMillis > 0L && nowMillis >= deadlineMillis

    /**
     * Ignore the app's own biometric activity while the lock surface is visible,
     * and preserve the short transition after successful auth removes that surface.
     */
    fun shouldPreserveLockForInternalAuth(
        currentPackage: String?,
        ownPackage: String,
        lockVisible: Boolean,
        pendingAuth: Boolean,
        pendingAuthUntilMillis: Long,
        nowMillis: Long
    ): Boolean =
        currentPackage == ownPackage &&
            (lockVisible || (pendingAuth && pendingAuthUntilMillis > nowMillis))
}
