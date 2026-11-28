package com.kaisen.jarvis

import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

private val Ink = Color(0xFF080A0F)
private val Panel = Color(0xFF121722)
private val Panel2 = Color(0xFF1A2230)
private val Accent = Color(0xFF91A7FF)
private val Muted = Color(0xFF9AA4B5)
private val Good = Color(0xFF78D6B0)

data class JarvisProject(val id: String, val name: String, val type: String, val updated: Long)

private class ProjectStore(context: Context) {
    private val prefs = context.getSharedPreferences("jarvis_workspace", Context.MODE_PRIVATE)
    fun load(): List<JarvisProject> {
        val raw = prefs.getString("projects", "[]") ?: "[]"
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).map { i ->
                val item = array.getJSONObject(i)
                JarvisProject(item.getString("id"), item.getString("name"), item.getString("type"), item.getLong("updated"))
            }
        }.getOrDefault(emptyList())
    }
    fun save(projects: List<JarvisProject>) {
        val array = JSONArray()
        projects.forEach { p ->
            array.put(JSONObject().put("id", p.id).put("name", p.name).put("type", p.type).put("updated", p.updated))
        }
        prefs.edit().putString("projects", array.toString()).apply()
    }
    fun loadScratchpad() = prefs.getString("scratchpad", "") ?: ""
    fun saveScratchpad(value: String) { prefs.edit().putString("scratchpad", value).apply() }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = ProjectStore(this)
        setContent { JarvisApp(store) }
    }
}

@Composable
private fun JarvisApp(store: ProjectStore) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var projects by remember { mutableStateOf(store.load()) }
    var showCreate by remember { mutableStateOf(false) }
    var activeProject by remember { mutableStateOf<JarvisProject?>(null) }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = Accent, background = Ink, surface = Panel,
        onPrimary = Ink, onBackground = Color.White, onSurface = Color.White
    )) {
        Surface(Modifier.fillMaxSize(), color = Ink) {
            Scaffold(
                containerColor = Ink,
                bottomBar = {
                    NavigationBar(containerColor = Panel, contentColor = Muted) {
                        val items = listOf(
                            "Home" to Icons.Default.Dashboard,
                            "Assistant" to Icons.Default.Chat,
                            "Design" to Icons.Default.AutoAwesome,
                            "Code" to Icons.Default.Code,
                            "Plugins" to Icons.Default.Extension,
                            "Vision" to Icons.Default.Visibility,
                            "Control" to Icons.Default.TouchApp,
                            "Settings" to Icons.Default.Settings
                        )
                        items.forEachIndexed { index, item ->
                            NavigationBarItem(
                                selected = selectedTab == index,
                                onClick = { selectedTab = index },
                                icon = { Icon(item.second, contentDescription = item.first) },
                                label = { Text(item.first, fontSize = 10.sp) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = Accent, selectedTextColor = Accent,
                                    indicatorColor = Accent.copy(alpha = 0.12f),
                                    unselectedIconColor = Muted, unselectedTextColor = Muted
                                )
                            )
                        }
                    }
                }
            ) { padding ->
                when (selectedTab) {
                    0 -> JarvisDashboard(
                        projects = projects,
                        onNavigate = { selectedTab = it },
                        onCreateProject = { showCreate = true },
                        onOpenProject = { project ->
                            activeProject = project
                            selectedTab = if (project.type == "Design") 2 else 3
                        }
                    )
                    1 -> AssistantScreen(Modifier.padding(padding))
                    2 -> VisualDesignScreen(Modifier.padding(padding), activeProject?.id, activeProject?.name)
                    3 -> CodeScreen(Modifier.padding(padding), activeProject?.id, activeProject?.name)
                    4 -> PluginsScreen(Modifier.padding(padding))
                    5 -> VisionScreen(Modifier.padding(padding))
                    6 -> ScreenControlScreen(Modifier.padding(padding))
                    else -> SettingsScreen(Modifier.padding(padding))
                }
            }
            if (showCreate) {
                CreateProjectDialog(
                    onDismiss = { showCreate = false },
                    onCreate = { name, type ->
                        val next = listOf(JarvisProject(UUID.randomUUID().toString(), name.trim(), type, System.currentTimeMillis())) + projects
                        projects = next
                        store.save(next)
                        showCreate = false
                    }
                )
            }
        }
    }
}

@Composable
private fun PageHeader(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(title, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text(subtitle, color = Muted, fontSize = 13.sp)
    }
}

@Composable
private fun HomeScreen(projects: List<JarvisProject>, modifier: Modifier, onCreate: () -> Unit, onOpenProject: (JarvisProject) -> Unit) {
    LazyColumn(modifier.fillMaxSize().padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            Spacer(Modifier.height(18.dp))
            PageHeader("JARVIS", "Your workspace. Your agent.")
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(46.dp).background(Accent.copy(alpha = .14f), CircleShape), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.AutoAwesome, null, tint = Accent, modifier = Modifier.size(25.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("Build something new", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                            Text("Create a local project workspace", color = Muted, fontSize = 12.sp)
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    Button(onClick = onCreate, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(13.dp)) {
                        Icon(Icons.Default.Add, null)
                        Spacer(Modifier.width(7.dp))
                        Text("New project")
                    }
                }
            }
        }
        item { SectionLabel("YOUR WORKSPACES") }
        if (projects.isEmpty()) {
            item {
                InfoCard("No projects yet", "Create a project to start organizing your work. Projects are stored on this device.")
            }
        } else {
            items(projects, key = { it.id }) { project ->
                Row(
                    Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(15.dp)).clickable { onOpenProject(project) }.padding(15.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(if (project.type == "Design") Icons.Default.Palette else Icons.Default.Code, null, tint = Accent)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(project.name, color = Color.White, fontWeight = FontWeight.SemiBold)
                        Text("${project.type} • ${formatDate(project.updated)}", color = Muted, fontSize = 11.sp)
                    }
                    Icon(Icons.Default.ChevronRight, null, tint = Muted)
                }
            }
        }
        item { SectionLabel("PLATFORM MODULES") }
        item { ModuleRow("AI Coding Agent", "Agent runtime not connected yet", Icons.Default.Code) }
        item { ModuleRow("Design Studio", "Design brief workspace", Icons.Default.AutoAwesome) }
        item { ModuleRow("Plugin Center", "Compatibility and permission framework", Icons.Default.Extension) }
        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun CreateProjectDialog(onDismiss: () -> Unit, onCreate: (String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("Code") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create project") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Project name") }, singleLine = true)
                Text("Project type", color = Muted, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Code", "Design").forEach { option ->
                        FilterChip(selected = type == option, onClick = { type = option }, label = { Text(option) })
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { if (name.isNotBlank()) onCreate(name, type) }, enabled = name.isNotBlank()) { Text("Create") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        containerColor = Panel
    )
}

@Composable
private fun DesignScreen(modifier: Modifier = Modifier, projectKey: String? = null, projectName: String? = null) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember(context, projectKey) { context.getSharedPreferences("jarvis_designs_" + (projectKey ?: "default"), Context.MODE_PRIVATE) }
    var drafts by remember(prefs) {
        mutableStateOf(runCatching {
            val array = JSONArray(prefs.getString("drafts", "[]") ?: "[]")
            (0 until array.length()).map { array.getJSONObject(it) }
        }.getOrDefault(emptyList()))
    }
    var selectedId by remember(projectKey) { mutableStateOf<String?>(null) }
    var title by remember(projectKey) { mutableStateOf("") }
    var brief by remember(projectKey) { mutableStateOf("") }
    var saved by remember(projectKey) { mutableStateOf(false) }
    fun persist(next: List<JSONObject>) {
        val array = JSONArray()
        next.forEach { array.put(it) }
        prefs.edit().putString("drafts", array.toString()).apply()
        drafts = next
    }
    Column(modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PageHeader("Design Studio", projectName?.let { "Project: $it" } ?: "Create and manage persistent design briefs")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                selectedId = null
                title = ""
                brief = ""
                saved = false
            }, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.Add, null); Spacer(Modifier.width(5.dp)); Text("New brief")
            }
            Button(onClick = {
                val id = selectedId ?: UUID.randomUUID().toString()
                val item = JSONObject().put("id", id).put("title", title.trim())
                    .put("brief", brief.trim()).put("updated", System.currentTimeMillis())
                persist(drafts.filterNot { it.optString("id") == id } + item)
                selectedId = id
                saved = true
            }, enabled = title.isNotBlank() && brief.isNotBlank(), modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.Save, null); Spacer(Modifier.width(5.dp)); Text("Save")
            }
        }
        OutlinedTextField(value = title, onValueChange = { title = it; saved = false },
            modifier = Modifier.fillMaxWidth(), label = { Text("Design name") }, singleLine = true)
        OutlinedTextField(value = brief, onValueChange = { brief = it; saved = false },
            modifier = Modifier.weight(1f).fillMaxWidth(),
            label = { Text("Describe layout, colors, assets and components") }, minLines = 4)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (saved) "Saved on this device" else "Draft changes are not saved yet",
                color = if (saved) Good else Muted, fontSize = 11.sp)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = {
                val id = selectedId ?: return@TextButton
                persist(drafts.filterNot { it.optString("id") == id })
                selectedId = null
                title = ""
                brief = ""
                saved = false
            }, enabled = selectedId != null) {
                Icon(Icons.Default.DeleteOutline, null); Text("Delete")
            }
        }
        SectionLabel("SAVED DESIGN BRIEFS (${drafts.size})")
        if (drafts.isEmpty()) {
            InfoCard("No saved briefs", "Your saved design briefs will appear here.")
        } else {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 150.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(drafts.sortedByDescending { it.optLong("updated") }, key = { it.optString("id") }) { item ->
                    Row(
                        Modifier.fillMaxWidth()
                            .background(if (item.optString("id") == selectedId) Accent.copy(alpha = .13f) else Panel, RoundedCornerShape(10.dp))
                            .clickable {
                                selectedId = item.optString("id")
                                title = item.optString("title")
                                brief = item.optString("brief")
                                saved = true
                            }.padding(11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Description, null, tint = Accent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(item.optString("title"), color = Color.White, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        Icon(Icons.Default.ChevronRight, null, tint = Muted)
                    }
                }
            }
        }
    }
}
@Composable
private fun CodeScreen(modifier: Modifier = Modifier, projectKey: String? = null, projectName: String? = null) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember(context, projectKey) { context.getSharedPreferences("jarvis_code_files_" + (projectKey ?: "default"), Context.MODE_PRIVATE) }
    data class CodeFile(val id: String, val name: String, val content: String, val updated: Long)
    fun readFiles(): List<CodeFile> = runCatching {
        val array = JSONArray(prefs.getString("files", "[]") ?: "[]")
        (0 until array.length()).map { i ->
            val item = array.getJSONObject(i)
            CodeFile(item.getString("id"), item.getString("name"), item.optString("content"), item.optLong("updated"))
        }
    }.getOrDefault(emptyList())
    var files by remember(prefs) { mutableStateOf(readFiles()) }
    var folderUriString by remember(prefs) { mutableStateOf(prefs.getString("folder_uri", null)) }
    var externalFiles by remember(prefs, folderUriString) { mutableStateOf(folderUriString?.let { runCatching { WorkspaceStorage.list(context, Uri.parse(it)) }.getOrDefault(emptyList()) } ?: emptyList()) }
    var workspaceMessage by remember(projectKey) { mutableStateOf("No external folder connected") }
    val folderPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
                prefs.edit().putString("folder_uri", uri.toString()).apply()
                folderUriString = uri.toString()
                externalFiles = WorkspaceStorage.list(context, uri)
                workspaceMessage = "Connected: ${externalFiles.size} items"
            }.onFailure { workspaceMessage = it.message ?: "Could not connect folder" }
        }
    }
    var selectedId by remember(prefs) { mutableStateOf(files.firstOrNull()?.id) }
    var fileName by remember(prefs) { mutableStateOf(files.firstOrNull()?.name ?: "main.kt") }
    var fileContent by remember(prefs) { mutableStateOf(files.firstOrNull()?.content ?: "") }
    var dirty by remember(prefs) { mutableStateOf(false) }
    var showNewFile by remember(prefs) { mutableStateOf(false) }
    var newName by remember(prefs) { mutableStateOf("") }
    var showTemplates by remember(prefs) { mutableStateOf(false) }
    fun persist(next: List<CodeFile>) {
        val array = JSONArray()
        next.forEach { item ->
            array.put(JSONObject().put("id", item.id).put("name", item.name)
                .put("content", item.content).put("updated", item.updated))
        }
        prefs.edit().putString("files", array.toString()).apply()
        files = next
    }
    Column(modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PageHeader("Code Workspace", projectName?.let { "Project: $it • Edit local or connected files" } ?: "Edit local drafts or files in a folder you choose")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { folderPicker.launch(null) }, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.FolderOpen, null); Spacer(Modifier.width(5.dp)); Text("Choose folder")
            }
            OutlinedButton(onClick = {
                folderUriString?.let { uri ->
                    externalFiles = runCatching { WorkspaceStorage.list(context, Uri.parse(uri)) }.getOrDefault(emptyList())
                }
            }, enabled = folderUriString != null) {
                Icon(Icons.Default.Refresh, null)
            }
        }
        Text(workspaceMessage, color = Muted, fontSize = 10.sp)
        if (externalFiles.isNotEmpty()) {
            SectionLabel("FILES IN CONNECTED FOLDER")
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 120.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(externalFiles.filter { !it.isDirectory }, key = { it.uri.toString() }) { document ->
                    Row(
                        Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(8.dp))
                            .clickable {
                                runCatching { WorkspaceStorage.read(context, document.uri) }
                                    .onSuccess { content ->
                                        selectedId = null
                                        fileName = document.relativePath
                                        fileContent = content
                                        dirty = false
                                        workspaceMessage = "Opened ${document.name}"
                                    }
                                    .onFailure { workspaceMessage = it.message ?: "Could not open file" }
                            }.padding(9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.InsertDriveFile, null, tint = Accent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(document.relativePath, color = Color.White, fontSize = 11.sp)
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { showNewFile = true }, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.Add, null); Spacer(Modifier.width(5.dp)); Text("New file")
            }
            Button(onClick = {
                val id = selectedId ?: UUID.randomUUID().toString()
                val next = files.filterNot { it.id == id } + CodeFile(id, fileName.trim(), fileContent, System.currentTimeMillis())
                persist(next)
                selectedId = id
                dirty = false
                folderUriString?.let { uri ->
                    runCatching {
                        WorkspaceStorage.write(context, Uri.parse(uri), fileName.trim(), fileContent)
                        externalFiles = WorkspaceStorage.list(context, Uri.parse(uri))
                        workspaceMessage = "Saved ${fileName.trim()} to connected folder"
                    }.onFailure { workspaceMessage = it.message ?: "External save failed" }
                }
            }, enabled = WorkspacePath.isSafeRelativePath(fileName.trim()), modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.Save, null); Spacer(Modifier.width(5.dp)); Text("Save file")
            }
        }
        OutlinedButton(
            onClick = { showTemplates = true },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.AutoAwesome, null)
            Spacer(Modifier.width(7.dp))
            Text("Create from code template")
        }
        if (files.isNotEmpty()) {
            SectionLabel("PROJECT FILES")
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 112.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                items(files, key = { it.id }) { file ->
                    Row(
                        Modifier.fillMaxWidth()
                            .background(if (file.id == selectedId) Accent.copy(alpha = .13f) else Panel, RoundedCornerShape(9.dp))
                            .clickable {
                                val chosen = files.firstOrNull { it.id == file.id } ?: return@clickable
                                selectedId = chosen.id
                                fileName = chosen.name
                                fileContent = chosen.content
                                dirty = false
                            }.padding(horizontal = 11.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.InsertDriveFile, null, tint = Accent, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(file.name, color = Color.White, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        if (file.id == selectedId) Text("OPEN", color = Accent, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else {
            InfoCard("No files yet", "Create a file to start a local code workspace.")
        }
        OutlinedTextField(value = fileName, onValueChange = { fileName = it; dirty = true },
            modifier = Modifier.fillMaxWidth(), label = { Text("File path (example: app/src/Main.kt)") }, singleLine = true)
        Surface(Modifier.weight(1f).fillMaxWidth(), color = Panel, shape = RoundedCornerShape(14.dp)) {
            BasicTextField(
                value = fileContent,
                onValueChange = { fileContent = it; dirty = true },
                modifier = Modifier.fillMaxSize().padding(13.dp),
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = Color(0xFFE1E7F0), fontSize = 13.sp),
                decorationBox = { inner ->
                    Box {
                        if (fileContent.isEmpty()) Text("Write code or notes here…", color = Muted, fontSize = 13.sp)
                        inner()
                    }
                }
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (dirty) "Unsaved changes" else "Saved locally", color = if (dirty) Accent else Good, fontSize = 11.sp)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = {
                val id = selectedId ?: return@TextButton
                persist(files.filterNot { it.id == id })
                val next = files.firstOrNull()
                selectedId = next?.id
                fileName = next?.name ?: "main.kt"
                fileContent = next?.content ?: ""
                dirty = false
            }, enabled = selectedId != null) {
                Icon(Icons.Default.DeleteOutline, null); Text("Delete")
            }
        }
    }
    if (showNewFile) {
        AlertDialog(
            onDismissRequest = { showNewFile = false },
            title = { Text("Create code file") },
            text = { OutlinedTextField(value = newName, onValueChange = { newName = it }, label = { Text("Relative file path (e.g. src/Main.kt)") }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    if (WorkspacePath.isSafeRelativePath(newName.trim())) {
                        val file = CodeFile(UUID.randomUUID().toString(), newName.trim(), "", System.currentTimeMillis())
                        persist(files + file)
                        selectedId = file.id
                        fileName = file.name
                        fileContent = ""
                        dirty = false
                        newName = ""
                        showNewFile = false
                    }
                }, enabled = WorkspacePath.isSafeRelativePath(newName.trim())) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showNewFile = false }) { Text("Cancel") } },
            containerColor = Panel
        )
    }
    if (showTemplates) {
        val templates = listOf(
            "Kotlin starter" to """fun main() {
    println("Hello from JARVIS!")
}
""",
            "Python starter" to """def main():
    print("Hello from JARVIS!")

if __name__ == "__main__":
    main()
""",
            "HTML page" to """<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <title>New page</title>
</head>
<body>
  <h1>Hello from JARVIS</h1>
</body>
</html>
""",
            "README" to """# Project

## Overview
Describe your project here.

## Setup
Add setup instructions.
"""
        )
        AlertDialog(
            onDismissRequest = { showTemplates = false },
            title = { Text("Start from a template") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    templates.forEach { template ->
                        TextButton(
                            onClick = {
                                val extension = when (template.first) {
                                    "Kotlin starter" -> "Main.kt"
                                    "Python starter" -> "main.py"
                                    "HTML page" -> "index.html"
                                    else -> "README.md"
                                }
                                val file = CodeFile(UUID.randomUUID().toString(), extension, template.second, System.currentTimeMillis())
                                persist(files + file)
                                selectedId = file.id
                                fileName = file.name
                                fileContent = file.content
                                dirty = false
                                showTemplates = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(template.first)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showTemplates = false }) { Text("Close") } },
            containerColor = Panel
        )
    }

}
@Composable
private fun PluginsScreen(modifier: Modifier = Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("jarvis_plugin_registry", Context.MODE_PRIVATE) }
    var manifests by remember {
        mutableStateOf(runCatching {
            val array = JSONArray(prefs.getString("manifests", "[]") ?: "[]")
            (0 until array.length()).map { array.getJSONObject(it) }
        }.getOrDefault(emptyList()))
    }
    var status by remember { mutableStateOf("No plugin manifest imported.") }
    var importError by remember { mutableStateOf<String?>(null) }
    fun loadGranted(pluginId: String): Set<String> = runCatching {
        val array = JSONArray(prefs.getString("grants_" + pluginId, "[]") ?: "[]")
        (0 until array.length()).map { array.getString(it) }.toSet()
    }.getOrDefault(emptySet())

    fun saveGranted(pluginId: String, granted: Set<String>) {
        val array = JSONArray()
        granted.sorted().forEach { array.put(it) }
        prefs.edit().putString("grants_" + pluginId, array.toString()).apply()
    }

    val importManifest = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val result = runCatching {
                val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("Could not read the selected file")
                require(raw.length <= 128_000) { "Manifest exceeds the 128 KB limit" }
                val json = JSONObject(raw)
                val id = json.optString("id").trim()
                val name = json.optString("name").trim()
                val version = json.optString("version").trim()
                val apiVersion = json.optString("apiVersion").trim()
                require(id.matches(Regex("[a-zA-Z0-9][a-zA-Z0-9._-]{1,79}"))) { "Invalid plugin id" }
                require(name.isNotBlank() && name.length <= 80) { "Plugin name is required (max 80 characters)" }
                require(version.isNotBlank() && apiVersion.isNotBlank()) { "Version and apiVersion are required" }
                val permissions = json.optJSONArray("permissions") ?: JSONArray()
                require(permissions.length() <= 30) { "Too many requested permissions" }
                val allowed = setOf("project.read", "project.write", "project.delete", "terminal.execute", "network.request", "content.publish", "design.read", "design.write")
                val requested = (0 until permissions.length()).map { permissions.getString(it) }
                require(requested.all { it in allowed }) { "Manifest contains an unknown permission" }
                json.put("importedAt", System.currentTimeMillis())
                val next = manifests.filterNot { it.optString("id") == id } + json
                val array = JSONArray()
                next.forEach { array.put(it) }
                prefs.edit().putString("manifests", array.toString()).apply()
                manifests = next
                "Imported metadata for $name. It is not executable or enabled."
            }
            result.onSuccess { status = it; importError = null }
                .onFailure { importError = it.message ?: "Invalid plugin manifest" }
        }
    }
    LazyColumn(modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
        item { PageHeader("Plugin Center", "Discover, install and manage integrations") }
        item { PluginMarketplacePanel() }
        item { WebPluginDirectoryPanel() }
        item { SkillCenterPanel() }
        item { ApiPluginManagerPanel() }
        item { McpServerManagerPanel() }
        item { InfoCard("Permission-controlled registry", "You can approve or revoke requested permissions per plugin. These approvals are recorded locally but do not execute code or activate integrations. Only reviewed built-in adapters can later use an approved permission.") }
        item {
            Button(onClick = { importManifest.launch(arrayOf("application/json", "text/json", "text/plain")) }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.FileOpen, null)
                Spacer(Modifier.width(8.dp))
                Text("Import plugin manifest")
            }
            Text(status, color = Good, fontSize = 11.sp, modifier = Modifier.padding(top = 7.dp))
            importError?.let { Text(it, color = Color(0xFFFF8B8B), fontSize = 11.sp, modifier = Modifier.padding(top = 5.dp)) }
        }
        item { SectionLabel("IMPORTED MANIFESTS (${manifests.size})") }
        if (manifests.isEmpty()) {
            item { InfoCard("No plugins imported", "Choose a compatible JSON manifest to inspect its metadata.") }
        } else {
            items(manifests, key = { it.optString("id") }) { plugin ->
                Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(16.dp)) {
                    Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(plugin.optString("name"), color = Color.White, fontWeight = FontWeight.SemiBold)
                                Text(plugin.optString("id"), color = Muted, fontSize = 10.sp)
                            }
                            Text("METADATA ONLY", color = Accent, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        }
                        Text("Version ${plugin.optString("version")} • API ${plugin.optString("apiVersion")}", color = Muted, fontSize = 11.sp)
                        val requested = plugin.optJSONArray("permissions") ?: JSONArray()
                        val pluginId = plugin.optString("id")
                        var granted by remember(pluginId) { mutableStateOf(loadGranted(pluginId)) }
                        Text("Permission approvals (local only)", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        if (requested.length() == 0) {
                            Text("This plugin requests no permissions.", color = Muted, fontSize = 11.sp)
                        } else {
                            (0 until requested.length()).forEach { permissionIndex ->
                                val permission = requested.optString(permissionIndex)
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(permission, color = Muted, fontSize = 11.sp)
                                        Text(if (permission in granted) "Approved locally" else "Not approved",
                                            color = if (permission in granted) Good else Muted, fontSize = 9.sp)
                                    }
                                    Switch(
                                        checked = permission in granted,
                                        onCheckedChange = { enabled ->
                                            val next = if (enabled) granted + permission else granted - permission
                                            granted = next
                                            saveGranted(pluginId, next)
                                            status = if (enabled) "Permission approved locally: $permission" else "Permission revoked: $permission"
                                        }
                                    )
                                }
                            }
                        }
                        Text("Approvals do not run plugin code or authorize external actions in this build.",
                            color = Muted, fontSize = 10.sp, lineHeight = 14.sp)
                        TextButton(onClick = {
                            val next = manifests.filterNot { it.optString("id") == pluginId }
                            val array = JSONArray()
                            next.forEach { array.put(it) }
                            prefs.edit().remove("grants_" + pluginId).putString("manifests", array.toString()).apply()
                            manifests = next
                            status = "Manifest and its local permission approvals removed."
                        }) {
                            Icon(Icons.Default.DeleteOutline, null)
                            Text("Remove manifest")
                        }
                    }
                }
            }
        }
    }
}
@Composable
private fun SettingsScreen(modifier: Modifier = Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val learning = remember(context) { LearningStore(context) }
    var learningEnabled by remember { mutableStateOf(learning.isEnabled()) }
    var entries by remember { mutableStateOf(learning.load()) }
    var noteTitle by remember { mutableStateOf("") }
    var noteDetail by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }

    LazyColumn(modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
        item { PageHeader("Settings", "Privacy, learning and application details") }
        item { InfoCard("Creator", "Created by Kaisen. JARVIS is an independent project and is not affiliated with Anthropic or OpenAI.") }
        item { InfoCard("Privacy", "Workspace files are accessed only in folders you select. Current project data and learning notes are stored locally on this device.") }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Approved learning notes", color = Color.White, fontWeight = FontWeight.SemiBold)
                            Text("Optional local memory for reusable project preferences and corrections", color = Muted, fontSize = 11.sp)
                        }
                        Switch(checked = learningEnabled, onCheckedChange = { enabled ->
                            learning.setEnabled(enabled)
                            learningEnabled = enabled
                            entries = learning.load()
                            status = if (enabled) "Learning notes enabled" else "Learning notes disabled and cleared"
                        })
                    }
                    Text("JARVIS does not automatically read or train on your chats. Add only non-sensitive notes you choose to keep. This is local memory, not model retraining.", color = Muted, fontSize = 11.sp, lineHeight = 16.sp)
                    if (learningEnabled) {
                        OutlinedTextField(
                            value = noteTitle, onValueChange = { noteTitle = it },
                            modifier = Modifier.fillMaxWidth(), label = { Text("Note title") }, singleLine = true
                        )
                        OutlinedTextField(
                            value = noteDetail, onValueChange = { noteDetail = it },
                            modifier = Modifier.fillMaxWidth(), label = { Text("Reusable preference or correction") }, minLines = 3
                        )
                        Button(
                            onClick = {
                                if (learning.add(noteTitle, noteDetail)) {
                                    entries = learning.load()
                                    noteTitle = ""
                                    noteDetail = ""
                                    status = "Learning note saved on this device"
                                }
                            },
                            enabled = noteTitle.isNotBlank() && noteDetail.isNotBlank(),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Save approved note") }
                        Text("Saved notes (${entries.size})", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        entries.forEach { entry ->
                            Row(
                                Modifier.fillMaxWidth().background(Panel2, RoundedCornerShape(10.dp)).padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(entry.title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    Text(entry.detail, color = Muted, fontSize = 11.sp, lineHeight = 15.sp)
                                }
                                IconButton(onClick = {
                                    learning.delete(entry.id)
                                    entries = learning.load()
                                }) { Icon(Icons.Default.DeleteOutline, null, tint = Muted) }
                            }
                        }
                    }
                    if (status.isNotBlank()) Text(status, color = Good, fontSize = 11.sp)
                }
            }
        }
        item { VoiceStudioCard() }
        item { DeveloperStudioCard() }
        item { InfoCard("Developer mode", "Owner-only developer controls require secure account authentication and server-side authorization. They are not enabled in this build.") }
        item { InfoCard("Version", "JARVIS Android • 0.2.0-dev") }
        item { InfoCard("Legal notice", "A complete privacy policy, terms, license inventory and jurisdiction-specific legal review are required before public release.") }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
}

@Composable
private fun InfoCard(title: String, body: String) {
    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, color = Color.White, fontWeight = FontWeight.SemiBold)
            Text(body, color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
        }
    }
}

@Composable
private fun ModuleRow(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(15.dp)).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Accent, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, color = Color.White, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = Muted, fontSize = 11.sp)
        }
    }
}

private fun formatDate(timestamp: Long): String =
    SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(timestamp))
