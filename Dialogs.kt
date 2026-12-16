package com.vault.app

import androidx.compose.foundation.background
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

@Composable
private fun KeyBtn(label: String, onClick: () -> Unit) {
    Box(
        Modifier.padding(5.dp).size(62.dp).glass(31.dp).clip(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontSize = 22.sp, color = V.Navy, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun PinPad(title: String, message: String?, onComplete: (String) -> Unit, onCancel: () -> Unit) {
    var code by remember { mutableStateOf("") }
    Column(
        Modifier.padding(16.dp).glass(26.dp).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BubbleIcon(Icons.Default.Lock, 52.dp)
        Spacer(Modifier.height(10.dp))
        Text(title, color = V.Navy, fontWeight = FontWeight.Medium, fontSize = 18.sp)
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            for (i in 0 until 4) {
                Box(
                    Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(if (i < code.length) V.Blue else Color(0x4429B6F6))
                )
            }
        }
        Text(message ?: " ", color = V.Danger, fontSize = 12.sp, modifier = Modifier.padding(vertical = 8.dp))
        val rows = listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf("", "0", "<")
        )
        for (row in rows) {
            Row {
                for (k in row) {
                    if (k == "") {
                        Spacer(Modifier.size(72.dp))
                    } else if (k == "<") {
                        KeyBtn("⌫") { code = code.dropLast(1) }
                    } else {
                        KeyBtn(k) {
                            if (code.length < 4) {
                                code += k
                                if (code.length == 4) {
                                    val c = code
                                    code = ""
                                    onComplete(c)
                                }
                            }
                        }
                    }
                }
            }
        }
        TextButton(onClick = onCancel) { Text("Cancelar", color = V.NavySoft) }
    }
}

@Composable
fun PinDialog(vm: VaultVM, title: String, onSuccess: () -> Unit, onDismiss: () -> Unit) {
    var msg by remember { mutableStateOf<String?>(null) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        PinPad(title, msg, { c ->
            val r = vm.checkPin(c)
            if (r == 0) {
                onSuccess()
            } else if (r == 2) {
                msg = "Muitas tentativas. Aguarde 30 segundos."
            } else {
                msg = "PIN incorreto."
            }
        }, onDismiss)
    }
}

@Composable
fun SetPinDialog(vm: VaultVM, onDone: () -> Unit, onDismiss: () -> Unit) {
    var first by remember { mutableStateOf<String?>(null) }
    var msg by remember { mutableStateOf<String?>(null) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        PinPad(
            if (first == null) "Crie um PIN de 4 dígitos" else "Confirme o PIN",
            msg,
            { c ->
                val f = first
                if (f == null) {
                    first = c
                    msg = null
                } else if (f == c) {
                    vm.setPin(c)
                    onDone()
                } else {
                    first = null
                    msg = "Os PINs não conferem. Tente de novo."
                }
            },
            onDismiss
        )
    }
}

@Composable
fun TextDialog(title: String, initial: String, onDismiss: () -> Unit, onOk: (String) -> Unit) {
    var t by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(value = t, onValueChange = { t = it }, singleLine = true) },
        confirmButton = { TextButton(onClick = { if (t.isNotBlank()) onOk(t.trim()) }) { Text("Salvar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
fun NewCategoryDialog(onCreate: (String, Boolean) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var priv by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nova categoria") },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    placeholder = { Text("Nome da categoria") }
                )
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Privada (pede PIN)", Modifier.weight(1f))
                    Switch(checked = priv, onCheckedChange = { priv = it })
                }
            }
        },
        confirmButton = { TextButton(onClick = { if (name.isNotBlank()) onCreate(name.trim(), priv) }) { Text("Criar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

fun folderPath(f: FolderEntity, all: List<FolderEntity>): String {
    val parts = ArrayList<String>()
    var cur: FolderEntity? = f
    var n = 0
    while (cur != null && n < 20) {
        parts.add(0, cur.name)
        val pid = cur.parentId
        cur = if (pid == null) null else all.firstOrNull { it.id == pid }
        n++
    }
    return parts.joinToString(" / ")
}

@Composable
fun MoveDialog(env: UiEnv, onDismiss: () -> Unit, onMove: (Long, Long?) -> Unit) {
    var sel by remember { mutableStateOf<Long?>(null) }
    val selCat = env.cats.firstOrNull { it.id == sel }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (selCat == null) "Mover para" else selCat.name) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (selCat == null) {
                    for (c in env.cats) {
                        if (env.unlocked || !c.isPrivate) {
                            TextButton(onClick = { sel = c.id }) { Text(c.name) }
                        }
                    }
                } else {
                    TextButton(onClick = { onMove(selCat.id, null) }) { Text("Raiz de " + selCat.name) }
                    for (fo in env.folders) {
                        if (fo.categoryId == selCat.id) {
                            TextButton(onClick = { onMove(selCat.id, fo.id) }) {
                                Text(folderPath(fo, env.folders))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { if (selCat != null) sel = null else onDismiss() }) {
                Text(if (selCat != null) "Voltar" else "Fechar")
            }
        }
    )
}

@Composable
fun CloudDialog(status: String, onConnect: (String, String, String, String) -> Unit, onDismiss: () -> Unit) {
    var k by remember { mutableStateOf("") }
    var s by remember { mutableStateOf("") }
    var b by remember { mutableStateOf("") }
    var e by remember { mutableStateOf("") }
    var show by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Conectar nuvem") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = k,
                    onValueChange = { k = it },
                    singleLine = true,
                    label = { Text("keyID") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
                )
                OutlinedTextField(
                    value = s,
                    onValueChange = { s = it },
                    singleLine = true,
                    label = { Text("applicationKey") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        TextButton(onClick = { show = !show }) {
                            Text(if (show) "Ocultar" else "Mostrar", fontSize = 12.sp)
                        }
                    }
                )
                OutlinedTextField(
                    value = b,
                    onValueChange = { b = it },
                    singleLine = true,
                    label = { Text("Nome da bucket") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
                )
                OutlinedTextField(
                    value = e,
                    onValueChange = { e = it },
                    singleLine = true,
                    label = { Text("Endpoint") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    placeholder = { Text("s3.us-west-004.backblazeb2.com") }
                )
                if (status.isNotEmpty()) {
                    Text(
                        status,
                        color = if (status.startsWith("Erro")) V.Danger else V.NavySoft,
                        fontSize = 13.sp
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (k.isNotBlank() && s.isNotBlank() && b.isNotBlank() && e.isNotBlank()) onConnect(k, s, b, e)
            }) { Text("Conectar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
