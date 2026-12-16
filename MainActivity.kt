package com.vault.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.IntentCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun extIcon(e: String): ImageVector = when (e) {
    "png", "jpg", "jpeg", "webp", "gif" -> Icons.Default.Image
    "mp3", "wav", "m4a", "ogg" -> Icons.Default.MusicNote
    "mp4", "mkv", "webm", "3gp" -> Icons.Default.Videocam
    "zip" -> Icons.Default.Archive
    "pdf" -> Icons.Default.PictureAsPdf
    else -> Icons.Default.Description
}

fun fmtSize(b: Long): String = when {
    b < 1024L -> "$b B"
    b < 1048576L -> "${b / 1024} KB"
    else -> String.format("%.1f MB", b / 1048576.0)
}

class UiEnv(
    val vm: VaultVM,
    val cats: List<CategoryEntity>,
    val folders: List<FolderEntity>,
    val unlocked: Boolean,
    val hasPin: Boolean,
    val guard: (Boolean, () -> Unit) -> Unit,
    val ensurePin: (() -> Unit) -> Unit,
    val openFile: (FileEntity) -> Unit,
    val cloudOn: Boolean
) {
    private val byId = cats.associateBy { it.id }
    fun catName(id: Long): String = byId[id]?.name ?: ""
    fun isPriv(f: FileEntity): Boolean = f.isPrivate || (byId[f.categoryId]?.isPrivate == true)
}

class MainActivity : ComponentActivity() {
    private val vm by viewModels<VaultVM>()
    private var leftAt = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = 0xFF4FB8F0.toInt()
        window.navigationBarColor = 0xFFEAF7FF.toInt()
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightNavigationBars = true
        handleIntent(intent)
        setContent {
            VaultTheme {
                VaultApp(vm)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    override fun onStop() {
        super.onStop()
        leftAt = System.currentTimeMillis()
    }

    override fun onStart() {
        super.onStart()
        if (leftAt > 0L && System.currentTimeMillis() - leftAt > 30_000L) vm.lock()
    }

    private fun handleIntent(i: Intent?) {
        if (i == null) return
        val uris = ArrayList<Uri>()
        if (i.action == Intent.ACTION_SEND) {
            val u = IntentCompat.getParcelableExtra(i, Intent.EXTRA_STREAM, Uri::class.java)
            if (u != null) uris.add(u)
        } else if (i.action == Intent.ACTION_SEND_MULTIPLE) {
            val l = IntentCompat.getParcelableArrayListExtra(i, Intent.EXTRA_STREAM, Uri::class.java)
            if (l != null) uris.addAll(l)
        }
        if (uris.isNotEmpty()) vm.pendingShare.value = uris
    }
}

@Composable
fun VaultApp(vm: VaultVM) {
    val ctx = LocalContext.current
    val cats by vm.categories.collectAsStateWithLifecycle()
    val folders by vm.folders.collectAsStateWithLifecycle()
    val files by vm.files.collectAsStateWithLifecycle()
    val unlocked by vm.unlocked.collectAsStateWithLifecycle()
    val hasPin by vm.hasPin.collectAsStateWithLifecycle()
    val share by vm.pendingShare.collectAsStateWithLifecycle()
    val working by vm.working.collectAsStateWithLifecycle()
    val cloudOn by vm.cloudConnected.collectAsStateWithLifecycle()

    var tab by rememberSaveable { mutableIntStateOf(0) }
    var bCat by rememberSaveable { mutableStateOf<Long?>(null) }
    var bFolder by rememberSaveable { mutableStateOf<Long?>(null) }
    var viewing by remember { mutableStateOf<FileEntity?>(null) }
    var pinAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var setPinAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var askDownload by remember { mutableStateOf<FileEntity?>(null) }

    LaunchedEffect(Unit) {
        vm.toast.collect { Toast.makeText(ctx, it, Toast.LENGTH_LONG).show() }
    }

    val guard: (Boolean, () -> Unit) -> Unit = { priv, action ->
        if (priv && hasPin && !unlocked) {
            pinAction = action
        } else {
            action()
        }
    }
    val ensurePin: (() -> Unit) -> Unit = { action ->
        if (hasPin) {
            action()
        } else {
            setPinAction = action
        }
    }
    val openFile: (FileEntity) -> Unit = { f ->
        val priv = f.isPrivate || (cats.firstOrNull { it.id == f.categoryId }?.isPrivate == true)
        guard(priv) {
            if (f.cloud == 2) {
                askDownload = f
            } else {
                vm.touch(f)
                if (viewerKind(f.ext).isNotEmpty()) {
                    viewing = f
                } else {
                    openExternal(ctx, f, vm)
                }
            }
        }
    }
    val env = UiEnv(vm, cats, folders, unlocked, hasPin, guard, ensurePin, openFile, cloudOn)

    LaunchedEffect(unlocked) {
        if (!unlocked && hasPin) {
            val c = cats.firstOrNull { it.id == bCat }
            if (c != null && c.isPrivate) {
                bCat = null
                bFolder = null
            }
            val v = viewing
            if (v != null && env.isPriv(v)) viewing = null
        }
    }

    BackHandler(enabled = bCat != null) {
        val cur = folders.firstOrNull { it.id == bFolder }
        if (cur != null) {
            bFolder = cur.parentId
        } else {
            bCat = null
        }
    }
    BackHandler(enabled = viewing != null) { viewing = null }

    val labels = listOf("Início", "Pastas", "Favoritos", "Ajustes")
    val icons = listOf(Icons.Default.Home, Icons.Default.Folder, Icons.Default.Star, Icons.Default.Settings)

    AeroBackground {
        val v = viewing
        if (v != null) {
            ViewerScreen(vm, v) { viewing = null }
        } else {
            Scaffold(
                containerColor = Color.Transparent,
                bottomBar = {
                    NavigationBar(containerColor = Color(0xE6FFFFFF)) {
                        labels.forEachIndexed { i, l ->
                            NavigationBarItem(
                                selected = tab == i,
                                onClick = {
                                    tab = i
                                    bCat = null
                                    bFolder = null
                                },
                                icon = { Icon(icons[i], contentDescription = l) },
                                label = { Text(l, fontSize = 11.sp) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = V.Blue,
                                    selectedTextColor = V.Navy,
                                    indicatorColor = Color(0xFFBFE9FF),
                                    unselectedIconColor = V.NavySoft,
                                    unselectedTextColor = V.NavySoft
                                )
                            )
                        }
                    }
                }
            ) { pad ->
                Box(Modifier.padding(pad).fillMaxSize()) {
                    val cat = bCat
                    if (cat != null) {
                        Browser(
                            env = env,
                            files = files,
                            catId = cat,
                            folderId = bFolder,
                            onOpenFolder = { bFolder = it },
                            onExit = {
                                bCat = null
                                bFolder = null
                            }
                        )
                    } else if (tab == 0) {
                        HomeScreen(env, files) { c ->
                            env.guard(c.isPrivate) {
                                bCat = c.id
                                bFolder = null
                            }
                        }
                    } else if (tab == 1) {
                        FoldersTab(env) { c, f ->
                            bCat = c
                            bFolder = f
                        }
                    } else if (tab == 2) {
                        FavsScreen(env, files)
                    } else {
                        SettingsTab(env, files)
                    }
                }
            }
        }

        val pa = pinAction
        if (pa != null) {
            PinDialog(vm, "Digite o PIN", { pinAction = null; pa() }, { pinAction = null })
        }
        val sa = setPinAction
        if (sa != null) {
            SetPinDialog(vm, { setPinAction = null; sa() }, { setPinAction = null })
        }
        val ad = askDownload
        if (ad != null) {
            AlertDialog(
                onDismissRequest = { askDownload = null },
                title = { Text("Arquivo só na nuvem") },
                text = { Text("\"${ad.name}\" ainda não está neste aparelho. Baixar agora?") },
                confirmButton = {
                    TextButton(onClick = { askDownload = null; vm.downloadFromCloud(ad) }) { Text("Baixar") }
                },
                dismissButton = { TextButton(onClick = { askDownload = null }) { Text("Cancelar") } }
            )
        }
        if (share.isNotEmpty()) {
            AlertDialog(
                onDismissRequest = { vm.pendingShare.value = emptyList() },
                title = { Text("Importar ${share.size} arquivo(s) para…") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        for (c in cats) {
                            if (unlocked || !c.isPrivate) {
                                TextButton(onClick = { vm.importShared(c.id) }) { Text(c.name) }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { vm.pendingShare.value = emptyList() }) { Text("Cancelar") }
                }
            )
        }
        val w = working
        if (w != null) {
            Box(
                Modifier.fillMaxSize().background(Color(0x66000000)).clickable(onClick = {}),
                contentAlignment = Alignment.Center
            ) {
                Column(Modifier.glass(20.dp).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text(w, color = V.Navy)
                }
            }
        }
    }
}

@Composable
fun ScreenTitle(t: String) {
    Text(
        t,
        fontSize = 24.sp,
        fontWeight = FontWeight.Bold,
        color = V.Navy,
        modifier = Modifier.padding(top = 16.dp, bottom = 8.dp)
    )
}

@Composable
fun CatCard(env: UiEnv, c: CategoryEntity, catFiles: List<FileEntity>, mod: Modifier, onClick: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var dlg by remember { mutableIntStateOf(0) }
    val vm = env.vm
    val toUpload = catFiles.filter { it.cloud == 0 && !it.isPrivate }
    val toDownload = catFiles.filter { it.cloud == 2 }
    val onCloud = catFiles.filter { it.cloud > 0 }
    Column(
        mod.glass(18.dp).clip(RoundedCornerShape(18.dp)).clickable(onClick = onClick).padding(12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            BubbleIcon(iconFor(c.icon), 42.dp, c.colorIdx)
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Opções", tint = V.NavySoft)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text("Editar") },
                        onClick = { menu = false; env.guard(c.isPrivate) { dlg = 1 } }
                    )
                    DropdownMenuItem(
                        text = { Text("Mover para cima") },
                        onClick = { menu = false; vm.moveCategory(c, -1) }
                    )
                    DropdownMenuItem(
                        text = { Text("Mover para baixo") },
                        onClick = { menu = false; vm.moveCategory(c, 1) }
                    )
                    DropdownMenuItem(
                        text = { Text(if (c.isPrivate) "Tornar pública" else "Tornar privada") },
                        onClick = {
                            menu = false
                            if (c.isPrivate) {
                                env.guard(true) { vm.setCatPrivate(c, false) }
                            } else {
                                env.ensurePin { vm.setCatPrivate(c, true) }
                            }
                        }
                    )
                    if (env.cloudOn && !c.isPrivate) {
                        DropdownMenuItem(
                            text = { Text("Enviar para a nuvem") },
                            onClick = { menu = false; dlg = 3 }
                        )
                    }
                    if (env.cloudOn && toDownload.isNotEmpty()) {
                        DropdownMenuItem(
                            text = { Text("Baixar da nuvem") },
                            onClick = { menu = false; dlg = 4 }
                        )
                    }
                    if (env.cloudOn && onCloud.isNotEmpty()) {
                        DropdownMenuItem(
                            text = { Text("Apagar da nuvem") },
                            onClick = { menu = false; dlg = 5 }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Excluir") },
                        onClick = { menu = false; env.guard(c.isPrivate) { dlg = 2 } }
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                c.name,
                color = V.Navy,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (c.isPrivate) {
                Spacer(Modifier.width(4.dp))
                Icon(Icons.Default.Lock, contentDescription = "Privada", tint = V.Blue, modifier = Modifier.height(14.dp))
            }
        }
        Text(
            if (c.isPrivate && !env.unlocked) "Privada" else "${catFiles.size} arquivos",
            color = V.NavySoft,
            fontSize = 12.sp
        )
    }
    if (dlg == 1) {
        CustomizeDialog(
            title = "Editar categoria",
            initialName = c.name,
            initialIcon = c.icon,
            initialColor = c.colorIdx,
            showPrivate = false,
            onSave = { name, icon, color, _ ->
                vm.updateCategory(c, name, icon, color)
                dlg = 0
            },
            onDismiss = { dlg = 0 }
        )
    }
    if (dlg == 2) {
        AlertDialog(
            onDismissRequest = { dlg = 0 },
            title = { Text("Excluir categoria?") },
            text = {
                Text("\"${c.name}\" e todos os arquivos e pastas dentro dela serão apagados deste aparelho. A cópia na nuvem, se existir, não é apagada.")
            },
            confirmButton = { TextButton(onClick = { vm.deleteCategory(c); dlg = 0 }) { Text("Excluir") } },
            dismissButton = { TextButton(onClick = { dlg = 0 }) { Text("Cancelar") } }
        )
    }
    if (dlg == 3) {
        AlertDialog(
            onDismissRequest = { dlg = 0 },
            title = { Text("Enviar para a nuvem?") },
            text = {
                Text(
                    "\"${c.name}\": ${toUpload.size} arquivo(s) novo(s), ${fmtSize(toUpload.sumOf { it.size })}. " +
                        "As pastas também são salvas. Arquivos privados não são enviados."
                )
            },
            confirmButton = { TextButton(onClick = { vm.uploadCategoryToCloud(c); dlg = 0 }) { Text("Enviar") } },
            dismissButton = { TextButton(onClick = { dlg = 0 }) { Text("Cancelar") } }
        )
    }
    if (dlg == 4) {
        AlertDialog(
            onDismissRequest = { dlg = 0 },
            title = { Text("Baixar da nuvem?") },
            text = { Text("${toDownload.size} arquivo(s), ${fmtSize(toDownload.sumOf { it.size })}, serão baixados para este aparelho.") },
            confirmButton = { TextButton(onClick = { vm.downloadCategory(c); dlg = 0 }) { Text("Baixar") } },
            dismissButton = { TextButton(onClick = { dlg = 0 }) { Text("Cancelar") } }
        )
    }
    if (dlg == 5) {
        AlertDialog(
            onDismissRequest = { dlg = 0 },
            title = { Text("Apagar da nuvem?") },
            text = {
                Text("Os arquivos de \"${c.name}\" serão apagados da nuvem. As cópias neste aparelho continuam. Os que só existem na nuvem somem da biblioteca.")
            },
            confirmButton = { TextButton(onClick = { vm.deleteCategoryFromCloud(c); dlg = 0 }) { Text("Apagar") } },
            dismissButton = { TextButton(onClick = { dlg = 0 }) { Text("Cancelar") } }
        )
    }
}

@Composable
fun HomeScreen(env: UiEnv, files: List<FileEntity>, onCat: (CategoryEntity) -> Unit) {
    var q by rememberSaveable { mutableStateOf("") }
    var newCat by remember { mutableStateOf(false) }
    val visible = if (env.unlocked) files else files.filter { !env.isPriv(it) }

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Column {
                Spacer(Modifier.height(16.dp))
                Text(
                    "VAULT",
                    color = V.Navy,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 4.sp
                )
                Text("Sua biblioteca pessoal", color = V.NavySoft, fontSize = 12.sp)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = q,
                    onValueChange = { q = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Pesquisar arquivos") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(26.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color(0xE6FFFFFF),
                        unfocusedContainerColor = Color(0xB3FFFFFF)
                    )
                )
                Spacer(Modifier.height(4.dp))
            }
        }
        if (q.isBlank()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (row in env.cats.chunked(2)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            for (c in row) {
                                CatCard(env, c, files.filter { it.categoryId == c.id }, Modifier.weight(1f)) {
                                    onCat(c)
                                }
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                    GlossButton("Nova categoria", Icons.Default.Add) { newCat = true }
                }
            }
        } else {
            val res = visible.filter { it.name.contains(q, ignoreCase = true) }
            if (res.isEmpty()) {
                item { Text("Nenhum arquivo encontrado.", color = V.NavySoft) }
            }
            items(res, key = { it.id }) { FileRow(env, it) }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }

    if (newCat) {
        CustomizeDialog(
            title = "Nova categoria",
            initialName = "",
            initialIcon = "folder",
            initialColor = 0,
            showPrivate = true,
            onSave = { name, icon, color, priv ->
                newCat = false
                if (priv) {
                    env.ensurePin { env.vm.createCategory(name, true, icon, color) }
                } else {
                    env.vm.createCategory(name, false, icon, color)
                }
            },
            onDismiss = { newCat = false }
        )
    }
}

@Composable
fun FileRow(env: UiEnv, f: FileEntity) {
    val vm = env.vm
    val locked = env.isPriv(f) && !env.unlocked && env.hasPin
    var menu by remember { mutableStateOf(false) }
    var dlg by remember { mutableIntStateOf(0) }

    Row(
        Modifier.fillMaxWidth().glass(16.dp).clip(RoundedCornerShape(16.dp))
            .clickable { env.openFile(f) }.padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BubbleIcon(if (locked) Icons.Default.Lock else extIcon(f.ext), 38.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                if (locked) "Arquivo privado" else f.name,
                color = V.Navy,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val e = if (f.ext.isEmpty()) "-" else f.ext.uppercase()
            Text(
                if (locked) "Toque e digite o PIN" else "$e · ${fmtSize(f.size)} · ${env.catName(f.categoryId)}",
                color = V.NavySoft,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (!locked && f.cloud > 0) {
            Icon(
                if (f.cloud == 2) Icons.Default.CloudDownload else Icons.Default.CloudDone,
                contentDescription = "Nuvem",
                tint = if (f.cloud == 2) V.Blue else V.GreenB,
                modifier = Modifier.size(20.dp)
            )
        }
        if (!locked) {
            IconButton(onClick = { vm.toggleFav(f) }) {
                Icon(
                    if (f.favorite) Icons.Default.Star else Icons.Default.StarBorder,
                    contentDescription = "Favorito",
                    tint = if (f.favorite) Color(0xFFF5A623) else V.NavySoft
                )
            }
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Opções", tint = V.NavySoft)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Renomear") }, onClick = { menu = false; dlg = 1 })
                    DropdownMenuItem(text = { Text("Mover para…") }, onClick = { menu = false; dlg = 3 })
                    DropdownMenuItem(
                        text = { Text(if (f.isPrivate) "Remover privacidade" else "Tornar privado") },
                        onClick = {
                            menu = false
                            if (f.isPrivate) {
                                vm.setFilePrivate(f, false)
                            } else {
                                env.ensurePin { vm.setFilePrivate(f, true) }
                            }
                        }
                    )
                    if (env.cloudOn && f.cloud == 0) {
                        DropdownMenuItem(text = { Text("Enviar para a nuvem") }, onClick = { menu = false; vm.uploadToCloud(f) })
                    }
                    if (env.cloudOn && f.cloud == 2) {
                        DropdownMenuItem(text = { Text("Baixar da nuvem") }, onClick = { menu = false; vm.downloadFromCloud(f) })
                    }
                    if (env.cloudOn && f.cloud == 1) {
                        DropdownMenuItem(text = { Text("Remover do aparelho") }, onClick = { menu = false; dlg = 4 })
                    }
                    if (env.cloudOn && f.cloud > 0) {
                        DropdownMenuItem(text = { Text("Excluir da nuvem") }, onClick = { menu = false; dlg = 5 })
                    }
                    DropdownMenuItem(text = { Text("Excluir") }, onClick = { menu = false; dlg = 2 })
                }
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
            text = { Text("\"${f.name}\" será removido da biblioteca. A cópia na nuvem, se existir, não é apagada.") },
            confirmButton = { TextButton(onClick = { vm.deleteFile(f); dlg = 0 }) { Text("Excluir") } },
            dismissButton = { TextButton(onClick = { dlg = 0 }) { Text("Cancelar") } }
        )
    }
    if (dlg == 3) {
        MoveDialog(env, { dlg = 0 }) { catId, folderId ->
            vm.moveFile(f, catId, folderId)
            dlg = 0
        }
    }
    if (dlg == 4) {
        AlertDialog(
            onDismissRequest = { dlg = 0 },
            title = { Text("Remover do aparelho?") },
            text = { Text("O arquivo continua na nuvem e pode ser baixado de novo quando quiser.") },
            confirmButton = { TextButton(onClick = { vm.removeLocalCopy(f); dlg = 0 }) { Text("Remover") } },
            dismissButton = { TextButton(onClick = { dlg = 0 }) { Text("Cancelar") } }
        )
    }
    if (dlg == 5) {
        AlertDialog(
            onDismissRequest = { dlg = 0 },
            title = { Text("Excluir da nuvem?") },
            text = {
                Text(
                    if (f.cloud == 2) "A cópia na nuvem será apagada e, como o arquivo só existe lá, ele some da biblioteca."
                    else "A cópia na nuvem será apagada. A cópia neste aparelho continua."
                )
            },
            confirmButton = { TextButton(onClick = { vm.deleteFromCloud(f); dlg = 0 }) { Text("Excluir") } },
            dismissButton = { TextButton(onClick = { dlg = 0 }) { Text("Cancelar") } }
        )
    }
}

@Composable
fun FolderRow(env: UiEnv, f: FolderEntity, onOpen: (Long?) -> Unit) {
    val vm = env.vm
    var menu by remember { mutableStateOf(false) }
    var dlg by remember { mutableIntStateOf(0) }

    Row(
        Modifier.fillMaxWidth().glass(16.dp).clip(RoundedCornerShape(16.dp))
            .clickable { onOpen(f.id) }.padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BubbleIcon(iconFor(f.icon), 38.dp, f.colorIdx)
        Spacer(Modifier.width(10.dp))
        Text(f.name, Modifier.weight(1f), color = V.Navy, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Box {
            IconButton(onClick = { menu = true }) {
                Icon(Icons.Default.MoreVert, contentDescription = "Opções", tint = V.NavySoft)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Editar") }, onClick = { menu = false; dlg = 1 })
                DropdownMenuItem(text = { Text("Excluir") }, onClick = { menu = false; dlg = 2 })
            }
        }
    }

    if (dlg == 1) {
        CustomizeDialog(
            title = "Editar pasta",
            initialName = f.name,
            initialIcon = f.icon,
            initialColor = f.colorIdx,
            showPrivate = false,
            onSave = { name, icon, color, _ ->
                vm.updateFolder(f, name, icon, color)
                dlg = 0
            },
            onDismiss = { dlg = 0 }
        )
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
fun Browser(
    env: UiEnv,
    files: List<FileEntity>,
    catId: Long,
    folderId: Long?,
    onOpenFolder: (Long?) -> Unit,
    onExit: () -> Unit
) {
    val vm = env.vm
    val busy by vm.importing.collectAsStateWithLifecycle()
    val cur = env.folders.firstOrNull { it.id == folderId }
    val catName = env.catName(catId)
    var sort by rememberSaveable { mutableIntStateOf(0) }
    var extF by rememberSaveable { mutableStateOf("") }
    var newDlg by remember { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) vm.importFiles(uris, catId, folderId)
    }

    val here = files.filter { it.categoryId == catId && it.folderId == folderId }
    val exts = here.map { it.ext }.filter { it.isNotEmpty() }.distinct().sorted()
    val filtered = here.filter { extF.isEmpty() || it.ext == extF }
    val shown = when (sort) {
        0 -> filtered.sortedBy { it.name.lowercase() }
        1 -> filtered.sortedByDescending { it.importedAt }
        else -> filtered.sortedByDescending { it.size }
    }
    val subs = env.folders.filter { it.categoryId == catId && it.parentId == folderId }
        .sortedBy { it.name.lowercase() }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { if (cur != null) onOpenFolder(cur.parentId) else onExit() }) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Voltar", tint = V.Navy)
            }
            Column(Modifier.weight(1f)) {
                Text(
                    cur?.name ?: catName,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = V.Navy,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (cur != null) Text(catName, color = V.NavySoft, fontSize = 12.sp)
            }
            IconButton(onClick = { newDlg = true }) {
                Icon(Icons.Default.CreateNewFolder, contentDescription = "Nova pasta", tint = V.Blue)
            }
            Box {
                IconButton(onClick = { sortMenu = true }) {
                    Icon(Icons.Default.Sort, contentDescription = "Ordenar", tint = V.Blue)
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
                for (e in exts) {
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
                items(subs, key = { "d" + it.id }) { FolderRow(env, it, onOpenFolder) }
                items(shown, key = { it.id }) { FileRow(env, it) }
                if (subs.isEmpty() && shown.isEmpty()) {
                    item { Text("Nada por aqui ainda. Toque em Importar para adicionar arquivos.", color = V.NavySoft) }
                }
            }
            GlossButton(
                text = if (busy) "Importando…" else "Importar",
                icon = Icons.Default.Add,
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
            ) {
                launcher.launch(arrayOf("*/*"))
            }
        }
    }

    if (newDlg) {
        CustomizeDialog(
            title = "Nova pasta",
            initialName = "",
            initialIcon = "folder",
            initialColor = 0,
            showPrivate = false,
            onSave = { name, icon, color, _ ->
                vm.createFolder(name, catId, folderId, icon, color)
                newDlg = false
            },
            onDismiss = { newDlg = false }
        )
    }
}

@Composable
fun FoldersTab(env: UiEnv, onOpen: (Long, Long?) -> Unit) {
    val list = env.folders.filter { f ->
        env.unlocked || env.cats.firstOrNull { it.id == f.categoryId }?.isPrivate != true
    }
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item { ScreenTitle("Pastas") }
        if (list.isEmpty()) {
            item { Text("Nenhuma pasta ainda. Abra uma categoria e toque no ícone de nova pasta.", color = V.NavySoft) }
        }
        items(list, key = { it.id }) { f ->
            Row(
                Modifier.fillMaxWidth().glass(16.dp).clip(RoundedCornerShape(16.dp))
                    .clickable { onOpen(f.categoryId, f.id) }.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BubbleIcon(iconFor(f.icon), 38.dp, f.colorIdx)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(f.name, color = V.Navy)
                    Text(env.catName(f.categoryId), color = V.NavySoft, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
fun FavsScreen(env: UiEnv, files: List<FileEntity>) {
    val favs = files.filter { it.favorite && (env.unlocked || !env.isPriv(it)) }
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item { ScreenTitle("Favoritos") }
        if (favs.isEmpty()) {
            item { Text("Toque na estrela de um arquivo para favoritá-lo.", color = V.NavySoft) }
        }
        items(favs, key = { it.id }) { FileRow(env, it) }
    }
}

@Composable
fun SectionCard(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().glass(18.dp).padding(14.dp)) {
        Text(title, color = V.Navy, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        content()
    }
}

@Composable
fun SettingRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BubbleIcon(icon, 36.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = V.Navy)
            Text(subtitle, color = V.NavySoft, fontSize = 12.sp)
        }
    }
}

@Composable
fun SettingsTab(env: UiEnv, files: List<FileEntity>) {
    val vm = env.vm
    var step by remember { mutableIntStateOf(0) }
    var cloudDlg by remember { mutableStateOf(false) }
    val cloudStatus by vm.cloudStatus.collectAsStateWithLifecycle()
    LaunchedEffect(env.cloudOn) { if (env.cloudOn) cloudDlg = false }
    val total = files.sumOf { it.size }
    val stamp = remember { SimpleDateFormat("yyyyMMdd", Locale.US).format(Date()) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) vm.exportBackup(uri)
    }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.restoreBackup(uri)
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenTitle("Ajustes")
        SectionCard("Segurança") {
            if (!env.hasPin) {
                SettingRow(Icons.Default.Lock, "Definir PIN", "4 dígitos para proteger categorias e arquivos privados") {
                    step = 5
                }
            } else {
                SettingRow(Icons.Default.Security, "Alterar PIN", "Troca o PIN atual") { step = 1 }
                SettingRow(Icons.Default.Lock, "Remover PIN", "Tudo que era privado passa a ser público") { step = 3 }
                SettingRow(Icons.Default.Lock, "Bloquear agora", "Volta a pedir o PIN nos itens privados") { vm.lock() }
            }
        }
        SectionCard("Backup") {
            SettingRow(Icons.Default.Save, "Exportar backup", "Salva um ZIP com a biblioteca inteira") {
                env.guard(true) { exportLauncher.launch("vault-backup-$stamp.zip") }
            }
            SettingRow(Icons.Default.Restore, "Restaurar backup", "Substitui a biblioteca atual pelo conteúdo do ZIP") {
                step = 6
            }
        }
        SectionCard("Nuvem") {
            if (!env.cloudOn) {
                SettingRow(Icons.Default.Cloud, "Conectar nuvem", "Backblaze B2: guarda e sincroniza seus arquivos") {
                    vm.cloudStatus.value = ""
                    cloudDlg = true
                }
            } else {
                SettingRow(Icons.Default.Sync, "Sincronizar agora", "Traz da nuvem os arquivos novos") {
                    vm.syncFromCloud()
                }
                SettingRow(Icons.Default.Cloud, "Desconectar nuvem", "Apaga as chaves deste aparelho (a nuvem não é afetada)") {
                    step = 7
                }
            }
            if (cloudStatus.isNotEmpty()) {
                Text(
                    cloudStatus,
                    color = if (cloudStatus.startsWith("Erro")) V.Danger else V.NavySoft,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            Text(
                "Arquivos privados ainda não vão para a nuvem.",
                color = V.NavySoft,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        SectionCard("Biblioteca") {
            Text("${files.size} arquivos · ${fmtSize(total)}", color = V.NavySoft)
        }
        SectionCard("Sobre") {
            Text("VAULT 0.4 · tudo fica salvo só neste aparelho.", color = V.NavySoft)
        }
        Spacer(Modifier.height(16.dp))
    }

    if (step == 1) {
        PinDialog(vm, "Digite o PIN atual", { step = 2 }, { step = 0 })
    }
    if (step == 2 || step == 5) {
        SetPinDialog(vm, { step = 0 }, { step = 0 })
    }
    if (step == 3) {
        PinDialog(vm, "Digite o PIN", { step = 4 }, { step = 0 })
    }
    if (step == 4) {
        AlertDialog(
            onDismissRequest = { step = 0 },
            title = { Text("Remover PIN?") },
            text = { Text("Categorias e arquivos privados voltam a ser públicos.") },
            confirmButton = { TextButton(onClick = { vm.removePin(); step = 0 }) { Text("Remover") } },
            dismissButton = { TextButton(onClick = { step = 0 }) { Text("Cancelar") } }
        )
    }
    if (cloudDlg) {
        CloudDialog(
            status = cloudStatus,
            onConnect = { k, s, b, e -> vm.connectCloud(k, s, b, e) },
            onDismiss = { cloudDlg = false }
        )
    }
    if (step == 7) {
        AlertDialog(
            onDismissRequest = { step = 0 },
            title = { Text("Desconectar nuvem?") },
            text = { Text("As chaves são apagadas deste aparelho. Seus arquivos na nuvem continuam lá.") },
            confirmButton = { TextButton(onClick = { vm.disconnectCloud(); step = 0 }) { Text("Desconectar") } },
            dismissButton = { TextButton(onClick = { step = 0 }) { Text("Cancelar") } }
        )
    }
    if (step == 6) {
        AlertDialog(
            onDismissRequest = { step = 0 },
            title = { Text("Restaurar backup?") },
            text = { Text("Isso substitui toda a biblioteca atual pelos dados do backup.") },
            confirmButton = {
                TextButton(onClick = {
                    step = 0
                    restoreLauncher.launch(arrayOf("*/*"))
                }) { Text("Continuar") }
            },
            dismissButton = { TextButton(onClick = { step = 0 }) { Text("Cancelar") } }
        )
    }
}
