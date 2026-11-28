package com.kaisen.jarvis

import android.content.Context
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val DashBg = Color(0xFF050A13)
private val DashCard = Color(0xFF0D1726)
private val DashLine = Color(0xFF1B3550)
private val DashBlue = Color(0xFF27C8FF)
private val DashCyan = Color(0xFF7BE7FF)
private val DashText = Color(0xFFEAF7FF)
private val DashMuted = Color(0xFF8CA8BD)

@Composable
internal fun JarvisDashboard(
    projects: List<JarvisProject>,
    onNavigate: (Int) -> Unit,
    onCreateProject: () -> Unit,
    onOpenProject: (JarvisProject) -> Unit
) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("jarvis_dashboard", Context.MODE_PRIVATE) }
    var note by remember { mutableStateOf(prefs.getString("quick_note", "") ?: "") }
    val transition = rememberInfiniteTransition(label = "jarvisOrb")
    val pulse by transition.animateFloat(
        initialValue = 0.92f, targetValue = 1.06f,
        animationSpec = infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "orbPulse"
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(DashBg).padding(horizontal = 18.dp),
        contentPadding = PaddingValues(top = 18.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(17.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                JarvisMark(Modifier.size(42.dp))
                Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f)) {
                    Text("J.A.R.V.I.S", color = DashText, fontSize = 19.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                    Text("PERSONAL AI SYSTEM", color = DashMuted, fontSize = 9.sp, letterSpacing = 2.sp)
                }
                Surface(color = Color(0xFF0C302D), shape = RoundedCornerShape(30.dp)) {
                    Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(6.dp).background(Color(0xFF55E6B2), CircleShape))
                        Spacer(Modifier.width(6.dp))
                        Text("READY", color = Color(0xFF8AF2CE), fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    }
                }
            }
        }
        item {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("GOOD TO SEE YOU", color = DashMuted, fontSize = 10.sp, letterSpacing = 3.sp)
                Spacer(Modifier.height(2.dp))
                Text("What are we building?", color = DashText, fontSize = 23.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(3.dp))
                Text("Your workspace is ready.", color = DashMuted, fontSize = 12.sp)
                Spacer(Modifier.height(4.dp))
                Box(Modifier.fillMaxWidth().height(218.dp), contentAlignment = Alignment.Center) {
                    HologramVisual(Modifier.size(205.dp), pulse)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("J", color = Color.White, fontSize = 42.sp, fontWeight = FontWeight.Light)
                        Text("JARVIS CORE", color = DashCyan, fontSize = 8.sp, letterSpacing = 2.sp)
                    }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                StatusTile("WORKSPACES", projects.size.toString(), Icons.Default.Folder, Modifier.weight(1f))
                StatusTile("AI TOOLS", "CONNECTED", Icons.Default.Hub, Modifier.weight(1f))
                StatusTile("DEVICE", "ANDROID", Icons.Default.PhoneAndroid, Modifier.weight(1f))
            }
        }
        item {
            Text("QUICK ACCESS", color = DashMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickAction("Talk to JARVIS", "AI assistant", Icons.Default.Mic, Modifier.weight(1f)) { onNavigate(1) }
                QuickAction("Code Studio", "Build projects", Icons.Default.Terminal, Modifier.weight(1f)) { onNavigate(3) }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickAction("Design Lab", "Create interfaces", Icons.Default.AutoAwesome, Modifier.weight(1f)) { onNavigate(2) }
                QuickAction("Plugins", "Extend JARVIS", Icons.Default.Extension, Modifier.weight(1f)) { onNavigate(4) }
            }
            Spacer(Modifier.height(10.dp))
            QuickAction("Live Vision", "Camera + object recognition", Icons.Default.Visibility, Modifier.fillMaxWidth()) { onNavigate(5) }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("YOUR WORKSPACES", color = DashMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = onCreateProject) { Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp)); Text("NEW") }
            }
        }
        if (projects.isEmpty()) {
            item {
                Surface(color = DashCard, shape = RoundedCornerShape(16.dp), border = androidx.compose.foundation.BorderStroke(1.dp, DashLine)) {
                    Row(Modifier.fillMaxWidth().padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.FolderOpen, null, tint = DashBlue)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("No workspaces yet", color = DashText, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text("Create a code or design project to begin.", color = DashMuted, fontSize = 11.sp)
                        }
                    }
                }
            }
        } else {
            items(projects.take(5), key = { it.id }) { project ->
                Surface(
                    color = DashCard, shape = RoundedCornerShape(14.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, DashLine),
                    modifier = Modifier.fillMaxWidth().clickable { onOpenProject(project) }
                ) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (project.type == "Design") Icons.Default.Palette else Icons.Default.Code, null, tint = DashBlue)
                        Spacer(Modifier.width(11.dp))
                        Column(Modifier.weight(1f)) {
                            Text(project.name, color = DashText, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text(project.type, color = DashMuted, fontSize = 10.sp)
                        }
                        Icon(Icons.Default.ChevronRight, null, tint = DashMuted)
                    }
                }
            }
        }
        item {
            Text("QUICK NOTE", color = DashMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
            Surface(color = DashCard, shape = RoundedCornerShape(16.dp), border = androidx.compose.foundation.BorderStroke(1.dp, DashLine)) {
                Column(Modifier.padding(14.dp)) {
                    OutlinedTextField(
                        value = note, onValueChange = { note = it; prefs.edit().putString("quick_note", it).apply() },
                        modifier = Modifier.fillMaxWidth(), placeholder = { Text("Save an idea or reminder on this device…", color = DashMuted) },
                        minLines = 2, maxLines = 4,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = DashText, unfocusedTextColor = DashText,
                            focusedBorderColor = DashBlue, unfocusedBorderColor = DashLine,
                            cursorColor = DashBlue
                        )
                    )
                    Text("Stored locally on this phone", color = DashMuted, fontSize = 9.sp)
                }
            }
        }
        item {
            Text("CREATED BY KAISEN  •  JARVIS ANDROID", color = Color(0xFF49657A), fontSize = 9.sp, letterSpacing = 1.sp, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
        }
    }
}

@Composable
private fun HologramVisual(modifier: Modifier, pulse: Float) {
    Canvas(modifier) {
        val cx = center.x
        val cy = center.y
        val scale = size.minDimension / 205f * pulse
        val cyan = DashBlue.copy(alpha = .9f)
        val glow = DashCyan.copy(alpha = .20f)
        drawCircle(Brush.radialGradient(listOf(glow, Color.Transparent), Offset(cx, cy), 100f * scale), 100f * scale, Offset(cx, cy))
        for (i in 0..3) {
            drawCircle(DashBlue.copy(alpha = .22f - i * .035f), (76f + i * 7f) * scale, Offset(cx, cy + 8f * scale), style = Stroke(width = 1.dp.toPx()))
        }
        drawOval(cyan, topLeft = Offset(cx - 35f * scale, cy - 76f * scale), size = androidx.compose.ui.geometry.Size(70f * scale, 86f * scale), style = Stroke(width = 2.dp.toPx()))
        drawOval(DashCyan.copy(alpha = .22f), topLeft = Offset(cx - 29f * scale, cy - 69f * scale), size = androidx.compose.ui.geometry.Size(58f * scale, 73f * scale), style = Stroke(width = 1.dp.toPx()))
        drawLine(DashCyan, Offset(cx - 13f * scale, cy - 26f * scale), Offset(cx - 4f * scale, cy - 26f * scale), 2.dp.toPx())
        drawLine(DashCyan, Offset(cx + 4f * scale, cy - 26f * scale), Offset(cx + 13f * scale, cy - 26f * scale), 2.dp.toPx())
        drawLine(DashCyan.copy(alpha = .75f), Offset(cx - 8f * scale, cy - 5f * scale), Offset(cx + 8f * scale, cy - 5f * scale), 1.5.dp.toPx())
        drawLine(DashBlue, Offset(cx - 14f * scale, cy + 10f * scale), Offset(cx - 14f * scale, cy + 29f * scale), 3.dp.toPx())
        drawLine(DashBlue, Offset(cx + 14f * scale, cy + 10f * scale), Offset(cx + 14f * scale, cy + 29f * scale), 3.dp.toPx())
        drawArc(cyan, 205f, 130f, false, topLeft = Offset(cx - 82f * scale, cy + 3f * scale), size = androidx.compose.ui.geometry.Size(164f * scale, 109f * scale), style = Stroke(width = 3.dp.toPx()))
        drawArc(DashCyan.copy(alpha = .45f), 210f, 120f, false, topLeft = Offset(cx - 65f * scale, cy + 15f * scale), size = androidx.compose.ui.geometry.Size(130f * scale, 87f * scale), style = Stroke(width = 1.dp.toPx()))
        for (i in -4..4) {
            val y = cy + i * 8f * scale
            drawLine(DashCyan.copy(alpha = .13f), Offset(cx - 31f * scale, y), Offset(cx + 31f * scale, y), 1.dp.toPx())
        }
        for (i in 0..23) {
            val angle = Math.toRadians(i * 15.0)
            val radius = (87f + (i % 3) * 5f) * scale
            drawCircle(DashCyan.copy(alpha = .5f), (1f + (i % 2)) * scale, Offset(cx + kotlin.math.cos(angle).toFloat() * radius, cy + kotlin.math.sin(angle).toFloat() * radius))
        }
    }
}

@Composable
private fun OrbVisual(modifier: Modifier, pulse: Float) {
    Canvas(modifier) {
        val c = center
        val base = size.minDimension * 0.39f * pulse
        drawCircle(Brush.radialGradient(listOf(DashBlue.copy(alpha = .22f), Color.Transparent), c, base * 1.65f), base * 1.65f, c)
        for (i in 0..4) {
            val radius = base * (0.56f + i * 0.19f)
            drawCircle(DashBlue.copy(alpha = 0.65f - i * 0.1f), radius, c, style = Stroke(width = if (i == 0) 2.4.dp.toPx() else 1.dp.toPx()))
        }
        drawCircle(Brush.radialGradient(listOf(Color(0xFFB8F6FF), DashBlue, Color(0xFF07558C)), c, base * .58f), base * .48f, c)
        drawCircle(Color.White.copy(alpha = .9f), base * .075f, c)
        for (i in 0..11) {
            val angle = Math.toRadians(i * 30.0)
            val inner = base * 1.08f
            val outer = base * (1.15f + if (i % 3 == 0) .12f else .03f)
            val start = Offset(c.x + kotlin.math.cos(angle).toFloat() * inner, c.y + kotlin.math.sin(angle).toFloat() * inner)
            val end = Offset(c.x + kotlin.math.cos(angle).toFloat() * outer, c.y + kotlin.math.sin(angle).toFloat() * outer)
            drawLine(DashCyan.copy(alpha = .8f), start, end, strokeWidth = 2.dp.toPx())
        }
    }
}

@Composable
private fun JarvisMark(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val c = center
        val r = size.minDimension * .42f
        drawCircle(DashBlue.copy(alpha = .15f), r * 1.35f, c)
        drawCircle(DashBlue, r, c, style = Stroke(width = size.minDimension * .055f))
        drawCircle(DashCyan, r * .63f, c, style = Stroke(width = size.minDimension * .04f))
        drawCircle(Brush.radialGradient(listOf(Color.White, DashBlue, Color(0xFF07558C)), c, r * .55f), r * .42f, c)
    }
}

@Composable
private fun StatusTile(label: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier = Modifier) {
    Surface(modifier, color = DashCard, shape = RoundedCornerShape(12.dp), border = androidx.compose.foundation.BorderStroke(1.dp, DashLine)) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Icon(icon, null, tint = DashBlue, modifier = Modifier.size(16.dp))
            Text(value, color = DashText, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Text(label, color = DashMuted, fontSize = 8.sp, letterSpacing = .7.sp)
        }
    }
}

@Composable
private fun QuickAction(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        color = DashCard, shape = RoundedCornerShape(14.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, DashLine)
    ) {
        Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Icon(icon, null, tint = DashBlue, modifier = Modifier.size(21.dp))
            Text(title, color = DashText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = DashMuted, fontSize = 10.sp)
        }
    }
}
