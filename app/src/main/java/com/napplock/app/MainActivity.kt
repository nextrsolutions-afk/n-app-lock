package com.napplock.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.napplock.app.apps.InstalledApp
import com.napplock.app.apps.InstalledAppRepository
import com.napplock.app.apps.UsageAccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val Ink = Color(0xFF0B1020)
private val Panel = Color(0xFF151D31)
private val Accent = Color(0xFF8B7CFF)
private val Mint = Color(0xFF63E6BE)
private val Muted = Color(0xFF9AA6C2)
private const val PREFS = "n_app_lock_settings"
private const val PROTECTED_APPS = "protected_packages"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
    var selectedTab by remember { mutableIntStateOf(0) }
    Scaffold(
        containerColor = Ink,
        bottomBar = {
            NavigationBar(containerColor = Panel) {
                NavigationBarItem(selectedTab == 0, { selectedTab = 0 }, icon = { Icon(Icons.Rounded.Security, "Overview") }, label = { Text("Overview") })
                NavigationBarItem(selectedTab == 1, { selectedTab = 1 }, icon = { Icon(Icons.Rounded.Apps, "Apps") }, label = { Text("My apps") })
                NavigationBarItem(selectedTab == 2, { selectedTab = 2 }, icon = { Icon(Icons.Rounded.Settings, "Settings") }, label = { Text("Settings") })
            }
        }
    ) { padding ->
        when (selectedTab) {
            0 -> OverviewScreen(Modifier.padding(padding), onSetup = { selectedTab = 1 })
            1 -> AppsScreen(Modifier.padding(padding))
            else -> SettingsScreen(Modifier.padding(padding))
        }
    }
}

@Composable
private fun OverviewScreen(modifier: Modifier = Modifier, onSetup: () -> Unit) {
    val context = LocalContext.current
    var usageGranted by remember { mutableStateOf(UsageAccess.isGranted(context)) }
    val protectedCount = remember {
        context.getSharedPreferences(PREFS, 0).getStringSet(PROTECTED_APPS, emptySet())?.size ?: 0
    }
    Column(
        modifier = modifier.fillMaxSize().background(Ink).padding(horizontal = 22.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text("N APP LOCK", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp)
                Text("YOUR PRIVACY, IN YOUR CONTROL", color = Muted, fontSize = 10.sp, letterSpacing = 1.4.sp)
            }
            Box(Modifier.size(44.dp).background(Panel, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = Mint)
            }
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
            MetricCard(if (usageGranted) "Granted" else "Required", "Usage access", Icons.Rounded.Fingerprint, Modifier.weight(1f))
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
private fun AppsScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var apps by remember { mutableStateOf<List<InstalledApp>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var search by remember { mutableStateOf("") }
    var selected by remember {
        mutableStateOf(context.getSharedPreferences(PREFS, 0).getStringSet(PROTECTED_APPS, emptySet())?.toSet() ?: emptySet())
    }
    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.IO) {
            InstalledAppRepository(context.packageManager).loadLaunchableApps(context.packageName)
        }
        loading = false
    }
    Column(modifier.fillMaxSize().background(Ink).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Choose protected apps", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
        Text("Choose the apps you want N APP LOCK to protect. Your selection is saved on this device.", color = Muted, fontSize = 13.sp)
        OutlinedTextField(value = search, onValueChange = { search = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Search apps") })
        Text("${selected.size} selected", color = Mint, fontWeight = FontWeight.SemiBold)
        when {
            loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            apps.isEmpty() -> Text("No launchable apps were found on this device.", color = Muted)
            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(apps.filter { it.label.contains(search, ignoreCase = true) }) { app ->
                    val checked = app.packageName in selected
                    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(16.dp)) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(app.label, color = Color.White, fontWeight = FontWeight.SemiBold)
                                Text(app.packageName, color = Muted, fontSize = 10.sp)
                            }
                            Switch(checked = checked, onCheckedChange = { enabled ->
                                selected = if (enabled) selected + app.packageName else selected - app.packageName
                                context.getSharedPreferences(PREFS, 0).edit().putStringSet(PROTECTED_APPS, selected.toSet()).apply()
                            })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(UsageAccess.isGranted(context)) }
    Column(modifier.fillMaxSize().background(Ink).padding(22.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Settings", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Bold)
        Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Usage access", color = Color.White, fontWeight = FontWeight.Bold)
                Text(if (granted) "Permission granted" else "Permission not granted", color = if (granted) Mint else Muted)
                Button(onClick = {
                    context.startActivity(UsageAccess.settingsIntent())
                    granted = UsageAccess.isGranted(context)
                }) { Text("Open Android permission settings") }
                Text("Return here after enabling access. Android may restrict background app monitoring; this permission alone does not create a working app lock.", color = Muted, fontSize = 12.sp)
            }
        }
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
