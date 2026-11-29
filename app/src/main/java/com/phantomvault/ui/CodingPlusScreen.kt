@file:OptIn(ExperimentalMaterial3Api::class)

package com.phantomvault.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phantomvault.python.PythonRuntime
import kotlinx.coroutines.launch
import java.io.File

/** Full editor and interactive Python console. Python runs off the UI thread. */
@Composable
fun CodingPlusScreen(onFingerprintTap: () -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var source by remember { mutableStateOf("# CODING PLUS\n# Python workspace\n\nprint(\"Hello, world!\")") }
    var fileName by remember { mutableStateOf("main.py") }
    var output by remember { mutableStateOf("Console ready. Press Run to execute your script.") }
    var running by remember { mutableStateOf(false) }
    var savedFiles by remember { mutableStateOf<List<String>>(emptyList()) }
    var showFiles by remember { mutableStateOf(false) }
    val workspace = remember(context) { File(context.filesDir, "coding_plus").apply { mkdirs() } }
    fun refreshSavedFiles() { savedFiles = workspace.listFiles()?.filter { it.isFile && it.extension == "py" }?.map { it.name }?.sorted() ?: emptyList() }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(42.dp).background(Color(0xFF10283A), RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Code, null, tint = Cyan, modifier = Modifier.size(24.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("CODING PLUS", color = TextPrimary, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                    Text("PYTHON 3.11 WORKSPACE", color = TextMuted, fontSize = 10.sp, letterSpacing = 1.2.sp)
                }
                Icon(Icons.Filled.Circle, null, tint = if (running) Color(0xFFFFB74D) else Good, modifier = Modifier.size(8.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (running) "RUNNING" else "READY", color = if (running) Color(0xFFFFB74D) else Good, fontSize = 10.sp)
                Spacer(Modifier.width(6.dp))
                IconButton(onClick = onFingerprintTap) {
                    Icon(Icons.Filled.Fingerprint, contentDescription = "Open vault authentication", tint = Cyan, modifier = Modifier.size(27.dp))
                }
            }
        }
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                WorkspaceMetric("LANGUAGE", "Python 3.11", Icons.Filled.Terminal, Modifier.weight(1f))
                WorkspaceMetric("FILE", fileName, Icons.Filled.Description, Modifier.weight(1f))
            }
            Column(Modifier.fillMaxWidth().background(Color(0xE9101A29), RoundedCornerShape(18.dp)).padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Code, null, tint = Cyan, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("EDITOR", color = TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text("PY", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = fileName,
                    onValueChange = { fileName = it.filter { c -> c.isLetterOrDigit() || c == '_' || c == '-' || c == '.' }.take(64) },
                    singleLine = true,
                    label = { Text("File name") },
                    modifier = Modifier.fillMaxWidth(),
                    colors = editorColors()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = source,
                    onValueChange = { source = it },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 300.dp),
                    textStyle = LocalTextStyle.current.copy(color = Color(0xFFE2EDF7), fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 21.sp),
                    label = { Text("Python source") },
                    colors = editorColors()
                )
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            scope.launch {
                                running = true
                                output = ">>> Running $fileName\n"
                                output = try { output + PythonRuntime.execute(context, source) }
                                catch (e: Exception) { output + (e.message ?: e.javaClass.simpleName) }
                                finally { running = false }
                            }
                        },
                        enabled = !running,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Cyan, contentColor = Color(0xFF06111B))
                    ) {
                        Icon(Icons.Filled.PlayArrow, null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (running) "RUNNING…" else "RUN")
                    }
                    OutlinedButton(onClick = {
                        runCatching {
                            val safeName = (fileName.ifBlank { "main.py" }).let { if (it.endsWith(".py", true)) it else "$it.py" }
                            File(workspace, safeName).writeText(source)
                            fileName = safeName
                            refreshSavedFiles()
                            output = "Saved $safeName in CODING PLUS workspace."
                        }.onFailure { output = "Save failed: ${it.message}" }
                    }, enabled = !running, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.Save, null)
                        Text("SAVE")
                    }
                    OutlinedButton(onClick = { refreshSavedFiles(); showFiles = true }, enabled = !running) {
                        Icon(Icons.Filled.FolderOpen, null)
                        Text("OPEN")
                    }
                }
            }
            Column(Modifier.fillMaxWidth().background(Color(0xE9101A29), RoundedCornerShape(18.dp)).padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Terminal, null, tint = Cyan)
                    Spacer(Modifier.width(8.dp))
                    Text("CONSOLE", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = { output = "Console cleared." }) { Text("CLEAR OUTPUT", color = Cyan, fontSize = 10.sp) }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    output,
                    color = Color(0xFFD5E5F2),
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 110.dp).background(Color(0xFF080E17), RoundedCornerShape(10.dp)).padding(12.dp)
                )
            }
            Text(
                "Scripts execute inside the app process with its permissions. Run only code you trust.",
                color = TextMuted, fontSize = 10.sp, modifier = Modifier.padding(bottom = 12.dp)
            )
        }
    }

    if (showFiles) {
        AlertDialog(
            onDismissRequest = { showFiles = false },
            title = { Text("Open Python file") },
            text = {
                Column {
                    if (savedFiles.isEmpty()) Text("No saved scripts yet.")
                    savedFiles.forEach { name ->
                        TextButton(onClick = {
                            runCatching {
                                source = File(workspace, name).readText()
                                fileName = name
                                output = "Opened $name."
                            }.onFailure { output = "Open failed: ${it.message}" }
                            showFiles = false
                        }) { Text(name) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showFiles = false }) { Text("Close") } }
        )
    }
}

@Composable
private fun editorColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary,
    focusedBorderColor = Cyan, unfocusedBorderColor = Color(0xFF344356),
    focusedLabelColor = Cyan, unfocusedLabelColor = TextMuted, cursorColor = Cyan
)

@Composable
private fun WorkspaceMetric(title: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier) {
    Column(modifier.background(Color(0xE9101A29), RoundedCornerShape(16.dp)).padding(13.dp)) {
        Icon(icon, null, tint = Cyan, modifier = Modifier.size(19.dp))
        Spacer(Modifier.height(8.dp))
        Text(title, color = TextMuted, fontSize = 9.sp, letterSpacing = 1.sp)
        Text(value, color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1)
    }
}
