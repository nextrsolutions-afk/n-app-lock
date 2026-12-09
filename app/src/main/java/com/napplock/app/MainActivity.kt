package com.napplock.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Ink = Color(0xFF0B1020)
private val Panel = Color(0xFF151D31)
private val Accent = Color(0xFF8B7CFF)
private val Mint = Color(0xFF63E6BE)
private val Muted = Color(0xFF9AA6C2)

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
            0 -> OverviewScreen(Modifier.padding(padding))
            1 -> PlaceholderScreen("Your apps", "Choose the apps you want to protect.")
            else -> PlaceholderScreen("Security settings", "Authentication, lock behavior and privacy controls.")
        }
    }
}

@Composable
private fun OverviewScreen(modifier: Modifier = Modifier) {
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
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(8.dp).background(Mint, CircleShape))
                    Text("PRIVACY OVERVIEW", color = Muted, fontSize = 11.sp, letterSpacing = 1.3.sp, fontWeight = FontWeight.Bold)
                }
                Text("Your digital space.\nYour rules.", color = Color.White, fontSize = 29.sp, lineHeight = 35.sp, fontWeight = FontWeight.Bold)
                Text("Set up your protection to keep selected apps private.", color = Muted, fontSize = 14.sp, lineHeight = 21.sp)
                Button(onClick = { }, Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp), colors = ButtonDefaults.buttonColors(containerColor = Accent)) {
                    Icon(Icons.Rounded.Security, contentDescription = null)
                    Spacer(Modifier.size(9.dp))
                    Text("Set up protection", fontWeight = FontWeight.Bold)
                }
            }
        }
        Text("SECURITY AT A GLANCE", color = Muted, fontSize = 11.sp, letterSpacing = 1.4.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MetricCard("0", "Apps protected", Icons.Rounded.Apps, Modifier.weight(1f))
            MetricCard("Setup", "Authentication", Icons.Rounded.Fingerprint, Modifier.weight(1f))
        }
        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF17283A)), shape = RoundedCornerShape(20.dp)) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Rounded.Security, contentDescription = null, tint = Mint, modifier = Modifier.size(25.dp))
                Column {
                    Text("Built around your privacy", color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text("Your lock settings are designed to stay on this device.", color = Muted, fontSize = 12.sp)
                }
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

@Composable
private fun PlaceholderScreen(title: String, description: String) {
    Surface(Modifier.fillMaxSize(), color = Ink) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.Center) {
            Text(title, color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(description, color = Muted)
            Spacer(Modifier.height(16.dp))
            Text("This section is being implemented.", color = Accent, fontSize = 13.sp)
        }
    }
}
