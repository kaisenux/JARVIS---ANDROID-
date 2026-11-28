package com.kaisen.jarvis

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Ink = Color(0xFF080A0F)
private val Panel = Color(0xFF121722)
private val Accent = Color(0xFF91A7FF)
private val Muted = Color(0xFF9AA4B5)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { JarvisApp() }
    }
}

@Composable
private fun JarvisApp() {
    var selectedTab by remember { mutableIntStateOf(0) }
    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = Ink) {
            Scaffold(
                containerColor = Ink,
                bottomBar = {
                    NavigationBar(containerColor = Panel) {
                        val items = listOf(
                            "Home" to Icons.Default.Dashboard,
                            "Design" to Icons.Default.AutoAwesome,
                            "Code" to Icons.Default.Code,
                            "Plugins" to Icons.Default.Extension,
                            "Settings" to Icons.Default.Settings
                        )
                        items.forEachIndexed { index, item ->
                            NavigationBarItem(
                                selected = selectedTab == index,
                                onClick = { selectedTab = index },
                                icon = { Icon(item.second, contentDescription = item.first) },
                                label = { Text(item.first) }
                            )
                        }
                    }
                }
            ) { padding ->
                when (selectedTab) {
                    0 -> HomeScreen(Modifier.padding(padding))
                    1 -> FeatureScreen("Design Studio", "Create layouts, explore concepts, and organize visual projects.", Icons.Default.AutoAwesome, Modifier.padding(padding))
                    2 -> FeatureScreen("Code Workspace", "Your native coding workspace will live here.", Icons.Default.Code, Modifier.padding(padding))
                    3 -> FeatureScreen("Plugin Center", "Connect compatible extensions with clear permissions.", Icons.Default.Extension, Modifier.padding(padding))
                    else -> FeatureScreen("Settings", "Account, privacy, model providers, and app preferences.", Icons.Default.Settings, Modifier.padding(padding))
                }
            }
        }
    }
}

@Composable
private fun HomeScreen(modifier: Modifier = Modifier) {
    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            Spacer(Modifier.height(20.dp))
            Text("JARVIS", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Text("Your workspace. Your agent.", color = Muted, fontSize = 14.sp)
        }
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Panel),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(20.dp)) {
                    Box(
                        modifier = Modifier.size(54.dp).background(Accent.copy(alpha = 0.14f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.AutoAwesome, null, tint = Accent, modifier = Modifier.size(28.dp))
                    }
                    Spacer(Modifier.height(18.dp))
                    Text("What are we building?", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    Text("Start a project or open a workspace. Agent execution will be enabled after its secure runtime is implemented.", color = Muted, fontSize = 13.sp)
                    Spacer(Modifier.height(18.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().background(Accent, RoundedCornerShape(14.dp)).clickable { },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Default.Add, null, tint = Ink)
                        Text("  New project", color = Ink, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 13.dp))
                    }
                }
            }
        }
        item {
            Text("WORKSPACES", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
            Spacer(Modifier.height(8.dp))
            EmptyWorkspaceCard()
        }
        item {
            Text("CORE MODULES", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
        }
        item { ModuleRow("AI Coding Agent", "Planning, edits, tests and terminal tools", Icons.Default.Code) }
        item { ModuleRow("Design Studio", "Visual projects and reusable components", Icons.Default.AutoAwesome) }
        item { ModuleRow("Plugin Center", "Adapters for supported plugin formats", Icons.Default.Extension) }
        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun EmptyWorkspaceCard() {
    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp)) {
            Text("No projects yet", color = Color.White, fontWeight = FontWeight.SemiBold)
            Text("Your projects will appear here when project storage is added.", color = Muted, fontSize = 13.sp)
        }
    }
}

@Composable
private fun ModuleRow(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Row(
        modifier = Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(16.dp)).padding(15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = Accent, modifier = Modifier.size(23.dp))
        Column(Modifier.padding(start = 13.dp)) {
            Text(title, color = Color.White, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = Muted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun FeatureScreen(title: String, description: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().padding(22.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(72.dp).background(Accent.copy(alpha = 0.14f), CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Accent, modifier = Modifier.size(34.dp))
        }
        Spacer(Modifier.height(20.dp))
        Text(title, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(description, color = Muted, fontSize = 14.sp)
        Spacer(Modifier.height(18.dp))
        Text("Foundation screen — implementation pending", color = Accent, fontSize = 12.sp)
    }
}
