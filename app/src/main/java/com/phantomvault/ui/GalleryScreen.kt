@file:OptIn(ExperimentalMaterial3Api::class)

package com.phantomvault.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.phantomvault.vault.FileKind
import androidx.compose.material3.Icon
import androidx.compose.material3.Text

@Composable
fun GalleryScreen(vm: MainViewModel, actions: UiActions) {
    var filter by remember { mutableStateOf<FileKind?>(null) }
    val media = vm.files.filter {
        it.kind == FileKind.PHOTO || it.kind == FileKind.VIDEO || it.kind == FileKind.AUDIO
    }.filter { filter == null || it.kind == filter }.sortedByDescending { it.addedAt }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf<Pair<String, FileKind?>>(
                "All" to null, "Photos" to FileKind.PHOTO, "Videos" to FileKind.VIDEO, "Audio" to FileKind.AUDIO
            ).forEach { (label, kind) ->
                FilterChip(selected = filter == kind, onClick = { filter = kind }, label = { Text(label) })
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { actions.importFiles(arrayOf("image/*", "video/*", "audio/*")) }) { Text("Import") }
        }
        if (media.isEmpty()) {
            EmptyState("No private media yet. Import photos, videos or audio.")
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(110.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 12.dp)
            ) {
                items(media, key = { it.id }) { f ->
                    Box(
                        Modifier.aspectRatio(1f).glass(RoundedCornerShape(14.dp)).clickable { vm.open(f) },
                        contentAlignment = Alignment.Center
                    ) {
                        if (f.kind == FileKind.PHOTO) {
                            val bmp by produceState<ImageBitmap?>(null, f.id) {
                                value = vm.thumbs.thumb(f.id, 320)?.asImageBitmap()
                            }
                            val b = bmp
                            if (b != null) {
                                Image(b, f.name, Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp)), contentScale = ContentScale.Crop)
                            } else {
                                Icon(kindIcon(f.kind), null, tint = Cyan)
                            }
                        } else {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(8.dp)) {
                                Icon(kindIcon(f.kind), null, tint = Cyan, modifier = Modifier.size(36.dp))
                                Text(f.name, color = TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }
}
