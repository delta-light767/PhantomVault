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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * CODING PLUS is the public first screen. This first delivery is an editor shell;
 * persistent encrypted projects and Python execution are subsequent sub-phases.
 */
@Composable
fun CodingPlusScreen(onOpenVault: () -> Unit) {
    var source by remember { mutableStateOf("# CODING PLUS\n# Your private coding workspace\n\nprint(\"Hello, world!\")") }
    var fileName by remember { mutableStateOf("main.py") }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(42.dp).background(Color(0xFF10283A), RoundedCornerShape(13.dp)),
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Filled.Code, null, tint = Cyan, modifier = Modifier.size(24.dp)) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("CODING PLUS", color = TextPrimary, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                    Text("PYTHON WORKSPACE", color = TextMuted, fontSize = 10.sp, letterSpacing = 1.5.sp)
                }
                Icon(Icons.Filled.Circle, null, tint = Good, modifier = Modifier.size(8.dp))
                Spacer(Modifier.width(6.dp))
                Text("READY", color = Good, fontSize = 10.sp)
            }
        },
        bottomBar = {
            Surface(color = Color(0xF00A111D), tonalElevation = 8.dp) {
                Column(Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Button(
                        onClick = onOpenVault,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Cyan, contentColor = Color(0xFF06111B)),
                        shape = RoundedCornerShape(15.dp)
                    ) {
                        Icon(Icons.Filled.Lock, null)
                        Spacer(Modifier.width(10.dp))
                        Text("OPEN PHANTOM VAULT", fontWeight = FontWeight.Bold, letterSpacing = 0.7.sp)
                    }
                    Text(
                        "Protected access • Android biometric + your gesture pattern",
                        color = TextMuted, fontSize = 10.sp,
                        modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp)
                    )
                }
            }
        }
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                WorkspaceMetric("LANGUAGE", "Python 3", Icons.Filled.Terminal, Modifier.weight(1f))
                WorkspaceMetric("PROJECT", "Local draft", Icons.Filled.Folder, Modifier.weight(1f))
            }
            Column(
                Modifier.fillMaxWidth().background(Color(0xE9101A29), RoundedCornerShape(18.dp))
                    .padding(14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Description, null, tint = Cyan, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("EDITOR", color = TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text("●", color = Good, fontSize = 10.sp)
                    Spacer(Modifier.width(5.dp))
                    Text("DRAFT", color = TextMuted, fontSize = 10.sp)
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = fileName,
                    onValueChange = { fileName = it.take(64) },
                    singleLine = true,
                    label = { Text("File name") },
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary,
                        focusedBorderColor = Cyan, unfocusedBorderColor = Color(0xFF344356),
                        focusedLabelColor = Cyan, unfocusedLabelColor = TextMuted
                    )
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = source,
                    onValueChange = { source = it },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 300.dp),
                    textStyle = LocalTextStyle.current.copy(
                        color = Color(0xFFE2EDF7), fontFamily = FontFamily.Monospace, fontSize = 13.sp,
                        lineHeight = 21.sp
                    ),
                    label = { Text("Source code") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary,
                        focusedBorderColor = Cyan, unfocusedBorderColor = Color(0xFF344356),
                        focusedLabelColor = Cyan, unfocusedLabelColor = TextMuted,
                        cursorColor = Cyan
                    )
                )
                Text(
                    "Editor preview only in this phase. Encrypted project storage and Python execution are being added next.",
                    color = TextMuted, fontSize = 11.sp, modifier = Modifier.padding(top = 10.dp)
                )
            }
            Column(
                Modifier.fillMaxWidth().background(Color(0xE9101A29), RoundedCornerShape(18.dp)).padding(14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Terminal, null, tint = Cyan)
                    Spacer(Modifier.width(8.dp))
                    Text("CONSOLE", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                Spacer(Modifier.height(10.dp))
                Text("Python runtime will be connected in Phase 3C.", color = TextMuted, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun WorkspaceMetric(title: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier) {
    Column(
        modifier.background(Color(0xE9101A29), RoundedCornerShape(16.dp)).padding(13.dp)
    ) {
        Icon(icon, null, tint = Cyan, modifier = Modifier.size(19.dp))
        Spacer(Modifier.height(8.dp))
        Text(title, color = TextMuted, fontSize = 9.sp, letterSpacing = 1.sp)
        Text(value, color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
    }
}
