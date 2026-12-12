package com.vault.app

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle

val CATS = listOf("Roteiros", "Projetos", "Imagens", "Áudios", "Documentos", "Referências")

fun catIcon(c: String): ImageVector = when (c) {
    "Roteiros" -> Icons.Default.Movie
    "Projetos" -> Icons.Default.Work
    "Imagens" -> Icons.Default.Image
    "Áudios" -> Icons.Default.Headphones
    "Documentos" -> Icons.Default.Description
    else -> Icons.Default.Bookmark
}

fun extIcon(e: String): ImageVector = when (e) {
    "png", "jpg", "jpeg" -> Icons.Default.Image
    "mp3", "wav" -> Icons.Default.MusicNote
    "mp4" -> Icons.Default.Videocam
    "zip" -> Icons.Default.Archive
    "pdf" -> Icons.Default.PictureAsPdf
    else -> Icons.Default.Description
}

fun fmtSize(b: Long): String = when {
    b < 1024L -> "$b B"
    b < 1048576L -> "${b / 1024} KB"
    else -> String.format("%.1f MB", b / 1048576.0)
}

fun openFile(ctx: Context, vm: VaultVM, f: FileEntity) {
    vm.touch(f)
    try {
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", vm.fileOf(f))
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(f.ext) ?: "*/*"
        val i = Intent(Intent.ACTION_VIEW)
        i.setDataAndType(uri, mime)
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(i)
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(ctx, "Nenhum app compatível para abrir este arquivo", Toast.LENGTH_SHORT).show()
    } catch (e: Exception) {
        Toast.makeText(ctx, "Não foi possível abrir o arquivo", Toast.LENGTH_SHORT).show()
    }
}

class MainActivity : ComponentActivity() {
    private val vm by viewModels<VaultVM>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = 0xFF15171B.toInt()
        window.navigationBarColor = 0xFF24262C.toInt()
        setContent {
            VaultTheme {
                VaultApp(vm)
            }
        }
    }
}

@Composable
fun VaultApp(vm: VaultVM) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var bCat by rememberSaveable { mutableStateOf<String?>(null) }
    var bFolder by rememberSaveable { mutableStateOf<Long?>(null) }
    val folders by vm.folders.collectAsStateWithLifecycle()
    val cat = bCat

    BackHandler(enabled = cat != null) {
        val cur = folders.firstOrNull { it.id == bFolder }
        if (cur != null) {
            bFolder = cur.parentId
        } else {
            bCat = null
        }
    }

    val labels = listOf("Início", "Pastas", "Favoritos", "Ajustes")
    val icons = listOf(Icons.Default.Home, Icons.Default.Folder, Icons.Default.Star, Icons.Default.Settings)

    Scaffold(
        containerColor = V.Bg,
        bottomBar = {
            NavigationBar(containerColor = V.Card) {
                labels.forEachIndexed { i, l ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = {
                            tab = i
                            bCat = null
                            bFolder = null
                        },
                        icon = { Icon(icons[i], contentDescription = l) },
                        label = { Text(l, fontSize = 11.sp) }
                    )
                }
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            if (cat != null) {
                Browser(
                    vm = vm,
                    cat = cat,
                    folderId = bFolder,
                    onOpen = { bFolder = it },
                    onExit = {
                        bCat = null
                        bFolder = null
                    }
                )
            } else {
                when (tab) {
                    0 -> Home(vm) { c ->
                        bCat = c
                        bFolder = null
                    }
                    1 -> FoldersTab(vm) { c, f ->
                        bCat = c
                        bFolder = f
                    }
                    2 -> Favs(vm)
                    else -> SettingsTab(vm)
                }
            }
        }
    }
}

@Composable
fun Title(t: String) {
    Text(
        t,
        fontSize = 22.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(top = 16.dp, bottom = 8.dp)
    )
}

@Composable
fun IconBox(icon: ImageVector) {
    Box(
        Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(V.Sec),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = V.Gold)
    }
}

@Composable
fun CatCard(c: String, n: Int, mod: Modifier, onClick: () -> Unit) {
    Column(
        mod.clip(RoundedCornerShape(16.dp)).background(V.Card).clickable(onClick = onClick).padding(14.dp)
    ) {
        IconBox(catIcon(c))
        Spacer(Modifier.height(10.dp))
        Text(c, fontWeight = FontWeight.Medium)
        Text("$n arquivos", color = V.Txt2, fontSize = 12.sp)
    }
}

@Composable
fun Home(vm: VaultVM, onCat: (String) -> Unit) {
    val files by vm.files.collectAsStateWithLifecycle()
    var q by rememberSaveable { mutableStateOf("") }
    val recent = files.sortedByDescending { maxOf(it.lastOpened, it.importedAt) }.take(6)

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Column {
                Spacer(Modifier.height(16.dp))
                Text("VAULT", color = V.Gold, fontSize = 24.sp, fontWeight = FontWeight.Medium, letterSpacing = 4.sp)
                Text("Sua biblioteca pessoal", color = V.Txt2, fontSize = 12.sp)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = q,
                    onValueChange = { q = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Pesquisar arquivos") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp)
                )
                Spacer(Modifier.height(4.dp))
            }
        }
        if (q.isBlank()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CATS.chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { c ->
                                CatCard(c, files.count { it.category == c }, Modifier.weight(1f)) { onCat(c) }
                            }
                        }
                    }
                }
            }
            item { Text("Acessados recentemente", fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 8.dp)) }
            if (recent.isEmpty()) {
                item { Text("Abra uma categoria e toque em Importar para começar.", color = V.Txt2, fontSize = 13.sp) }
            }
            items(recent, key = { it.id }) { FileRow(vm, it) }
        } else {
            val res = files.filter { it.name.contains(q, ignoreCase = true) }
            if (res.isEmpty()) {
                item { Text("Nenhum arquivo encontrado.", color = V.Txt2) }
            }
            items(res, key = { it.id }) { FileRow(vm, it) }
        }
        item { Spacer(Modifier.height(16.dp)) }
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
fun FileRow(vm: VaultVM, f: FileEntity) {
    val ctx = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    var dlg by remember { mutableIntStateOf(0) }

    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(V.Card)
            .clickable { openFile(ctx, vm, f) }.padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconBox(extIcon(f.ext))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(f.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val e = if (f.ext.isEmpty()) "-" else f.ext.uppercase()
            Text("$e · ${fmtSize(f.size)} · ${f.category}", color = V.Txt2, fontSize = 12.sp)
        }
        IconButton(onClick = { vm.toggleFav(f) }) {
            Icon(
                if (f.favorite) Icons.Default.Star else Icons.Default.StarBorder,
                contentDescription = "Favorito",
                tint = if (f.favorite) V.Gold else V.Txt2
            )
        }
        Box {
            IconButton(onClick = { menu = true }) {
                Icon(Icons.Default.MoreVert, contentDescription = "Opções", tint = V.Txt2)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Renomear") }, onClick = { menu = false; dlg = 1 })
                DropdownMenuItem(text = { Text("Mover para…") }, onClick = { menu = false; dlg = 3 })
                DropdownMenuItem(text = { Text("Excluir") }, onClick = { menu = false; dlg = 2 })
            }
        }
    }

    if (dlg == 1) {
        TextDialog("Renomear arquivo", f.name, { dlg = 0 }) {
            vm.renameFile(f, it)
            dlg = 0
        }
    }
    if (dlg == 2) {
        AlertDialog(
            onDismissRequest = { dlg = 0 },
            title = { Text("Excluir arquivo?") },
            text = { Text("\"${f.name}\" será removido da biblioteca.") },
            confirmButton = { TextButton(onClick = { vm.deleteFile(f); dlg = 0 }) { Text("Excluir") } },
            dismissButton = { TextButton(onClick = { dlg = 0 }) { Text("Cancelar") } }
        )
    }
    if (dlg == 3) {
        AlertDialog(
            onDismissRequest = { dlg = 0 },
            title = { Text("Mover para") },
            text = {
                Column {
                    CATS.forEach { c ->
                        TextButton(onClick = { vm.moveFile(f, c); dlg = 0 }) { Text(c) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { dlg = 0 }) { Text("Fechar") } }
        )
    }
}

@Composable
fun FolderRow(vm: VaultVM, f: FolderEntity, onOpen: (Long?) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var dlg by remember { mutableIntStateOf(0) }

    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(V.Card)
            .clickable { onOpen(f.id) }.padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconBox(Icons.Default.Folder)
        Spacer(Modifier.width(10.dp))
        Text(f.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Box {
            IconButton(onClick = { menu = true }) {
                Icon(Icons.Default.MoreVert, contentDescription = "Opções", tint = V.Txt2)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Renomear") }, onClick = { menu = false; dlg = 1 })
                DropdownMenuItem(text = { Text("Excluir") }, onClick = { menu = false; dlg = 2 })
            }
        }
    }

    if (dlg == 1) {
        TextDialog("Renomear pasta", f.name, { dlg = 0 }) {
            vm.renameFolder(f, it)
            dlg = 0
        }
    }
    if (dlg == 2) {
        AlertDialog(
            onDismissRequest = { dlg = 0 },
            title = { Text("Excluir pasta?") },
            text = { Text("A pasta \"${f.name}\" e tudo dentro dela serão removidos.") },
            confirmButton = { TextButton(onClick = { vm.deleteFolder(f); dlg = 0 }) { Text("Excluir") } },
            dismissButton = { TextButton(onClick = { dlg = 0 }) { Text("Cancelar") } }
        )
    }
}

@Composable
fun Browser(vm: VaultVM, cat: String, folderId: Long?, onOpen: (Long?) -> Unit, onExit: () -> Unit) {
    val files by vm.files.collectAsStateWithLifecycle()
    val folders by vm.folders.collectAsStateWithLifecycle()
    val busy by vm.importing.collectAsStateWithLifecycle()
    val cur = folders.firstOrNull { it.id == folderId }
    var sort by rememberSaveable { mutableIntStateOf(0) }
    var extF by rememberSaveable { mutableStateOf("") }
    var newDlg by remember { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) vm.importFiles(uris, cat, folderId)
    }

    val here = files.filter { it.category == cat && it.folderId == folderId }
    val exts = here.map { it.ext }.filter { it.isNotEmpty() }.distinct().sorted()
    val filtered = here.filter { extF.isEmpty() || it.ext == extF }
    val shown = when (sort) {
        0 -> filtered.sortedBy { it.name.lowercase() }
        1 -> filtered.sortedByDescending { it.importedAt }
        else -> filtered.sortedByDescending { it.size }
    }
    val subs = folders.filter { it.category == cat && it.parentId == folderId }.sortedBy { it.name.lowercase() }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { if (cur != null) onOpen(cur.parentId) else onExit() }) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Voltar")
            }
            Column(Modifier.weight(1f)) {
                Text(cur?.name ?: cat, fontSize = 20.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (cur != null) Text(cat, color = V.Txt2, fontSize = 12.sp)
            }
            IconButton(onClick = { newDlg = true }) {
                Icon(Icons.Default.CreateNewFolder, contentDescription = "Nova pasta")
            }
            Box {
                IconButton(onClick = { sortMenu = true }) {
                    Icon(Icons.Default.Sort, contentDescription = "Ordenar")
                }
                DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                    listOf("Nome", "Data", "Tamanho").forEachIndexed { i, l ->
                        DropdownMenuItem(
                            text = { Text(if (sort == i) "$l ✓" else l) },
                            onClick = { sort = i; sortMenu = false }
                        )
                    }
                }
            }
        }
        if (exts.isNotEmpty()) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(selected = extF.isEmpty(), onClick = { extF = "" }, label = { Text("Todos") })
                exts.forEach { e ->
                    FilterChip(
                        selected = extF == e,
                        onClick = { extF = if (extF == e) "" else e },
                        label = { Text(e.uppercase()) }
                    )
                }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(subs, key = { "d" + it.id }) { FolderRow(vm, it, onOpen) }
                items(shown, key = { it.id }) { FileRow(vm, it) }
                if (subs.isEmpty() && shown.isEmpty()) {
                    item { Text("Nada por aqui ainda. Toque em Importar para adicionar arquivos.", color = V.Txt2) }
                }
            }
            ExtendedFloatingActionButton(
                onClick = { launcher.launch(arrayOf("*/*")) },
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
                containerColor = V.Gold,
                contentColor = V.Bg,
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text(if (busy) "Importando…" else "Importar") }
            )
        }
    }

    if (newDlg) {
        TextDialog("Nova pasta", "", { newDlg = false }) {
            vm.createFolder(it, cat, folderId)
            newDlg = false
        }
    }
}

@Composable
fun FoldersTab(vm: VaultVM, onOpen: (String, Long?) -> Unit) {
    val folders by vm.folders.collectAsStateWithLifecycle()
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item { Title("Pastas") }
        if (folders.isEmpty()) {
            item { Text("Nenhuma pasta ainda. Abra uma categoria e toque no ícone de nova pasta.", color = V.Txt2) }
        }
        items(folders, key = { it.id }) { f ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(V.Card)
                    .clickable { onOpen(f.category, f.id) }.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconBox(Icons.Default.Folder)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(f.name)
                    Text(f.category, color = V.Txt2, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
fun Favs(vm: VaultVM) {
    val files by vm.files.collectAsStateWithLifecycle()
    val favs = files.filter { it.favorite }
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item { Title("Favoritos") }
        if (favs.isEmpty()) {
            item { Text("Toque na estrela de um arquivo para favoritá-lo.", color = V.Txt2) }
        }
        items(favs, key = { it.id }) { FileRow(vm, it) }
    }
}

@Composable
fun SettingsTab(vm: VaultVM) {
    val files by vm.files.collectAsStateWithLifecycle()
    val total = files.sumOf { it.size }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Title("Ajustes")
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(V.Card).padding(14.dp)
        ) {
            Text("Biblioteca", fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(4.dp))
            Text("${files.size} arquivos · ${fmtSize(total)}", color = V.Txt2)
        }
        Spacer(Modifier.height(10.dp))
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(V.Card).padding(14.dp)
        ) {
            Text("Em breve", fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(4.dp))
            Text("PIN para categorias privadas, backup em ZIP e visualizadores internos.", color = V.Txt2)
        }
    }
}
