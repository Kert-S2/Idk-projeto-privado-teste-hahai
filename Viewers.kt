package com.vault.app

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.media.MediaPlayer
import android.os.ParcelFileDescriptor
import android.webkit.MimeTypeMap
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipInputStream

fun viewerKind(ext: String): String = when (ext) {
    "pdf" -> "pdf"
    "png", "jpg", "jpeg", "webp", "gif", "bmp" -> "image"
    "mp3", "wav", "m4a", "ogg", "aac", "flac" -> "audio"
    "mp4", "3gp", "webm", "mkv" -> "video"
    "txt", "md", "csv", "rtf", "html", "htm", "json", "xml", "log" -> "text"
    "docx" -> "docx"
    else -> ""
}

fun openExternal(ctx: Context, f: FileEntity, vm: VaultVM) {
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

@Composable
fun ViewerScreen(vm: VaultVM, f: FileEntity, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val file = vm.fileOf(f)
    Column(Modifier.fillMaxSize().background(Color(0xFFEAF7FF))) {
        Row(
            Modifier.fillMaxWidth().background(Color(0xF2FFFFFF)).padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Voltar", tint = V.Navy)
            }
            Text(
                f.name,
                Modifier.weight(1f),
                color = V.Navy,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            IconButton(onClick = { openExternal(ctx, f, vm) }) {
                Icon(Icons.Default.OpenInNew, contentDescription = "Abrir em outro app", tint = V.Blue)
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (viewerKind(f.ext)) {
                "pdf" -> PdfViewer(file)
                "image" -> ImageViewer(file)
                "audio" -> AudioViewer(file)
                "video" -> VideoViewer(file)
                "text" -> TextViewer(file, false)
                "docx" -> TextViewer(file, true)
                else -> ViewerMessage("Sem visualizador para este formato.")
            }
        }
    }
}

@Composable
fun ViewerMessage(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text, color = V.NavySoft, textAlign = TextAlign.Center, modifier = Modifier.padding(24.dp))
    }
}

// ---------------- PDF ----------------

class PdfHolder(file: File) {
    private val pfd: ParcelFileDescriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    private val renderer: PdfRenderer = PdfRenderer(pfd)
    val count: Int = renderer.pageCount

    fun render(index: Int, width: Int): Bitmap = synchronized(this) {
        val page = renderer.openPage(index)
        try {
            val w = width.coerceAtLeast(100)
            val h = (w.toFloat() * page.height / page.width).toInt().coerceAtLeast(1)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            bmp.eraseColor(android.graphics.Color.WHITE)
            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            bmp
        } finally {
            page.close()
        }
    }

    fun close() {
        synchronized(this) {
            try {
                renderer.close()
                pfd.close()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}

@Composable
fun PdfViewer(file: File) {
    val holder = remember(file) {
        try {
            PdfHolder(file)
        } catch (e: Exception) {
            null
        }
    }
    DisposableEffect(holder) { onDispose { holder?.close() } }
    if (holder == null) {
        ViewerMessage("Não foi possível abrir este PDF.")
    } else {
        PdfPages(holder)
    }
}

@Composable
fun PdfPages(holder: PdfHolder) {
    var zoom by remember { mutableFloatStateOf(1f) }
    val cfg = LocalConfiguration.current
    val density = LocalDensity.current
    val widthDp = (cfg.screenWidthDp * zoom).dp
    val pagePx = with(density) { widthDp.roundToPx() } - with(density) { 16.dp.roundToPx() }

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().horizontalScroll(rememberScrollState())) {
            LazyColumn(
                Modifier.width(widthDp).fillMaxHeight(),
                contentPadding = PaddingValues(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(holder.count) { i ->
                    val bmp by produceState<Bitmap?>(null, i, pagePx) {
                        value = withContext(Dispatchers.IO) {
                            try {
                                holder.render(i, pagePx)
                            } catch (e: Exception) {
                                null
                            }
                        }
                    }
                    val b = bmp
                    if (b != null) {
                        Image(
                            b.asImageBitmap(),
                            contentDescription = null,
                            modifier = Modifier.fillMaxWidth(),
                            contentScale = ContentScale.FillWidth
                        )
                    } else {
                        Box(
                            Modifier.fillMaxWidth().height(320.dp).background(Color.White),
                            contentAlignment = Alignment.Center
                        ) { CircularProgressIndicator() }
                    }
                }
            }
        }
        Row(
            Modifier.align(Alignment.BottomCenter).padding(12.dp).glass(24.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { zoom = (zoom - 0.5f).coerceAtLeast(1f) }) {
                Icon(Icons.Default.Remove, contentDescription = "Diminuir zoom", tint = V.Blue)
            }
            Text("${(zoom * 100).toInt()}%", color = V.Navy)
            IconButton(onClick = { zoom = (zoom + 0.5f).coerceAtMost(2f) }) {
                Icon(Icons.Default.Add, contentDescription = "Aumentar zoom", tint = V.Blue)
            }
        }
    }
}

// ---------------- Imagem ----------------

fun decodeSampled(file: File, max: Int): Bitmap? {
    val o = BitmapFactory.Options()
    o.inJustDecodeBounds = true
    BitmapFactory.decodeFile(file.path, o)
    var s = 1
    while (o.outWidth / s > max || o.outHeight / s > max) s *= 2
    val o2 = BitmapFactory.Options()
    o2.inSampleSize = s
    return BitmapFactory.decodeFile(file.path, o2)
}

@Composable
fun ImageViewer(file: File) {
    val bmp by produceState<Bitmap?>(null, file) {
        value = withContext(Dispatchers.IO) {
            try {
                decodeSampled(file, 2048)
            } catch (e: Exception) {
                null
            }
        }
    }
    var scale by remember { mutableFloatStateOf(1f) }
    var off by remember { mutableStateOf(Offset.Zero) }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF0B1E2D))
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    scale = (scale * zoom).coerceIn(1f, 6f)
                    off = if (scale <= 1f) Offset.Zero else off + pan
                }
            },
        contentAlignment = Alignment.Center
    ) {
        val b = bmp
        if (b != null) {
            Image(
                b.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize().graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = off.x,
                    translationY = off.y
                ),
                contentScale = ContentScale.Fit
            )
        } else {
            CircularProgressIndicator()
        }
    }
}

// ---------------- Áudio ----------------

fun fmtTime(ms: Int): String = "%d:%02d".format(ms / 60000, (ms / 1000) % 60)

@Composable
fun AudioViewer(file: File) {
    var playing by remember { mutableStateOf(false) }
    var pos by remember { mutableIntStateOf(0) }
    val mp = remember(file) {
        MediaPlayer().apply {
            try {
                setDataSource(file.path)
                prepare()
            } catch (e: Exception) {
                e.printStackTrace()
            }
            setOnCompletionListener {
                playing = false
                pos = 0
            }
        }
    }
    val dur = remember(mp) {
        try {
            mp.duration
        } catch (e: Exception) {
            0
        }
    }
    DisposableEffect(mp) {
        onDispose {
            try {
                mp.release()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
    LaunchedEffect(playing) {
        while (playing) {
            pos = try {
                mp.currentPosition
            } catch (e: Exception) {
                0
            }
            delay(250)
        }
    }
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        BubbleIcon(Icons.Default.MusicNote, 110.dp)
        Spacer(Modifier.height(28.dp))
        Slider(
            value = pos.toFloat(),
            onValueChange = {
                pos = it.toInt()
                try {
                    mp.seekTo(pos)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            },
            valueRange = 0f..maxOf(dur, 1).toFloat()
        )
        Row(Modifier.fillMaxWidth()) {
            Text(fmtTime(pos), color = V.NavySoft, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Text(fmtTime(dur), color = V.NavySoft, fontSize = 12.sp)
        }
        Spacer(Modifier.height(20.dp))
        GlossButton(if (playing) "Pausar" else "Tocar") {
            try {
                if (playing) {
                    mp.pause()
                    playing = false
                } else {
                    mp.start()
                    playing = true
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}

// ---------------- Vídeo ----------------

@Composable
fun VideoViewer(file: File) {
    Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        AndroidView(
            factory = { ctx ->
                VideoView(ctx).apply {
                    val mc = MediaController(ctx)
                    mc.setAnchorView(this)
                    setMediaController(mc)
                    setVideoPath(file.path)
                    setOnPreparedListener { it.start() }
                }
            },
            modifier = Modifier.fillMaxSize(),
            onRelease = { it.stopPlayback() }
        )
    }
}

// ---------------- Texto e DOCX ----------------

private val DOCX_TOKEN = Regex("<w:t(?:\\s[^>]*)?>(.*?)</w:t>|<w:tab/>|<w:br/>", RegexOption.DOT_MATCHES_ALL)

fun unescapeXml(s: String): String =
    s.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&")

fun parseDocx(xml: String): String {
    val sb = StringBuilder()
    for (p in xml.split("</w:p>")) {
        for (m in DOCX_TOKEN.findAll(p)) {
            val v = m.value
            if (v == "<w:tab/>") {
                sb.append('\t')
            } else if (v == "<w:br/>") {
                sb.append('\n')
            } else {
                sb.append(unescapeXml(m.groupValues[1]))
            }
        }
        sb.append('\n')
    }
    return sb.toString().trim()
}

fun readDocx(file: File): String {
    ZipInputStream(file.inputStream().buffered()).use { z ->
        var e = z.nextEntry
        while (e != null) {
            if (e.name == "word/document.xml") {
                val xml = z.readBytes().toString(Charsets.UTF_8)
                return parseDocx(xml)
            }
            e = z.nextEntry
        }
    }
    return "Não foi possível ler o conteúdo deste DOCX."
}

fun readPlainText(file: File): String {
    file.bufferedReader().use { r ->
        val buf = CharArray(300_000)
        val n = r.read(buf)
        return if (n <= 0) "" else String(buf, 0, n)
    }
}

@Composable
fun TextViewer(file: File, docx: Boolean) {
    val text by produceState<String?>(null, file) {
        value = withContext(Dispatchers.IO) {
            try {
                if (docx) readDocx(file) else readPlainText(file)
            } catch (e: Exception) {
                "Não foi possível ler este arquivo."
            }
        }
    }
    val t = text
    if (t == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
    } else {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
            if (docx) {
                Text(
                    "Mostrando só o texto. Para ver a formatação completa, use o botão de abrir em outro app.",
                    color = V.NavySoft,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(bottom = 10.dp)
                )
            }
            SelectionContainer {
                Text(t, color = V.Navy, fontSize = 15.sp, lineHeight = 22.sp)
            }
        }
    }
}
