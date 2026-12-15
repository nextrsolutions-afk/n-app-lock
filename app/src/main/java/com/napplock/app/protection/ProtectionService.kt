package com.napplock.app.protection

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.BroadcastReceiver
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.biometric.BiometricManager
import com.napplock.app.apps.ForegroundAppProbe
import com.napplock.app.apps.UsageAccess
import com.napplock.app.security.AndroidKeystoreVault
import com.napplock.app.security.CredentialStore
import com.napplock.app.security.CredentialType
import com.napplock.app.security.PatternInputView
import com.napplock.app.security.SecurityHistory
import java.util.concurrent.Executors

/**
 * User-started foreground monitor. Uses Usage Access as a detection signal and
 * a user-approved overlay as the lock surface. OEM battery policies can still
 * affect monitoring; this is not a kernel-level launch interceptor.
 */
class ProtectionService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val pinWorker = Executors.newSingleThreadExecutor()
    private val probeWorker = Executors.newSingleThreadExecutor()
    private lateinit var probe: ForegroundAppProbe
    @Volatile private var serviceDestroyed = false
    private var probeInFlight = false
    private lateinit var windowManager: WindowManager
    private var lockView: LinearLayout? = null
    private var lockedPackage: String? = null
    private var unlockedPackage: String? = null
    private var unlockedUntil = 0L
    private var pendingInternalAuthTarget: String? = null
    private var pendingInternalAuthUntil = 0L
    private var lastProbePackage: String? = null
    private val securityPrefs by lazy { getSharedPreferences("n_app_lock_attempts", MODE_PRIVATE) }
    private var failedAttempts = 0
    private var blockedUntil = 0L
    private var lockoutBootCount = -1
    @Volatile private var lockoutStateAvailable = false
    private var screenReceiverRegistered = false

    private val screenStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    // Never carry a temporary app unlock across a screen-off event.
                    unlockedPackage = null
                    unlockedUntil = 0L
                    lastProbePackage = null
                    probe.resetForegroundState()
                    removeLock()
                }
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> {
                    if (!serviceDestroyed) {
                        handler.removeCallbacks(poll)
                        handler.post(poll)
                    }
                }
            }
        }
    }

    private val poll = object : Runnable {
        override fun run() {
            if (serviceDestroyed) return
            if (!UsageAccess.isGranted(this@ProtectionService) || !Settings.canDrawOverlays(this@ProtectionService)) {
                removeLock()
                stopSelf()
                return
            }
            // UsageEvents queries can be expensive (especially the initial lookback).
            // Never execute them on the main thread, and do not queue overlapping probes.
            if (probeInFlight) {
                // Keep the monitor alive if a UsageEvents query takes longer than one interval.
                handler.postDelayed(this, POLL_MS)
                return
            }
            probeInFlight = true
            try {
                probeWorker.execute {
                    val result = runCatching { probe.latestResumedPackage() }
                    handler.post {
                        probeInFlight = false
                        if (serviceDestroyed) return@post
                        val current = result.getOrNull()
                        if (result.isFailure) {
                            // Keep the last known state on transient query errors; retry next cycle.
                            handler.postDelayed(this, POLL_MS)
                            return@post
                        }
                        val pendingAuthTarget = pendingInternalAuthTarget
                        val nowElapsed = SystemClock.elapsedRealtime()
                        if (pendingAuthTarget != null && current == null && nowElapsed < pendingInternalAuthUntil) {
                            // UsageEvents can briefly return no foreground package during the
                            // biometric-to-target handoff. Do not mistake that gap for app exit.
                            handler.postDelayed(this, POLL_MS)
                            return@post
                        } else if (pendingAuthTarget != null && current == pendingAuthTarget) {
                            // The target app has resumed after our biometric activity. Keep its
                            // successful unlock state; this is not an app-exit transition.
                            pendingInternalAuthTarget = null
                            pendingInternalAuthUntil = 0L
                        } else if (pendingAuthTarget != null &&
                            (current != packageName || nowElapsed >= pendingInternalAuthUntil)
                        ) {
                            pendingInternalAuthTarget = null
                            pendingInternalAuthUntil = 0L
                        }
                        if (UnlockTimeoutPolicy.shouldPreserveLockForInternalAuth(
                                current,
                                packageName,
                                lockView != null,
                                pendingInternalAuthTarget != null,
                                pendingInternalAuthUntil,
                                SystemClock.elapsedRealtime()
                            )
                        ) {
                            // BiometricUnlockActivity runs inside N APP LOCK. Preserve the target
                            // state even after the overlay has been removed on successful auth.
                            handler.postDelayed(this, POLL_MS)
                            return@post
                        }
                        if (current == null) {
                            // Leaving an app (or turning the screen off) ends its temporary unlock.
                            unlockedPackage = null
                            unlockedUntil = 0L
                            lastProbePackage = null
                        } else if (current != lastProbePackage) {
                            if (unlockedPackage != current) {
                                unlockedPackage = null
                                unlockedUntil = 0L
                            }
                            lastProbePackage = current
                        }
                        if (unlockedPackage == current && UnlockTimeoutPolicy.isExpired(unlockedUntil, SystemClock.elapsedRealtime())) {
                            unlockedPackage = null
                            unlockedUntil = 0L
                        }
                        val protected = getSharedPreferences(PREFS, MODE_PRIVATE)
                            .getStringSet(PROTECTED_APPS, emptySet()).orEmpty()
                        if (current != null && current in protected && current != packageName && current != unlockedPackage) {
                            if (lockedPackage != current) {
                                removeLock()
                                lockedPackage = current
                            }
                            if (lockView == null) {
                                SecurityHistory.record(this@ProtectionService, "App locked", current)
                                showLock(current)
                            }
                        } else if (current != lockedPackage) {
                            removeLock()
                        }
                        handler.postDelayed(this, POLL_MS)
                    }
                }
            } catch (_: java.util.concurrent.RejectedExecutionException) {
                probeInFlight = false
                // A rejected probe must not permanently stop the protection loop.
                if (!serviceDestroyed) handler.postDelayed(this, POLL_MS)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        probe = ForegroundAppProbe(this)
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val storedAttempts = securityPrefs.getInt("failed_attempts", 0)
        val storedDeadline = securityPrefs.getLong("blocked_until_elapsed", 0L)
        val savedBootCount = securityPrefs.getInt("lockout_boot_count", -2)
        val storedStateValid = LockoutStatePolicy.isValid(storedAttempts, storedDeadline, savedBootCount)
        failedAttempts = if (storedStateValid) storedAttempts else 0
        lockoutBootCount = Settings.Global.getInt(contentResolver, Settings.Global.BOOT_COUNT, -1)
        blockedUntil = if (storedStateValid && lockoutBootCount >= 0) {
            LockoutClockPolicy.restoreDeadline(
                failedAttempts = failedAttempts,
                savedBootCount = savedBootCount,
                currentBootCount = lockoutBootCount,
                savedDeadlineElapsed = storedDeadline,
                nowElapsed = SystemClock.elapsedRealtime()
            )
        } else {
            0L
        }
        // Persist the new boot identity and rebased deadline before accepting attempts.
        val lockoutStatePersisted = storedStateValid && securityPrefs.edit()
            .putInt("lockout_boot_count", lockoutBootCount)
            .putLong("blocked_until_elapsed", blockedUntil)
            .commit()
        // Corrupt counters, unavailable boot identity, or a failed write must fail closed.
        lockoutStateAvailable = storedStateValid && lockoutBootCount >= 0 && lockoutStatePersisted
        startForeground(NOTIFICATION_ID, buildNotification())

        // Register exactly once and include unlock-after-keyguard so a fresh
        // foreground-app probe runs after the user returns to the device.
        val screenFilter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(screenStateReceiver, screenFilter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(screenStateReceiver, screenFilter)
        }
        screenReceiverRegistered = true
        handler.post(poll)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_RESET_ATTEMPTS -> {
                val currentBoot = Settings.Global.getInt(contentResolver, Settings.Global.BOOT_COUNT, -1)
                val persisted = currentBoot >= 0 && securityPrefs.edit()
                    .putInt("failed_attempts", 0)
                    .putLong("blocked_until_elapsed", 0L)
                    .putInt("lockout_boot_count", currentBoot)
                    .commit()
                if (persisted) {
                    failedAttempts = 0
                    blockedUntil = 0L
                    lockoutBootCount = currentBoot
                    lockoutStateAvailable = true
                } else {
                    lockoutStateAvailable = false
                }
            }
            ACTION_BIOMETRIC_UNLOCK -> {
                val target = intent?.getStringExtra(EXTRA_TARGET_PACKAGE)
                val protected = getSharedPreferences(PREFS, MODE_PRIVATE)
                    .getStringSet(PROTECTED_APPS, emptySet()).orEmpty()
                if (lockoutStateAvailable && !target.isNullOrBlank() && target == lockedPackage && target in protected && lockView != null) {
                    SecurityHistory.record(this, "Biometric accepted", target)
                    unlockedPackage = target
                    val timeoutSeconds = getSharedPreferences(PREFS, MODE_PRIVATE)
                        .getInt("unlock_timeout_seconds", 0).coerceIn(0, 3600)
                    unlockedUntil = UnlockTimeoutPolicy.deadline(SystemClock.elapsedRealtime(), timeoutSeconds)
                    // Keep lockedPackage until the protected app is observed again. The
                    // biometric activity briefly becomes the foreground package.
                    removeLock(clearTarget = false)
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        serviceDestroyed = true
        handler.removeCallbacks(poll)
        if (screenReceiverRegistered) {
            runCatching { unregisterReceiver(screenStateReceiver) }
            screenReceiverRegistered = false
        }
        removeLock()
        probeWorker.shutdownNow()
        pinWorker.shutdownNow()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun buildNotification(): Notification {
        val channelId = "n_app_lock_protection"
        val channel = NotificationChannel(channelId, "App protection", NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        val builder = Notification.Builder(this, channelId)
        return builder.setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentTitle("N APP LOCK is active")
            .setContentText("Monitoring the apps you selected")
            .setOngoing(true)
            .build()
    }

    private fun showLock(target: String) {
        val brandLogo = ImageView(this).apply {
            setImageResource(com.napplock.app.R.drawable.n_app_lock_brand_mark)
            contentDescription = "N APP LOCK brand logo"
            scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
            layoutParams = LinearLayout.LayoutParams(88, 88).apply {
                gravity = Gravity.CENTER
                bottomMargin = 8
            }
        }
        val brandName = TextView(this).apply {
            text = getString(com.napplock.app.R.string.app_name)
            textSize = 19f
            letterSpacing = 0.14f
            setTextColor(0xFF63E6BE.toInt())
            gravity = Gravity.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        val brandCaption = TextView(this).apply {
            text = getString(com.napplock.app.R.string.secured_by_n_app_lock)
            textSize = 10f
            letterSpacing = 0.16f
            setTextColor(0xFF9AA6C2.toInt())
            gravity = Gravity.CENTER
        }
        val brandHeader = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            addView(brandLogo)
            addView(brandName, matchParams())
            addView(brandCaption, matchParams())
        }
        val title = TextView(this).apply {
            text = getString(com.napplock.app.R.string.app_protected)
            textSize = 24f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        val credentialTypeResult = runCatching {
            CredentialStore(AndroidKeystoreVault(this)).currentType()
        }
        val credentialUnavailable = credentialTypeResult.isFailure || credentialTypeResult.getOrNull() == null
        val lockoutUnavailable = !lockoutStateAvailable
        var unlockUnavailable = credentialUnavailable || lockoutUnavailable
        // PIN is only a harmless layout placeholder here. All unlock methods are
        // disabled below unless a valid stored credential type was read.
        val credentialType = credentialTypeResult.getOrNull() ?: CredentialType.PIN
        val biometricEnabled = getSharedPreferences(PREFS, MODE_PRIVATE)
            .getBoolean("biometric_unlock_enabled", true)
        val biometricAvailable = runCatching {
            BiometricManager.from(this).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) ==
                BiometricManager.BIOMETRIC_SUCCESS
        }.getOrDefault(false)
        val fingerprintFirst = !credentialUnavailable && !lockoutUnavailable && biometricEnabled && biometricAvailable
        val subtitle = TextView(this).apply {
            text = if (credentialUnavailable) {
                "Saved credential is unavailable. Open N APP LOCK and use secure recovery. App access remains locked."
            } else if (lockoutUnavailable) {
                "Security lockout state could not be verified or saved. App access remains locked. Reopen N APP LOCK and use secure recovery if this continues."
            } else if (fingerprintFirst) "Secured by N APP LOCK. Verify with fingerprint first, or use your PIN below."
                else when (credentialType) {
                    CredentialType.PIN -> "Enter your 4–6 digit app PIN."
                    CredentialType.PATTERN -> "Enter your 3×3 unlock pattern."
                    CredentialType.PASSWORD -> "Enter your app password."
                }
            textSize = 14f
            setTextColor(0xFFB8C2D8.toInt())
            gravity = Gravity.CENTER
        }
        val credentialInput = EditText(this).apply {
            hint = when (credentialType) {
                CredentialType.PIN -> "4–6 digit PIN"
                CredentialType.PATTERN -> "Pattern sequence"
                CredentialType.PASSWORD -> "Password"
            }
            filters = arrayOf(android.text.InputFilter.LengthFilter(if (credentialType == CredentialType.PASSWORD) 64 else 6))
            setSingleLine(true)
            inputType = when (credentialType) {
                CredentialType.PIN -> android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD
                CredentialType.PATTERN -> android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
                CredentialType.PASSWORD -> android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            }
            setTextColor(Color.WHITE)
            setHintTextColor(0xFF9AA6C2.toInt())
            setFilterTouchesWhenObscured(true)
            importantForAutofill = android.view.View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
            imeOptions = android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
            gravity = Gravity.CENTER
        }
        credentialInput.visibility = if (credentialType == CredentialType.PATTERN) android.view.View.GONE else android.view.View.VISIBLE
        val patternSequence = mutableListOf<Int>()
        val patternText = TextView(this).apply {
            text = ""
            textSize = 16f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            visibility = if (credentialType == CredentialType.PATTERN && !credentialUnavailable) android.view.View.VISIBLE else android.view.View.GONE
        }
        val patternInputView = PatternInputView(this).apply {
            visibility = if (credentialType == CredentialType.PATTERN && !credentialUnavailable) android.view.View.VISIBLE else android.view.View.GONE
            onPatternComplete = { nodes ->
                patternSequence.clear()
                patternSequence.addAll(nodes)
                patternText.text = if (nodes.isEmpty()) "" else "● ".repeat(nodes.size).trim()
            }
        }
        val patternGrid = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            visibility = if (credentialType == CredentialType.PATTERN && !credentialUnavailable) android.view.View.VISIBLE else android.view.View.GONE
            addView(patternInputView, matchParams())
            addView(Button(this@ProtectionService).apply {
                text = getString(com.napplock.app.R.string.clear_pattern)
                setFilterTouchesWhenObscured(true)
                setOnClickListener {
                    patternSequence.clear()
                    patternInputView.resetPattern()
                    patternText.text = ""
                }
            }, matchParams())
        }
        val error = TextView(this).apply {
            text = if (credentialUnavailable) "Credential storage could not be read. Do not reinstall or clear app data; use secure recovery from N APP LOCK Settings." else if (lockoutUnavailable) "Security lockout state is unavailable. Unlock is disabled to protect your apps." else ""
            setTextColor(0xFFFF7777.toInt())
            gravity = Gravity.CENTER
        }
        val unlock = Button(this).apply {
            text = getString(com.napplock.app.R.string.unlock_app)
            setFilterTouchesWhenObscured(true)
            visibility = if (fingerprintFirst || credentialUnavailable || lockoutUnavailable) android.view.View.GONE else android.view.View.VISIBLE
            setOnClickListener {
                if (unlockUnavailable) {
                    error.text = getString(com.napplock.app.R.string.secure_credential_state_unavailable)
                    return@setOnClickListener
                }
                if (PinLockoutPolicy.isBlocked(blockedUntil, SystemClock.elapsedRealtime())) {
                    error.text = getString(com.napplock.app.R.string.too_many_attempts_try_later)
                    return@setOnClickListener
                }
                val entered = if (credentialType == CredentialType.PATTERN) patternSequence.joinToString("-") else credentialInput.text?.toString().orEmpty()
                isEnabled = false
                pinWorker.execute {
                    val verification = runCatching {
                        CredentialStore(AndroidKeystoreVault(this@ProtectionService)).verify(entered)
                    }
                    handler.post {
                        isEnabled = true
                        credentialInput.text?.clear()
                        patternSequence.clear()
                        patternInputView.resetPattern()
                        patternText.text = ""
                        if (verification.isFailure) {
                            unlockUnavailable = true
                            isEnabled = false
                            error.text = getString(com.napplock.app.R.string.secure_credential_storage_unavailable)
                        } else if (verification.getOrDefault(false)) {
                            failedAttempts = 0
                            blockedUntil = 0L
                            val resetPersisted = securityPrefs.edit()
                                .putInt("failed_attempts", 0).putLong("blocked_until_elapsed", 0L)
                                .putInt("lockout_boot_count", lockoutBootCount).commit()
                            if (!resetPersisted) {
                                // Permit this just-authenticated app once, but fail closed
                                // for every later unlock until persisted throttle state recovers.
                                lockoutStateAvailable = false
                                error.text = getString(com.napplock.app.R.string.credential_accepted_lockout_not_cleared)
                            }
                            SecurityHistory.record(this@ProtectionService, "Credential accepted", target)
                            unlockedPackage = target
                            val timeoutSeconds = getSharedPreferences(PREFS, MODE_PRIVATE)
                                .getInt("unlock_timeout_seconds", 0).coerceIn(0, 3600)
                            unlockedUntil = UnlockTimeoutPolicy.deadline(SystemClock.elapsedRealtime(), timeoutSeconds)
                            removeLock(clearTarget = false)
                        } else {
                            SecurityHistory.record(this@ProtectionService, "Incorrect credential", target)
                            failedAttempts = (failedAttempts + 1).coerceAtMost(100)
                            val lockoutMs = PinLockoutPolicy.durationMillis(failedAttempts)
                            if (lockoutMs > 0L) {
                                blockedUntil = PinLockoutPolicy.deadline(SystemClock.elapsedRealtime(), failedAttempts)
                                val persisted = securityPrefs.edit()
                                    .putInt("failed_attempts", failedAttempts)
                                    .putLong("blocked_until_elapsed", blockedUntil)
                                    .putInt("lockout_boot_count", lockoutBootCount)
                                    .commit()
                                if (!persisted) {
                                    lockoutStateAvailable = false
                                    unlockUnavailable = true
                                    isEnabled = false
                                    error.text = getString(com.napplock.app.R.string.security_lockout_not_saved)
                                    return@post
                                }
                                val lockoutMinutes = (lockoutMs / 60_000L).coerceAtLeast(1)
                                error.text = if (lockoutMs < 60_000L) {
                                    "Too many attempts. Locked for 30 seconds."
                                } else {
                                    "Too many attempts. Locked for $lockoutMinutes minutes."
                                }
                            } else {
                                val persisted = securityPrefs.edit().putInt("failed_attempts", failedAttempts).commit()
                                if (!persisted) {
                                    lockoutStateAvailable = false
                                    unlockUnavailable = true
                                    isEnabled = false
                                    error.text = getString(com.napplock.app.R.string.security_attempt_counter_not_saved)
                                } else {
                                    error.text = getString(com.napplock.app.R.string.incorrect_credential_attempts_until_lockout, 5 - (failedAttempts % 5))
                                }
                            }
                        }
                    }
                }
            }
        }
        val pinFallback = Button(this).apply {
            text = if (credentialType == CredentialType.PIN) "Use PIN instead" else "Use app credential instead"
            visibility = if (fingerprintFirst && !credentialUnavailable && !lockoutUnavailable) android.view.View.VISIBLE else android.view.View.GONE
            setOnClickListener {
                credentialInput.visibility = if (credentialType == CredentialType.PATTERN) android.view.View.GONE else android.view.View.VISIBLE
                patternGrid.visibility = if (credentialType == CredentialType.PATTERN) android.view.View.VISIBLE else android.view.View.GONE
                patternText.visibility = if (credentialType == CredentialType.PATTERN) android.view.View.VISIBLE else android.view.View.GONE
                unlock.visibility = android.view.View.VISIBLE
                visibility = android.view.View.GONE
                subtitle.text = getString(com.napplock.app.R.string.enter_n_app_lock_credential)
            }
        }
        val recoveryHint = TextView(this).apply {
            text = getString(com.napplock.app.R.string.forgot_credential_recovery_hint)
            textSize = 12f
            setTextColor(0xFFB8C2D8.toInt())
            gravity = Gravity.CENTER
        }
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(48, 40, 48, 40)
            setBackgroundColor(0xFF0B1020.toInt())
            addView(brandHeader, matchParams())
            addView(title, matchParams())
            addView(subtitle, matchParams())
            addView(pinFallback, matchParams())
            addView(credentialInput, matchParams())
            addView(patternText, matchParams())
            addView(patternGrid, matchParams())
            addView(error, matchParams())
            addView(unlock, matchParams())
            addView(recoveryHint, matchParams())
            if (fingerprintFirst || credentialUnavailable || lockoutUnavailable) {
                credentialInput.visibility = android.view.View.GONE
                patternGrid.visibility = android.view.View.GONE
                patternText.visibility = android.view.View.GONE
            }
        }
        lockView = panel
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_DIM_BEHIND or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_SECURE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
            dimAmount = 0.92f
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }
        runCatching { windowManager.addView(panel, params) }
            .onSuccess {
                // Ask Android to show its trusted biometric sheet immediately when
                // the protected app is intercepted. The credential fallback stays
                // visible on the lock surface throughout.
                if (fingerprintFirst && !credentialUnavailable && !lockoutUnavailable) {
                    val authIntent = Intent(this@ProtectionService, com.napplock.app.BiometricUnlockActivity::class.java)
                        .putExtra(EXTRA_TARGET_PACKAGE, target)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
                    pendingInternalAuthTarget = target
                    pendingInternalAuthUntil = SystemClock.elapsedRealtime() + 60_000L
                    runCatching { startActivity(authIntent) }
                        .onFailure {
                            pendingInternalAuthTarget = null
                            pendingInternalAuthUntil = 0L
                            error.text = getString(com.napplock.app.R.string.automatic_biometric_prompt_blocked)
                        }
                }
            }
            .onFailure {
                lockView = null
                Toast.makeText(this, "Could not show lock screen. Check Display over other apps permission.", Toast.LENGTH_LONG).show()
            }
    }

    private fun matchParams() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
    ).apply { bottomMargin = 18 }

    private fun removeLock(clearTarget: Boolean = true) {
        lockView?.let { view -> runCatching { windowManager.removeView(view) } }
        lockView = null
        if (clearTarget) lockedPackage = null
    }

    companion object {
        private const val PREFS = "n_app_lock_settings"
        private const val PROTECTED_APPS = "protected_packages"
        private const val NOTIFICATION_ID = 7101
        private const val ACTION_RESET_ATTEMPTS = "com.napplock.app.action.RESET_PIN_ATTEMPTS"
        const val ACTION_BIOMETRIC_UNLOCK = "com.napplock.app.action.BIOMETRIC_UNLOCK"
        const val EXTRA_TARGET_PACKAGE = "target_package"
        private const val POLL_MS = 400L

        fun start(context: Context): Boolean {
            val appContext = context.applicationContext
            val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val intent = Intent(appContext, ProtectionService::class.java)
            val prerequisitesReady = runCatching {
                prefs.getStringSet(PROTECTED_APPS, emptySet()).orEmpty().isNotEmpty() &&
                    UsageAccess.isGranted(appContext) &&
                    Settings.canDrawOverlays(appContext) &&
                    CredentialStore(AndroidKeystoreVault(appContext)).hasCredential()
            }.getOrDefault(false)
            if (!prerequisitesReady) return false

            // On an enterprise-managed device, apply Android's supported policy
            // that disables user force-stop controls for this package. On ordinary
            // personal installs this is a safe no-op and the system Stop button remains.
            ManagedDeviceProtection.enforceIfDeviceOwner(appContext)

            return try {
                appContext.startForegroundService(intent)
                val saved = prefs.edit()
                    .putBoolean("protection_enabled", true)
                    .putBoolean("boot_recovery_needs_attention", false)
                    .commit()
                if (!saved) {
                    appContext.stopService(intent)
                    false
                } else {
                    true
                }
            } catch (_: Exception) {
                prefs.edit()
                    .putBoolean("protection_enabled", false)
                    .putBoolean("boot_recovery_needs_attention", true)
                    .commit()
                false
            }
        }

        fun stop(context: Context): Boolean {
            val appContext = context.applicationContext
            val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            // Do not stop the live monitor if Android cannot durably record the user's choice.
            if (!prefs.edit().putBoolean("protection_enabled", false).commit()) return false
            return runCatching {
                appContext.stopService(Intent(appContext, ProtectionService::class.java))
                true
            }.getOrDefault(false)
        }

        fun resetAttempts(context: Context): Boolean {
            // Recovery runs from a visible, system-authenticated activity. Persist first,
            // then refresh the in-memory counter if the foreground monitor is already alive.
            val currentBoot = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)
            if (currentBoot < 0) return false
            val saved = context.getSharedPreferences("n_app_lock_attempts", Context.MODE_PRIVATE)
                .edit()
                .putInt("failed_attempts", 0)
                .putLong("blocked_until_elapsed", 0L)
                .putInt("lockout_boot_count", currentBoot)
                .commit()
            if (!saved) return false
            val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
            val running = manager.getRunningServices(100).orEmpty()
                .any { it.service.className == ProtectionService::class.java.name }
            if (running) {
                return runCatching {
                    context.startService(Intent(context, ProtectionService::class.java).setAction(ACTION_RESET_ATTEMPTS))
                    true
                }.getOrDefault(false)
            }
            return true
        }
    }
}
