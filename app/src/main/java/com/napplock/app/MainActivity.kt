package com.napplock.app

import android.Manifest
import android.app.ActivityManager
import android.content.pm.PackageManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.biometric.BiometricManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Settings as SettingsIcon
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.napplock.app.apps.InstalledApp
import com.napplock.app.apps.InstalledAppRepository
import com.napplock.app.apps.UsageAccess
import com.napplock.app.protection.ProtectionService
import com.napplock.app.protection.ManagedDeviceProtection
import com.napplock.app.protection.ManagedStopStatus
import com.napplock.app.security.AndroidKeystoreVault
import com.napplock.app.security.CredentialStore
import com.napplock.app.security.CredentialType
import com.napplock.app.security.PinConfirmationThrottle
import com.napplock.app.security.PatternInputView
import com.napplock.app.security.SecurityHistory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date

private val Ink = Color(0xFF0B1020)
private val Panel = Color(0xFF151D31)
private val Accent = Color(0xFF8B7CFF)
private val Mint = Color(0xFF63E6BE)
private val Muted = Color(0xFF9AA6C2)
private const val PREFS = "n_app_lock_settings"
private const val PROTECTED_APPS = "protected_packages"

/** One master-credential check authorizes app-list changes for this process only. */
private object AppManagementAuthorization {
    @Volatile private var authorized = false
    fun isAuthorized(): Boolean = authorized
    fun authorize() { authorized = true }
    fun revoke() { authorized = false }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        setContent { NAppLockTheme { NAppLockRoot() } }
    }
}

@Composable
private fun NAppLockTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent, secondary = Mint, background = Ink, surface = Panel,
            onPrimary = Color.White, onBackground = Color(0xFFF5F6FF), onSurface = Color(0xFFF5F6FF)
        ),
        content = content
    )
}

@Composable
private fun NAppLockRoot() {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var showSettings by remember { mutableStateOf(false) }
    var recoveryNotice by remember { mutableStateOf<String?>(null) }

    // Android 13+ lets the user stop the whole app from Active apps. The OS
    // sends no callback, so recover only when the user next opens N APP LOCK.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val prefs = context.getSharedPreferences(PREFS, 0)
        if (prefs.getBoolean("protection_enabled", false)) {
            val activityManager = context.getSystemService(android.content.Context.ACTIVITY_SERVICE) as ActivityManager
            val running = activityManager.getRunningServices(100).orEmpty()
                .any { it.service.className == ProtectionService::class.java.name }
            if (!running) {
                val stoppedFromActiveApps = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    runCatching {
                        activityManager.getHistoricalProcessExitReasons(context.packageName, 0, 5)
                            .firstOrNull()?.reason == android.app.ApplicationExitInfo.REASON_USER_REQUESTED
                    }.getOrDefault(false)
                } else false
                val restarted = ProtectionService.start(context)
                recoveryNotice = when {
                    restarted && stoppedFromActiveApps ->
                        "Android stopped N APP LOCK from Active apps. Android does not let ordinary apps disable that system Stop control. Protection has now been restarted."
                    restarted ->
                        "Protection service was not running when N APP LOCK reopened. Protection has now been restarted."
                    else ->
                        "Protection is still enabled in your settings, but Android did not allow it to restart. Check Usage Access, overlay permission, notifications and battery restrictions in Settings."
                }
            }
        }
    }

    Scaffold(
        containerColor = Ink,
        bottomBar = {
            NavigationBar(containerColor = Panel) {
                NavigationBarItem(selectedTab == 0, { selectedTab = 0; showSettings = false }, icon = { Icon(Icons.Rounded.Security, "Overview") }, label = { Text("Overview") })
                NavigationBarItem(selectedTab == 1, { selectedTab = 1; showSettings = false }, icon = { Icon(Icons.Rounded.Apps, "My Apps") }, label = { Text("My Apps") })
            }
        }
    ) { padding ->
        when {
            selectedTab == 0 -> OverviewScreen(Modifier.padding(padding), onSetup = { selectedTab = 1; showSettings = false }, onBrandTap = { selectedTab = 1; showSettings = true })
            showSettings -> SettingsScreen(Modifier.padding(padding), onBack = { showSettings = false })
            else -> AppsScreen(Modifier.padding(padding), onOpenSettings = { showSettings = true })
        }
    }
    recoveryNotice?.let { notice ->
        AlertDialog(
            onDismissRequest = { recoveryNotice = null },
            title = { Text("Protection status") },
            text = { Text(notice) },
            confirmButton = {
                TextButton(onClick = { recoveryNotice = null }) { Text("OK") }
            }
        )
    }
}

@Composable
private fun OverviewScreen(modifier: Modifier = Modifier, onSetup: () -> Unit, onBrandTap: () -> Unit) {
    val context = LocalContext.current
    var usageGranted by remember { mutableStateOf(UsageAccess.isGranted(context)) }
    var protectedCount by remember {
        mutableIntStateOf(context.getSharedPreferences(PREFS, 0).getStringSet(PROTECTED_APPS, emptySet())?.size ?: 0)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        usageGranted = UsageAccess.isGranted(context)
        protectedCount = context.getSharedPreferences(PREFS, 0).getStringSet(PROTECTED_APPS, emptySet())?.size ?: 0
    }
    Column(
        modifier = modifier.fillMaxSize().background(Ink).padding(horizontal = 22.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        Row(Modifier.fillMaxWidth().clickable(onClick = onBrandTap), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text("N APP LOCK", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp)
                Text("YOUR PRIVACY, IN YOUR CONTROL", color = Muted, fontSize = 10.sp, letterSpacing = 1.4.sp)
                Text("Tap logo to set up your security", color = Mint, fontSize = 10.sp)
            }
            Image(
                painter = painterResource(id = R.drawable.n_app_lock_brand_mark),
                contentDescription = "N APP LOCK — open security setup",
                modifier = Modifier.size(54.dp)
            )
        }
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp), colors = CardDefaults.cardColors(containerColor = Panel)) {
            Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("PRIVACY OVERVIEW", color = Muted, fontSize = 11.sp, letterSpacing = 1.3.sp, fontWeight = FontWeight.Bold)
                Text("Your digital space.\nYour rules.", color = Color.White, fontSize = 29.sp, lineHeight = 35.sp, fontWeight = FontWeight.Bold)
                Text("Select apps and grant the required access to prepare protection.", color = Muted, fontSize = 14.sp, lineHeight = 21.sp)
                Button(onClick = onSetup, Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp), colors = ButtonDefaults.buttonColors(containerColor = Accent)) {
                    Icon(Icons.Rounded.Apps, contentDescription = null)
                    Spacer(Modifier.size(9.dp))
                    Text("Choose apps to protect", fontWeight = FontWeight.Bold)
                }
            }
        }
        Text("SECURITY AT A GLANCE", color = Muted, fontSize = 11.sp, letterSpacing = 1.4.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MetricCard(protectedCount.toString(), "Selected apps", Icons.Rounded.Apps, Modifier.weight(1f))
            MetricCard(if (usageGranted) "Granted" else "Required", "Usage access", Icons.Rounded.Visibility, Modifier.weight(1f))
        }
        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF17283A)), shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (usageGranted) "Usage access is enabled" else "One setup step remains", color = Color.White, fontWeight = FontWeight.SemiBold)
                Text(if (usageGranted) "App activity can now be detected by the app." else "Open Settings and allow N APP LOCK to access usage data.", color = Muted, fontSize = 12.sp)
                if (!usageGranted) OutlinedButton(onClick = { context.startActivity(UsageAccess.settingsIntent()) }) { Text("Grant usage access") }
            }
        }
    }
}

@Composable
private fun AppsScreen(modifier: Modifier = Modifier, onOpenSettings: () -> Unit) {
    val context = LocalContext.current
    var apps by remember { mutableStateOf<List<InstalledApp>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var appLoadError by remember { mutableStateOf<String?>(null) }
    var search by remember { mutableStateOf("") }
    var selected by remember {
        mutableStateOf(context.getSharedPreferences(PREFS, 0).getStringSet(PROTECTED_APPS, emptySet())?.toSet() ?: emptySet())
    }
    var selectedList by remember { mutableIntStateOf(0) }
    var appTypeFilter by remember { mutableStateOf("All") }
    var menuExpanded by remember { mutableStateOf(false) }
    var showChangeAuth by remember { mutableStateOf(false) }
    var authPin by remember { mutableStateOf("") }
    var authPattern by remember { mutableStateOf<List<String>>(emptyList()) }
    var authCredentialType by remember { mutableStateOf<CredentialType?>(null) }
    var authError by remember { mutableStateOf<String?>(null) }
    var listSaveMessage by remember { mutableStateOf<String?>(null) }
    var pendingPackage by remember { mutableStateOf<String?>(null) }
    var pendingEnabled by remember { mutableStateOf(false) }
    var checkingAuth by remember { mutableStateOf(false) }
    var managementAuthorized by remember { mutableStateOf(AppManagementAuthorization.isAuthorized()) }
    val authScope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        try {
            apps = withContext(Dispatchers.IO) {
                InstalledAppRepository(context.packageManager).loadLaunchableApps(context.packageName)
            }
            appLoadError = null
        } catch (error: Exception) {
            appLoadError = error.message ?: "Installed apps could not be loaded. Reopen N APP LOCK and try again."
        } finally {
            loading = false
        }
    }
    val visibleApps = apps.filter { app ->
        app.label.contains(search, ignoreCase = true) &&
            (if (selectedList == 0) app.packageName in selected else app.packageName !in selected) &&
            when (appTypeFilter) {
                "System" -> app.isSystemApp
                "User" -> !app.isSystemApp
                else -> true
            }
    }
    Column(modifier.fillMaxSize().background(Ink).padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text("My Apps", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                Text("Manage which apps are protected", color = Muted, fontSize = 12.sp)
            }
            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "More options", tint = Color.White)
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    DropdownMenuItem(
                        text = { Text("Settings") },
                        leadingIcon = { Icon(Icons.Rounded.SettingsIcon, contentDescription = null) },
                        onClick = { menuExpanded = false; onOpenSettings() }
                    )
                }
            }
        }
        TabRow(selectedTabIndex = selectedList, containerColor = Panel, contentColor = Accent) {
            Tab(selected = selectedList == 0, onClick = { selectedList = 0 }, text = { Text("Locked Apps (${selected.size})") })
            Tab(selected = selectedList == 1, onClick = { selectedList = 1 }, text = { Text("Unlocked Apps (${(apps.size - selected.size).coerceAtLeast(0)})") })
        }
        OutlinedTextField(value = search, onValueChange = { search = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Search apps") })
        listSaveMessage?.let { Text(it, color = if (it.startsWith("Saved")) Mint else Color(0xFFFF7777), fontSize = 11.sp) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("All", "User", "System").forEach { filter ->
                FilterChip(
                    selected = appTypeFilter == filter,
                    onClick = { appTypeFilter = filter },
                    label = { Text(filter) }
                )
            }
        }
        when {
            loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            visibleApps.isEmpty() -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Text(
                    appLoadError ?: if (selectedList == 0) "No locked apps yet. Select an app from Unlocked Apps." else "No unlocked apps found.",
                    color = if (appLoadError != null) Color(0xFFFF7777) else Muted
                )
            }
            else -> LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(visibleApps, key = { it.packageName }) { app ->
                    val checked = app.packageName in selected
                    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(16.dp)) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Image(
                                bitmap = remember(app.packageName) { app.icon.toBitmap(96, 96).asImageBitmap() },
                                contentDescription = "${app.label} icon",
                                modifier = Modifier.size(42.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(app.label, color = Color.White, fontWeight = FontWeight.SemiBold)
                                Text(
                                    (if (checked) "Protected" else "Not protected") +
                                        if (app.isSystemApp) " · System app" else " · User app",
                                    color = Muted,
                                    fontSize = 10.sp
                                )
                            }
                            Switch(checked = checked, onCheckedChange = { enabled ->
                                if (managementAuthorized || AppManagementAuthorization.isAuthorized()) {
                                    val updated = if (enabled) selected + app.packageName else selected - app.packageName
                                    val saved = context.getSharedPreferences(PREFS, 0).edit()
                                        .putStringSet(PROTECTED_APPS, updated.toSet()).commit()
                                    if (saved) {
                                        selected = updated
                                        listSaveMessage = "Saved. Your master credential remains authorized for the rest of this app session."
                                        SecurityHistory.record(context, "Protected-app list changed", app.packageName)
                                    } else {
                                        listSaveMessage = "Could not save this app selection. Please try again."
                                    }
                                } else {
                                    pendingPackage = app.packageName
                                    pendingEnabled = enabled
                                    authPin = ""
                                    authPattern = emptyList()
                                    authError = null
                                    authCredentialType = runCatching {
                                        CredentialStore(AndroidKeystoreVault(context)).currentType()
                                    }.getOrElse {
                                        authError = it.message ?: "Saved credential type could not be read."
                                        null
                                    }
                                    showChangeAuth = true
                                }
                            })
                        }
                    }
                }
            }
        }
    }
    if (showChangeAuth) {
        val credentialReady = authCredentialType != null
        val candidateCredential = when (authCredentialType) {
            CredentialType.PATTERN -> authPattern.joinToString("-")
            else -> authPin
        }
        AlertDialog(
            onDismissRequest = { if (!checkingAuth) { showChangeAuth = false; authPin = ""; authPattern = emptyList() } },
            title = { Text("Confirm security change") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Enter your saved " + (authCredentialType?.label ?: "credential") + " to change the protected-app list.")
                    when (authCredentialType) {
                        CredentialType.PATTERN -> PatternEntry(
                            label = "Draw the same pattern you set as your app lock",
                            selected = authPattern,
                            onSelected = { authPattern = it; authError = null }
                        )
                        CredentialType.PIN -> OutlinedTextField(
                            value = authPin,
                            onValueChange = { authPin = it.filter { ch -> ch in '0'..'9' }.take(6) },
                            label = { Text("Enter your saved PIN") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true
                        )
                        CredentialType.PASSWORD -> OutlinedTextField(
                            value = authPin,
                            onValueChange = { authPin = it.take(64) },
                            label = { Text("Enter your saved password") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true
                        )
                        null -> Text("The saved credential type is unavailable. No app-list changes can be made until secure credential recovery is completed.", color = Color(0xFFFF7777))
                    }
                    authError?.let { Text(it, color = Color(0xFFFF7777)) }
                }
            },
            confirmButton = {
                TextButton(enabled = !checkingAuth && credentialReady &&
                    (if (authCredentialType == CredentialType.PATTERN) authPattern.size >= 4 else authPin.isNotBlank()),
                    onClick = {
                    checkingAuth = true
                    val candidate = candidateCredential
                    authScope.launch {
                        val (valid, remaining) = withContext(Dispatchers.IO) {
                            val wait = PinConfirmationThrottle.remainingLockoutMillis(context)
                            if (wait != 0L) false to wait
                            else {
                                val accepted = runCatching { CredentialStore(AndroidKeystoreVault(context)).verify(candidate) }.getOrDefault(false)
                                val reset = if (accepted) PinConfirmationThrottle.recordSuccess(context) else false
                                val remaining = if (!accepted) PinConfirmationThrottle.recordFailure(context) else if (reset) 0L else -1L
                                (accepted && reset) to remaining
                            }
                        }
                        checkingAuth = false
                        if (valid) {
                            AppManagementAuthorization.authorize()
                            managementAuthorized = true
                            val pkg = pendingPackage
                            if (pkg != null) {
                                val updated = if (pendingEnabled) selected + pkg else selected - pkg
                                val saved = context.getSharedPreferences(PREFS, 0).edit().putStringSet(PROTECTED_APPS, updated.toSet()).commit()
                                if (saved) {
                                    selected = updated
                                    listSaveMessage = "Saved. Your master credential remains authorized for the rest of this app session."
                                    SecurityHistory.record(context, "Protected-app list changed", pkg)
                                    showChangeAuth = false
                                    authPin = ""; authPattern = emptyList()
                                } else { authError = "The app list could not be saved. No app selection was changed. Try again." }
                            } else { showChangeAuth = false; authPin = ""; authPattern = emptyList() }
                        } else {
                            authPin = ""; authPattern = emptyList()
                            authError = when {
                                remaining < 0L -> "Security lockout state could not be saved. No security settings were changed."
                                remaining > 0L -> "Too many attempts. Try again in " + (remaining / 60_000L).coerceAtLeast(1) + " minute(s)."
                                else -> "Incorrect " + (authCredentialType?.label?.lowercase() ?: "credential") + ". No security settings were changed."
                            }
                        }
                    }
                }) { Text(if (checkingAuth) "Checking…" else "Confirm") }
            },
            dismissButton = { TextButton(enabled = !checkingAuth, onClick = { showChangeAuth = false; authPin = ""; authPattern = emptyList() }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun SettingsScreen(modifier: Modifier = Modifier, onBack: () -> Unit) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(UsageAccess.isGranted(context)) }
    var overlayGranted by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var notificationsGranted by remember { mutableStateOf(Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) }
    var credentialReadError by remember { mutableStateOf<String?>(null) }
    var hasPin by remember {
        mutableStateOf(runCatching { CredentialStore(AndroidKeystoreVault(context)).hasCredential() }.getOrElse {
            credentialReadError = it.message ?: "Credential storage could not be read."
            false
        })
    }
    var showPinDialog by remember { mutableStateOf(false) }
    var showStopAuth by remember { mutableStateOf(false) }
    var stopPin by remember { mutableStateOf("") }
    var stopError by remember { mutableStateOf<String?>(null) }
    var checkingStop by remember { mutableStateOf(false) }
    var currentPin by remember { mutableStateOf("") }
    var credentialType by remember { mutableStateOf(CredentialType.PIN) }
    var existingCredentialType by remember { mutableStateOf<CredentialType?>(null) }
    var currentNodes by remember { mutableStateOf<List<String>>(emptyList()) }
    var newNodes by remember { mutableStateOf<List<String>>(emptyList()) }
    var confirmNodes by remember { mutableStateOf<List<String>>(emptyList()) }
    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var savingPin by remember { mutableStateOf(false) }
    var historyEntries by remember { mutableStateOf(SecurityHistory.recent(context, 8)) }
    val settingsPrefs = remember { context.getSharedPreferences(PREFS, 0) }
    var biometricAvailable by remember { mutableStateOf(runCatching { BiometricManager.from(context).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS }.getOrDefault(false)) }
    var biometricToggle by remember { mutableStateOf(settingsPrefs.getBoolean("biometric_unlock_enabled", true)) }
    var biometricPreferenceMessage by remember { mutableStateOf<String?>(null) }
    var unlockTimeout by remember { mutableIntStateOf(settingsPrefs.getInt("unlock_timeout_seconds", 0)) }
    var timeoutPreferenceMessage by remember { mutableStateOf<String?>(null) }
    var serviceRunning by remember { mutableStateOf(false) }
    var managedStopStatus by remember {
        mutableStateOf(ManagedStopStatus(false, "Checking managed-device policy"))
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val started = ProtectionService.start(context)
            serviceRunning = started
            managedStopStatus = ManagedDeviceProtection.enforceIfDeviceOwner(context)
            message = if (started) {
                "Protection service started. Its ongoing notification is enabled."
            } else {
                "Protection could not start safely. Check Usage Access, overlay permission, saved credential and Android background restrictions."
            }
        } else {
            message = "Notification permission is required so protection remains visible. Enable notifications in Android Settings to continue."
        }
    }
    val scope = rememberCoroutineScope()
    var selectedCount by remember { mutableIntStateOf(context.getSharedPreferences(PREFS, 0).getStringSet(PROTECTED_APPS, emptySet())?.size ?: 0) }
    var bootRecoveryNeedsAttention by remember {
        mutableStateOf(settingsPrefs.getBoolean("boot_recovery_needs_attention", false))
    }
    fun refreshHealth() {
        granted = UsageAccess.isGranted(context)
        overlayGranted = Settings.canDrawOverlays(context)
        notificationsGranted = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        val credentialStatus = runCatching { CredentialStore(AndroidKeystoreVault(context)).hasCredential() }
        hasPin = credentialStatus.getOrDefault(false)
        credentialReadError = credentialStatus.exceptionOrNull()?.let { it.message ?: "Credential storage could not be read." }
        selectedCount = context.getSharedPreferences(PREFS, 0).getStringSet(PROTECTED_APPS, emptySet())?.size ?: 0
        historyEntries = SecurityHistory.recent(context, 8)
        bootRecoveryNeedsAttention = settingsPrefs.getBoolean("boot_recovery_needs_attention", false)
        managedStopStatus = ManagedDeviceProtection.enforceIfDeviceOwner(context)
        val activityManager = context.getSystemService(android.content.Context.ACTIVITY_SERVICE) as ActivityManager
        serviceRunning = activityManager.getRunningServices(100).orEmpty().any { it.service.className == ProtectionService::class.java.name }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        refreshHealth()
        biometricAvailable = runCatching { BiometricManager.from(context).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS }.getOrDefault(false)
        biometricToggle = settingsPrefs.getBoolean("biometric_unlock_enabled", true)
    }
    LaunchedEffect(Unit) {
        if (!hasPin && credentialReadError == null) showPinDialog = true
    }
    Column(modifier.fillMaxSize().background(Ink).verticalScroll(rememberScrollState()).padding(22.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White) }
            Text("Settings", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Bold)
        }
        Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Protection health", color = Color.White, fontWeight = FontWeight.Bold)
                    TextButton(onClick = { refreshHealth() }) { Text("Refresh") }
                }
                HealthLine("Protected apps", if (selectedCount > 0) "$selectedCount selected" else "None selected", selectedCount > 0)
                HealthLine("Secure credential", when {
                    credentialReadError != null -> "Storage error"
                    hasPin -> "Configured"
                    else -> "Not configured"
                }, hasPin && credentialReadError == null)
                credentialReadError?.let { Text("Credential storage error: $it. Protection setup is blocked until secure recovery succeeds.", color = Color(0xFFFF7777), fontSize = 12.sp) }
                HealthLine("Usage Access", if (granted) "Granted" else "Required", granted)
                HealthLine("Overlay permission", if (overlayGranted) "Granted" else "Required", overlayGranted)
                HealthLine("Protection notification", if (notificationsGranted) "Enabled" else "Permission required", notificationsGranted)
                HealthLine("Protection service", if (serviceRunning) "Running" else "Not running", serviceRunning)
                HealthLine("Android Active apps Stop", managedStopStatus.message, managedStopStatus.protected)
                if (!managedStopStatus.protected) {
                    Text(
                        "On a normal personal Android install, N APP LOCK cannot hide or block the system Stop button. Blocking it requires Device Owner managed-device enrollment, normally provisioned on a fresh or reset device.",
                        color = Muted,
                        fontSize = 11.sp
                    )
                }
                if (bootRecoveryNeedsAttention) {
                    Text("Reboot recovery needs attention. Open N APP LOCK and re-enable protection after checking Usage Access and overlay permission.", color = Color(0xFFFFC36B), fontSize = 12.sp)
                }
                Text("Local diagnostics only. Battery controls and manufacturer restrictions can still interrupt monitoring.", color = Muted, fontSize = 11.sp)
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Recent security activity", color = Color.White, fontWeight = FontWeight.Bold)
                    TextButton(onClick = {
                        SecurityHistory.clear(context)
                        historyEntries = emptyList()
                    }) { Text("Clear") }
                }
                if (historyEntries.isEmpty()) {
                    Text("No security events recorded yet.", color = Muted, fontSize = 12.sp)
                } else {
                    historyEntries.forEach { entry ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(entry.event, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Text(
                                SimpleDateFormat("MMM d, HH:mm", LocalLocale.current.platformLocale).format(Date(entry.timestamp)) +
                                    if (entry.packageName.isNotBlank()) " · ${entry.packageName}" else "",
                                color = Muted,
                                fontSize = 10.sp
                            )
                        }
                    }
                }
                Text("Stored only on this device. Credential values are never recorded.", color = Muted, fontSize = 10.sp)
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("1. Secure credential", color = Color.White, fontWeight = FontWeight.Bold)
                Text(
                    when {
                        credentialReadError != null -> "Saved credential data could not be read. Editing is blocked; use secure phone authentication to recover it."
                        hasPin -> "A secure credential is saved on this device."
                        else -> "Create a PIN, pattern or password before enabling protection."
                    },
                    color = Muted
                )
                Button(
                    enabled = credentialReadError == null,
                    onClick = {
                        val typeResult = runCatching { CredentialStore(AndroidKeystoreVault(context)).currentType() }
                        if (typeResult.isFailure) {
                            credentialReadError = typeResult.exceptionOrNull()?.message ?: "Credential storage could not be read."
                            message = "Credential could not be safely opened. Use secure recovery instead."
                        } else {
                            existingCredentialType = typeResult.getOrNull()
                            credentialType = existingCredentialType ?: CredentialType.PIN
                            currentPin = ""; pin = ""; confirmPin = ""
                            currentNodes = emptyList(); newNodes = emptyList(); confirmNodes = emptyList()
                            message = null
                            showPinDialog = true
                        }
                    }
                ) { Text(if (hasPin) "Change credential" else "Create credential") }
                if (hasPin || credentialReadError != null) {
                    OutlinedButton(
                        onClick = {
                            context.startActivity(Intent(context, PinRecoveryActivity::class.java))
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Forgot credential? Recover with phone security") }
                    Text("Use your Android screen lock or supported biometric to reset your app credential to a new PIN.", color = Muted, fontSize = 11.sp)
                }
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("2. Biometric unlock", color = Color.White, fontWeight = FontWeight.Bold)
                Text("When you open a protected app, Android automatically shows its secure fingerprint/biometric prompt first. Your credential fallback remains available below; biometric data stays with Android.", color = Muted, fontSize = 12.sp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if (biometricToggle) "Enabled" else "Disabled", color = if (biometricToggle) Mint else Muted)
                        Text(if (biometricAvailable) "Strong biometric is available on this device." else "Preference saved. Enroll a supported fingerprint/biometric in Android Settings; PIN remains available until then.", color = Muted, fontSize = 10.sp)
                    }
                    Switch(
                        checked = biometricToggle,
                        enabled = true,
                        onCheckedChange = { enabled ->
                            val saved = settingsPrefs.edit().putBoolean("biometric_unlock_enabled", enabled).commit()
                            if (saved) {
                                biometricToggle = enabled
                                biometricPreferenceMessage = null
                            } else {
                                biometricPreferenceMessage = "Biometric preference could not be saved. The previous setting is unchanged."
                            }
                        }
                    )
                }
                biometricPreferenceMessage?.let { Text(it, color = Color(0xFFFF7777), fontSize = 11.sp) }
                Text("This switch controls the biometric-first prompt for every protected app. If authentication fails or is cancelled, use your single N APP LOCK master credential instead.", color = Muted, fontSize = 11.sp)
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("3. Automatic re-lock", color = Color.White, fontWeight = FontWeight.Bold)
                Text("Choose how long an app stays unlocked after the correct credential. Screen-off always locks again.", color = Muted, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0, 15, 30, 60).forEach { seconds ->
                        FilterChip(
                            selected = unlockTimeout == seconds,
                            onClick = {
                                val saved = settingsPrefs.edit().putInt("unlock_timeout_seconds", seconds).commit()
                                if (saved) {
                                    unlockTimeout = seconds
                                    timeoutPreferenceMessage = null
                                } else {
                                    timeoutPreferenceMessage = "Unlock timeout could not be saved. The previous setting is unchanged."
                                }
                            },
                            label = { Text(if (seconds == 0) "Until exit" else "${seconds}s") }
                        )
                    }
                }
                timeoutPreferenceMessage?.let { Text(it, color = Color(0xFFFF7777), fontSize = 11.sp) }
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("4. Required permissions", color = Color.White, fontWeight = FontWeight.Bold)
                Text("Usage access: ${if (granted) "Granted" else "Required"}", color = if (granted) Mint else Muted)
                Button(onClick = { context.startActivity(UsageAccess.settingsIntent()) }) { Text("Open Usage Access settings") }
                Text("Display over other apps: ${if (overlayGranted) "Granted" else "Required"}", color = if (overlayGranted) Mint else Muted)
                Button(onClick = { context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))) }) { Text("Allow display over other apps") }
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("5. Start protection", color = Color.White, fontWeight = FontWeight.Bold)
                Text("$selectedCount apps selected", color = Muted)
                Text("Protection service: ${if (serviceRunning) "Running" else "Stopped"}", color = if (serviceRunning) Mint else Muted)
                Button(
                    onClick = {
                        granted = UsageAccess.isGranted(context)
                        overlayGranted = Settings.canDrawOverlays(context)
                        val credentialStatus = runCatching { CredentialStore(AndroidKeystoreVault(context)).hasCredential() }
                        hasPin = credentialStatus.getOrDefault(false)
                        credentialReadError = credentialStatus.exceptionOrNull()?.let { it.message ?: "Credential storage could not be read." }
                        when {
                            credentialReadError != null -> message = "Saved credential storage is unavailable. Use secure recovery before enabling protection."
                            selectedCount == 0 -> message = "Choose at least one app in My apps first."
                            !hasPin -> message = "Create your secure credential first."
                            !granted -> message = "Grant Usage Access first."
                            !overlayGranted -> message = "Allow Display over other apps first."
                            else -> {
                                if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    message = if (ProtectionService.start(context)) {
                                        serviceRunning = true
                                        "Protection service started. Its ongoing notification is enabled."
                                    } else {
                                        "Protection could not start safely. Check Usage Access, overlay permission, saved credential and Android background restrictions."
                                    }
                                }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Icon(Icons.Rounded.PlayArrow, null); Spacer(Modifier.width(8.dp)); Text("Enable app protection") }
                OutlinedButton(onClick = { stopPin = ""; stopError = null; showStopAuth = true }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.Stop, null); Spacer(Modifier.width(8.dp)); Text("Stop protection")
                }
                Text("Protection uses a foreground monitor, Usage Access and an approved overlay. Credential confirmation protects in-app shutdown and app-list changes. Android system Settings can still force-stop or uninstall ordinary apps; only fully managed Device Owner deployment can apply stronger device-wide restrictions.", color = Muted, fontSize = 12.sp)
                message?.let { Text(it, color = Mint, fontSize = 12.sp) }
            }
        }
    }
    if (showPinDialog) {
        AlertDialog(
            onDismissRequest = {
                if (!savingPin) {
                    showPinDialog = false
                    currentPin = ""; pin = ""; confirmPin = ""
                    currentNodes = emptyList(); newNodes = emptyList(); confirmNodes = emptyList()
                }
            },
            title = { Text(if (hasPin) "Change secure credential" else "Create secure credential") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (hasPin) {
                        if (existingCredentialType == CredentialType.PATTERN) {
                            PatternEntry("Current pattern", currentNodes) { currentNodes = it; currentPin = it.joinToString("-") }
                        } else {
                            OutlinedTextField(value = currentPin, onValueChange = { currentPin = it.take(64) }, label = { Text("Current ${existingCredentialType?.label ?: "credential"}") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), visualTransformation = PasswordVisualTransformation(), singleLine = true)
                        }
                    }
                    Text("Choose credential type", color = Muted, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CredentialType.entries.forEach { type ->
                            FilterChip(selected = credentialType == type, enabled = !savingPin, onClick = {
                                credentialType = type; pin = ""; confirmPin = ""; newNodes = emptyList(); confirmNodes = emptyList()
                            }, label = { Text(type.label) })
                        }
                    }
                    when (credentialType) {
                        CredentialType.PIN -> {
                            OutlinedTextField(value = pin, onValueChange = { pin = it.filter { digit -> digit in '0'..'9' }.take(6) }, label = { Text("New PIN (4–6 digits)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), visualTransformation = PasswordVisualTransformation(), singleLine = true)
                            OutlinedTextField(value = confirmPin, onValueChange = { confirmPin = it.filter { digit -> digit in '0'..'9' }.take(6) }, label = { Text("Confirm PIN") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), visualTransformation = PasswordVisualTransformation(), singleLine = true)
                        }
                        CredentialType.PASSWORD -> {
                            OutlinedTextField(value = pin, onValueChange = { pin = it.take(64) }, label = { Text("New password (8–64 characters)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), visualTransformation = PasswordVisualTransformation(), singleLine = true)
                            OutlinedTextField(value = confirmPin, onValueChange = { confirmPin = it.take(64) }, label = { Text("Confirm password") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), visualTransformation = PasswordVisualTransformation(), singleLine = true)
                        }
                        CredentialType.PATTERN -> {
                            PatternEntry("Draw new pattern (at least 4 nodes)", newNodes) { newNodes = it; pin = it.joinToString("-") }
                            PatternEntry("Confirm pattern", confirmNodes) { confirmNodes = it; confirmPin = it.joinToString("-") }
                        }
                    }
                    Text("PIN: 4–6 digits; avoid repeated or sequential digits. Pattern: at least 4 different nodes on a 3×3 grid. Password: 8–64 characters with letters and numbers.", color = Muted, fontSize = 12.sp)
                    message?.let { Text(it, color = Color(0xFFFF7777), fontSize = 12.sp) }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !savingPin,
                    onClick = {
                        if (hasPin && currentPin.isBlank()) {
                            message = "Enter your current credential."
                        } else if (pin != confirmPin) {
                            message = "Credentials do not match."
                        } else {
                            savingPin = true
                            val candidate = pin
                            val previous = currentPin
                            val selectedType = credentialType
                            val changingExistingPin = hasPin
                            scope.launch {
                                val result = withContext(Dispatchers.IO) {
                                    runCatching {
                                        val store = CredentialStore(AndroidKeystoreVault(context))
                                        if (changingExistingPin) {
                                            val wait = PinConfirmationThrottle.remainingLockoutMillis(context)
                                            if (wait != 0L) {
                                                throw IllegalArgumentException(
                                                    if (wait < 0L) "Security lockout state could not be read or saved. Credential was not changed."
                                                    else "Too many attempts. Try again in ${(wait / 60_000L).coerceAtLeast(1)} minute(s)."
                                                )
                                            }
                                            if (!store.verify(previous)) {
                                                val remaining = PinConfirmationThrottle.recordFailure(context)
                                                throw IllegalArgumentException(
                                                    when {
                                                        remaining < 0L -> "Security lockout state could not be saved. Credential was not changed."
                                                        remaining > 0L -> "Too many attempts. Try again in ${(remaining / 60_000L).coerceAtLeast(1)} minute(s)."
                                                        else -> "Current credential is incorrect."
                                                    }
                                                )
                                            }
                                            if (!PinConfirmationThrottle.recordSuccess(context)) {
                                                throw IllegalArgumentException("Security lockout state could not be reset safely. Credential was not changed.")
                                            }
                                        }
                                        store.create(selectedType, candidate)
                                    }
                                }
                                savingPin = false
                                result.onSuccess {
                                    AppManagementAuthorization.revoke()
                                    hasPin = true
                                    existingCredentialType = selectedType
                                    credentialReadError = null
                                    showPinDialog = false
                                    currentPin = ""
                                    pin = ""
                                    confirmPin = ""
                                    currentNodes = emptyList()
                                    newNodes = emptyList()
                                    confirmNodes = emptyList()
                                    message = "${selectedType.label} saved securely."
                                }.onFailure {
                                    message = it.message ?: "PIN could not be saved."
                                }
                            }
                        }
                    }
                ) { Text(if (savingPin) "Saving…" else "Save credential") }
            },
            dismissButton = { TextButton(enabled = !savingPin, onClick = {
                showPinDialog = false
                currentPin = ""; pin = ""; confirmPin = ""
                currentNodes = emptyList(); newNodes = emptyList(); confirmNodes = emptyList()
            }) { Text("Cancel") } }
        )
    }
    if (showStopAuth) {
        AlertDialog(
            onDismissRequest = { if (!checkingStop) showStopAuth = false },
            title = { Text("Authorize protection shutdown") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Enter your app credential to stop N APP LOCK protection. This prevents an ordinary in-app tap from disabling all locks.")
                    OutlinedTextField(value = stopPin, onValueChange = { stopPin = it.take(64) }, label = { Text("App credential (PIN, pattern like 1-5-9-6, or password)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), visualTransformation = PasswordVisualTransformation(), singleLine = true)
                    stopError?.let { Text(it, color = Color(0xFFFF7777)) }
                }
            },
            confirmButton = {
                TextButton(enabled = !checkingStop && stopPin.isNotBlank(), onClick = {
                    checkingStop = true
                    val candidate = stopPin
                    scope.launch {
                        val (valid, remaining) = withContext(Dispatchers.IO) {
                            val wait = PinConfirmationThrottle.remainingLockoutMillis(context)
                            if (wait != 0L) false to wait
                            else {
                                val accepted = runCatching { CredentialStore(AndroidKeystoreVault(context)).verify(candidate) }.getOrDefault(false)
                                val reset = if (accepted) PinConfirmationThrottle.recordSuccess(context) else false
                                val remaining = if (!accepted) PinConfirmationThrottle.recordFailure(context) else if (reset) 0L else -1L
                                (accepted && reset) to remaining
                            }
                        }
                        checkingStop = false
                        if (valid) {
                            if (ProtectionService.stop(context)) {
                                AppManagementAuthorization.revoke()
                                SecurityHistory.record(context, "Protection stopped by authenticated user")
                                message = "Protection service stopped after credential confirmation."
                                serviceRunning = false
                                showStopAuth = false
                                stopPin = ""
                            } else {
                                stopError = "Protection could not be safely stopped because the setting could not be saved. Protection remains active."
                            }
                        } else {
                            stopPin = ""
                            stopError = when {
                                remaining < 0L -> "Security lockout state could not be saved. Protection remains active."
                                remaining > 0L -> "Too many attempts. Try again in ${(remaining / 60_000L).coerceAtLeast(1)} minute(s). Protection remains active."
                                else -> "Incorrect credential. Protection remains active."
                            }
                        }
                    }
                }) { Text(if (checkingStop) "Checking…" else "Confirm stop") }
            },
            dismissButton = { TextButton(onClick = { showStopAuth = false; stopPin = "" }) { Text("Cancel") } }
        )
    }
}


@Composable
private fun PatternEntry(label: String, selected: List<String>, onSelected: (List<String>) -> Unit) {
    var patternView by remember { mutableStateOf<PatternInputView?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, color = Muted, fontSize = 12.sp)
        Text(
            if (selected.size < 4) "Swipe through at least 4 different dots"
            else "Pattern captured (${selected.size} dots). Draw again to change.",
            color = Color.White
        )
        AndroidView(
            factory = { context ->
                PatternInputView(context).also { patternView = it }
            },
            modifier = Modifier.fillMaxWidth().height(220.dp),
            update = { view ->
                view.onPatternComplete = { nodes -> onSelected(nodes.map { it.toString() }) }
            }
        )
        TextButton(onClick = {
            patternView?.resetPattern()
            onSelected(emptyList())
        }) { Text("Clear pattern") }
    }
}

@Composable
private fun HealthLine(label: String, value: String, healthy: Boolean) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Muted, fontSize = 13.sp)
        Text(value, color = if (healthy) Mint else Color(0xFFFFC36B), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun MetricCard(value: String, label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier = Modifier) {
    Card(modifier, shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Panel)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(icon, contentDescription = null, tint = Accent)
            Text(value, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text(label, color = Muted, fontSize = 12.sp)
        }
    }
}
