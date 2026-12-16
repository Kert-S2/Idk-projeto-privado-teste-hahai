package com.vault.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val ICON_CHOICES: List<Pair<String, ImageVector>> = listOf(
    Pair("folder", Icons.Default.Folder),
    Pair("movie", Icons.Default.Movie),
    Pair("work", Icons.Default.Work),
    Pair("image", Icons.Default.Image),
    Pair("headphones", Icons.Default.Headphones),
    Pair("description", Icons.Default.Description),
    Pair("bookmark", Icons.Default.Bookmark),
    Pair("star", Icons.Default.Star),
    Pair("favorite", Icons.Default.Favorite),
    Pair("book", Icons.Default.Book),
    Pair("camera", Icons.Default.PhotoCamera),
    Pair("music", Icons.Default.MusicNote),
    Pair("video", Icons.Default.Videocam),
    Pair("school", Icons.Default.School),
    Pair("home", Icons.Default.Home),
    Pair("code", Icons.Default.Code),
    Pair("flight", Icons.Default.Flight),
    Pair("cart", Icons.Default.ShoppingCart),
    Pair("pdf", Icons.Default.PictureAsPdf),
    Pair("archive", Icons.Default.Archive),
    Pair("edit", Icons.Default.Edit),
    Pair("palette", Icons.Default.Palette),
    Pair("idea", Icons.Default.Lightbulb)
)

fun iconFor(key: String): ImageVector {
    for (p in ICON_CHOICES) {
        if (p.first == key) return p.second
    }
    return Icons.Default.Folder
}

@Composable
fun CustomizeDialog(
    title: String,
    initialName: String,
    initialIcon: String,
    initialColor: Int,
    showPrivate: Boolean,
    onSave: (String, String, Int, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var icon by remember { mutableStateOf(initialIcon) }
    var color by remember { mutableIntStateOf(initialColor) }
    var priv by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    BubbleIcon(iconFor(icon), 46.dp, color)
                    Spacer(Modifier.size(10.dp))
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        singleLine = true,
                        placeholder = { Text("Nome") },
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(14.dp))
                Text("Cor", color = V.NavySoft, fontSize = 12.sp)
                for (row in AERO_COLORS.withIndex().toList().chunked(4)) {
                    Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        for (item in row) {
                            val i = item.index
                            val p = item.value
                            Box(
                                Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Brush.verticalGradient(listOf(p.first, p.second)))
                                    .border(
                                        if (i == color) 3.dp else 1.dp,
                                        if (i == color) V.Navy else Color.White,
                                        CircleShape
                                    )
                                    .clickable { color = i }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text("Ícone", color = V.NavySoft, fontSize = 12.sp)
                for (row in ICON_CHOICES.chunked(5)) {
                    Row(Modifier.padding(vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (item in row) {
                            val selected = item.first == icon
                            Box(
                                Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) Color(0xFFBFE9FF) else Color(0xFFEAF4FA))
                                    .border(
                                        if (selected) 2.dp else 1.dp,
                                        if (selected) V.Blue else Color(0x3329B6F6),
                                        CircleShape
                                    )
                                    .clickable { icon = item.first },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    item.second,
                                    contentDescription = null,
                                    tint = if (selected) V.Navy else V.NavySoft,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
                if (showPrivate) {
                    Row(
                        Modifier.fillMaxWidth().padding(top = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Privada (pede PIN)", Modifier.weight(1f))
                        Switch(checked = priv, onCheckedChange = { priv = it })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { if (name.isNotBlank()) onSave(name.trim(), icon, color, priv) }) {
                Text("Salvar")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
