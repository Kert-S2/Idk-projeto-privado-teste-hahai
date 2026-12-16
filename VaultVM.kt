package com.vault.app

import android.app.Application
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class VaultVM(app: Application) : AndroidViewModel(app) {
    private val dao = VaultDb.get(app).dao()
    private val dir = File(app.filesDir, "vault").apply { mkdirs() }
    private val prefs = app.getSharedPreferences("vault_prefs", Context.MODE_PRIVATE)

    val files: StateFlow<List<FileEntity>> =
        dao.files().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val folders: StateFlow<List<FolderEntity>> =
        dao.folders().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val categories: StateFlow<List<CategoryEntity>> =
        dao.categories().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val importing = MutableStateFlow(false)
    val working = MutableStateFlow<String?>(null)
    val unlocked = MutableStateFlow(false)
    val hasPin = MutableStateFlow(prefs.contains("pin_hash"))
    val cloudConnected = MutableStateFlow(prefs.contains("cloud_key_id"))
    val cloudStatus = MutableStateFlow("")
    val pendingShare = MutableStateFlow<List<Uri>>(emptyList())
    val toast = MutableSharedFlow<String>(extraBufferCapacity = 8)

    private var fails = 0
    private var blockedUntil = 0L

    init {
        viewModelScope.launch(Dispatchers.IO) {
            if (dao.categoryCount() == 0) seedCategories()
        }
    }

    private suspend fun seedCategories() {
        val defaults = listOf(
            Pair("Roteiros", "movie"),
            Pair("Projetos", "work"),
            Pair("Imagens", "image"),
            Pair("Áudios", "headphones"),
            Pair("Documentos", "description"),
            Pair("Referências", "bookmark")
        )
        defaults.forEachIndexed { i, p ->
            dao.insertCategory(CategoryEntity(name = p.first, icon = p.second, position = i))
        }
    }

    fun fileOf(f: FileEntity): File = File(dir, f.internalName)

    // ---------- PIN ----------

    private fun hash(salt: String, pin: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        return md.digest((salt + pin).toByteArray()).joinToString("") { "%02x".format(it) }
    }

    fun setPin(pin: String) {
        val salt = UUID.randomUUID().toString()
        prefs.edit().putString("pin_salt", salt).putString("pin_hash", hash(salt, pin)).apply()
        hasPin.value = true
        unlocked.value = true
    }

    // 0 = ok, 1 = errado, 2 = bloqueado temporariamente
    fun checkPin(pin: String): Int {
        if (System.currentTimeMillis() < blockedUntil) return 2
        val salt = prefs.getString("pin_salt", null)
        val h = prefs.getString("pin_hash", null)
        if (salt == null || h == null) {
            unlocked.value = true
            return 0
        }
        if (hash(salt, pin) == h) {
            fails = 0
            unlocked.value = true
            return 0
        }
        fails++
        if (fails >= 3) {
            fails = 0
            blockedUntil = System.currentTimeMillis() + 30_000L
            return 2
        }
        return 1
    }

    fun removePin() {
        prefs.edit().remove("pin_salt").remove("pin_hash").apply()
        hasPin.value = false
        viewModelScope.launch(Dispatchers.IO) {
            dao.unprivateFiles()
            dao.unprivateCategories()
        }
    }

    fun lock() {
        unlocked.value = false
    }

    // ---------- Importação ----------

    fun importFiles(uris: List<Uri>, categoryId: Long, folderId: Long?) {
        viewModelScope.launch(Dispatchers.IO) {
            importing.value = true
            val cr = getApplication<Application>().contentResolver
            var ok = 0
            for (u in uris) {
                try {
                    var name = "arquivo"
                    cr.query(u, null, null, null, null)?.use { c ->
                        if (c.moveToFirst()) {
                            val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (i >= 0) {
                                val n = c.getString(i)
                                if (!n.isNullOrBlank()) name = n
                            }
                        }
                    }
                    val ext = name.substringAfterLast('.', "").lowercase()
                    val internal = UUID.randomUUID().toString() + (if (ext.isNotEmpty()) ".$ext" else "")
                    val out = File(dir, internal)
                    cr.openInputStream(u)?.use { input ->
                        out.outputStream().use { output -> input.copyTo(output) }
                    }
                    dao.insertFile(
                        FileEntity(
                            name = name,
                            ext = ext,
                            categoryId = categoryId,
                            folderId = folderId,
                            internalName = internal,
                            size = out.length(),
                            importedAt = System.currentTimeMillis()
                        )
                    )
                    ok++
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
            importing.value = false
            toast.tryEmit(if (ok == 1) "1 arquivo importado" else "$ok arquivos importados")
        }
    }

    fun importShared(categoryId: Long) {
        val list = pendingShare.value
        pendingShare.value = emptyList()
        if (list.isNotEmpty()) importFiles(list, categoryId, null)
    }

    // ---------- Arquivos ----------

    fun toggleFav(f: FileEntity) {
        viewModelScope.launch(Dispatchers.IO) { dao.updateFile(f.copy(favorite = !f.favorite)) }
    }

    fun touch(f: FileEntity) {
        viewModelScope.launch(Dispatchers.IO) { dao.updateFile(f.copy(lastOpened = System.currentTimeMillis())) }
    }

    fun renameFile(f: FileEntity, newName: String) {
        val full = if (!newName.contains('.') && f.ext.isNotEmpty()) newName + "." + f.ext else newName
        viewModelScope.launch(Dispatchers.IO) { dao.updateFile(f.copy(name = full)) }
    }

    fun moveFile(f: FileEntity, categoryId: Long, folderId: Long?) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.updateFile(f.copy(categoryId = categoryId, folderId = folderId))
        }
    }

    fun setFilePrivate(f: FileEntity, priv: Boolean) {
        viewModelScope.launch(Dispatchers.IO) { dao.updateFile(f.copy(isPrivate = priv)) }
    }

    fun deleteFile(f: FileEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            fileOf(f).delete()
            dao.deleteFile(f)
        }
    }

    // ---------- Pastas ----------

    fun createFolder(name: String, categoryId: Long, parentId: Long?, icon: String, colorIdx: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.insertFolder(
                FolderEntity(name = name, categoryId = categoryId, parentId = parentId, icon = icon, colorIdx = colorIdx)
            )
        }
    }

    fun updateFolder(f: FolderEntity, name: String, icon: String, colorIdx: Int) {
        viewModelScope.launch(Dispatchers.IO) { dao.updateFolder(f.copy(name = name, icon = icon, colorIdx = colorIdx)) }
    }

    fun deleteFolder(f: FolderEntity) {
        viewModelScope.launch(Dispatchers.IO) { removeFolder(f) }
    }

    private suspend fun removeFolder(f: FolderEntity) {
        for (child in dao.childrenOf(f.id)) removeFolder(child)
        for (file in dao.filesIn(f.id)) {
            fileOf(file).delete()
            dao.deleteFile(file)
        }
        dao.deleteFolder(f)
    }

    // ---------- Categorias ----------

    fun createCategory(name: String, priv: Boolean, icon: String, colorIdx: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            val pos = dao.maxPosition() + 1
            dao.insertCategory(
                CategoryEntity(name = name, isPrivate = priv, icon = icon, position = pos, colorIdx = colorIdx)
            )
        }
    }

    fun updateCategory(c: CategoryEntity, name: String, icon: String, colorIdx: Int) {
        viewModelScope.launch(Dispatchers.IO) { dao.updateCategory(c.copy(name = name, icon = icon, colorIdx = colorIdx)) }
    }

    fun moveCategory(c: CategoryEntity, delta: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            val l = categories.value.toMutableList()
            val i = l.indexOfFirst { it.id == c.id }
            val j = i + delta
            if (i < 0 || j < 0 || j >= l.size) return@launch
            val tmp = l[i]
            l[i] = l[j]
            l[j] = tmp
            l.forEachIndexed { idx, cat ->
                if (cat.position != idx) dao.updateCategory(cat.copy(position = idx))
            }
        }
    }

    fun setCatPrivate(c: CategoryEntity, priv: Boolean) {
        viewModelScope.launch(Dispatchers.IO) { dao.updateCategory(c.copy(isPrivate = priv)) }
    }

    fun deleteCategory(c: CategoryEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            for (f in dao.filesInCategory(c.id)) fileOf(f).delete()
            dao.deleteFilesOfCategory(c.id)
            dao.deleteFoldersOfCategory(c.id)
            dao.deleteCategory(c)
        }
    }

    // ---------- Backup ----------

    fun exportBackup(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            working.value = "Exportando backup…"
            try {
                val cr = getApplication<Application>().contentResolver
                val meta = JSONObject()
                meta.put("version", 1)
                meta.put("pin_salt", prefs.getString("pin_salt", null) ?: JSONObject.NULL)
                meta.put("pin_hash", prefs.getString("pin_hash", null) ?: JSONObject.NULL)

                val cats = JSONArray()
                for (c in dao.allCategories()) {
                    val o = JSONObject()
                    o.put("id", c.id)
                    o.put("name", c.name)
                    o.put("isPrivate", c.isPrivate)
                    o.put("icon", c.icon)
                    o.put("position", c.position)
                    o.put("colorIdx", c.colorIdx)
                    cats.put(o)
                }
                meta.put("categories", cats)

                val fol = JSONArray()
                for (f in dao.allFolders()) {
                    val o = JSONObject()
                    o.put("id", f.id)
                    o.put("name", f.name)
                    o.put("categoryId", f.categoryId)
                    o.put("parentId", f.parentId ?: JSONObject.NULL)
                    o.put("icon", f.icon)
                    o.put("colorIdx", f.colorIdx)
                    fol.put(o)
                }
                meta.put("folders", fol)

                val allFiles = dao.allFiles()
                val fil = JSONArray()
                for (f in allFiles) {
                    val o = JSONObject()
                    o.put("id", f.id)
                    o.put("name", f.name)
                    o.put("ext", f.ext)
                    o.put("categoryId", f.categoryId)
                    o.put("folderId", f.folderId ?: JSONObject.NULL)
                    o.put("internalName", f.internalName)
                    o.put("size", f.size)
                    o.put("importedAt", f.importedAt)
                    o.put("favorite", f.favorite)
                    o.put("lastOpened", f.lastOpened)
                    o.put("isPrivate", f.isPrivate)
                    o.put("cloud", f.cloud)
                    fil.put(o)
                }
                meta.put("files", fil)

                val os = cr.openOutputStream(uri, "wt") ?: throw Exception("Sem acesso ao destino")
                os.use { raw ->
                    ZipOutputStream(BufferedOutputStream(raw)).use { zip ->
                        zip.putNextEntry(ZipEntry("meta.json"))
                        zip.write(meta.toString().toByteArray(Charsets.UTF_8))
                        zip.closeEntry()
                        for (f in allFiles) {
                            val file = fileOf(f)
                            if (file.exists()) {
                                zip.putNextEntry(ZipEntry("files/" + f.internalName))
                                file.inputStream().use { it.copyTo(zip) }
                                zip.closeEntry()
                            }
                        }
                    }
                }
                toast.tryEmit("Backup salvo")
            } catch (e: Exception) {
                e.printStackTrace()
                toast.tryEmit("Não foi possível salvar o backup")
            }
            working.value = null
        }
    }

    fun restoreBackup(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            working.value = "Restaurando backup…"
            val app = getApplication<Application>()
            val tmp = File(app.cacheDir, "restore")
            try {
                tmp.deleteRecursively()
                tmp.mkdirs()
                var metaText: String? = null
                val input = app.contentResolver.openInputStream(uri) ?: throw Exception("Sem acesso ao arquivo")
                input.use { raw ->
                    ZipInputStream(BufferedInputStream(raw)).use { z ->
                        var e = z.nextEntry
                        while (e != null) {
                            val n = e.name
                            if (n == "meta.json") {
                                metaText = z.readBytes().toString(Charsets.UTF_8)
                            } else if (n.startsWith("files/") && !e.isDirectory) {
                                val target = File(tmp, File(n).name)
                                target.outputStream().use { o -> z.copyTo(o) }
                            }
                            z.closeEntry()
                            e = z.nextEntry
                        }
                    }
                }
                val mt = metaText ?: throw Exception("Backup inválido")
                val meta = JSONObject(mt)

                val cats = ArrayList<CategoryEntity>()
                val ca = meta.getJSONArray("categories")
                for (i in 0 until ca.length()) {
                    val o = ca.getJSONObject(i)
                    cats.add(
                        CategoryEntity(
                            id = o.getLong("id"),
                            name = o.getString("name"),
                            isPrivate = o.getBoolean("isPrivate"),
                            icon = o.optString("icon", "folder"),
                            position = o.optInt("position", 0),
                            colorIdx = o.optInt("colorIdx", 0)
                        )
                    )
                }
                val fols = ArrayList<FolderEntity>()
                val fa = meta.getJSONArray("folders")
                for (i in 0 until fa.length()) {
                    val o = fa.getJSONObject(i)
                    fols.add(
                        FolderEntity(
                            id = o.getLong("id"),
                            name = o.getString("name"),
                            categoryId = o.getLong("categoryId"),
                            parentId = if (o.isNull("parentId")) null else o.getLong("parentId"),
                            icon = o.optString("icon", "folder"),
                            colorIdx = o.optInt("colorIdx", 0)
                        )
                    )
                }
                val fils = ArrayList<FileEntity>()
                val la = meta.getJSONArray("files")
                for (i in 0 until la.length()) {
                    val o = la.getJSONObject(i)
                    fils.add(
                        FileEntity(
                            id = o.getLong("id"),
                            name = o.getString("name"),
                            ext = o.getString("ext"),
                            categoryId = o.getLong("categoryId"),
                            folderId = if (o.isNull("folderId")) null else o.getLong("folderId"),
                            internalName = o.getString("internalName"),
                            size = o.getLong("size"),
                            importedAt = o.getLong("importedAt"),
                            favorite = o.getBoolean("favorite"),
                            lastOpened = o.optLong("lastOpened", 0),
                            isPrivate = o.getBoolean("isPrivate"),
                            cloud = o.optInt("cloud", 0)
                        )
                    )
                }

                dir.listFiles()?.forEach { it.delete() }
                dao.clearFiles()
                dao.clearFolders()
                dao.clearCategories()
                tmp.listFiles()?.forEach { f ->
                    f.copyTo(File(dir, f.name), overwrite = true)
                }
                dao.putCategories(cats)
                dao.putFolders(fols)
                dao.putFiles(fils)

                if (!meta.isNull("pin_hash") && !meta.isNull("pin_salt")) {
                    prefs.edit()
                        .putString("pin_salt", meta.getString("pin_salt"))
                        .putString("pin_hash", meta.getString("pin_hash"))
                        .apply()
                    hasPin.value = true
                } else {
                    prefs.edit().remove("pin_salt").remove("pin_hash").apply()
                    hasPin.value = false
                }
                unlocked.value = false
                toast.tryEmit("Backup restaurado")
            } catch (e: Exception) {
                e.printStackTrace()
                toast.tryEmit("Não foi possível restaurar este backup")
            }
            tmp.deleteRecursively()
            working.value = null
        }
    }

    // ---------- Nuvem (Backblaze B2 / S3) ----------

    private val manifestKey = "vault/manifest.json"

    private fun cloudKey(f: FileEntity): String = "vault/files/" + f.internalName

    private fun cloudConfig(): CloudConfig? {
        val k = prefs.getString("cloud_key_id", null)
        val s = prefs.getString("cloud_app_key", null)
        val b = prefs.getString("cloud_bucket", null)
        val e = prefs.getString("cloud_endpoint", null)
        if (k.isNullOrBlank() || s.isNullOrBlank() || b.isNullOrBlank() || e.isNullOrBlank()) return null
        return CloudConfig(k, s, b, e)
    }

    fun connectCloud(keyId: String, appKey: String, bucket: String, endpoint: String) {
        viewModelScope.launch(Dispatchers.IO) {
            cloudStatus.value = "Testando conexão…"
            try {
                val cfg = CloudConfig(
                    keyId.filter { !it.isWhitespace() },
                    appKey.filter { !it.isWhitespace() },
                    bucket.filter { !it.isWhitespace() },
                    endpoint.filter { !it.isWhitespace() }
                )
                S3Client(cfg).test()
                prefs.edit()
                    .putString("cloud_key_id", cfg.keyId)
                    .putString("cloud_app_key", cfg.appKey)
                    .putString("cloud_bucket", cfg.bucket)
                    .putString("cloud_endpoint", cfg.endpoint)
                    .apply()
                cloudConnected.value = true
                cloudStatus.value = "Conectado à bucket " + cfg.bucket
                toast.tryEmit("Nuvem conectada")
            } catch (e: Throwable) {
                e.printStackTrace()
                cloudStatus.value = "Erro: " + e.javaClass.simpleName + " - " + (e.message ?: "sem detalhes")
                toast.tryEmit("Não foi possível conectar")
            }
        }
    }

    fun disconnectCloud() {
        prefs.edit()
            .remove("cloud_key_id")
            .remove("cloud_app_key")
            .remove("cloud_bucket")
            .remove("cloud_endpoint")
            .apply()
        cloudConnected.value = false
    }

    private fun isPrivateFile(f: FileEntity): Boolean =
        f.isPrivate || (categories.value.firstOrNull { it.id == f.categoryId }?.isPrivate == true)

    private fun folderPathNames(folderId: Long?): List<String> {
        val all = folders.value
        val names = ArrayList<String>()
        var cur = all.firstOrNull { it.id == folderId }
        var n = 0
        while (cur != null && n < 20) {
            names.add(0, cur.name)
            val pid = cur.parentId
            cur = if (pid == null) null else all.firstOrNull { it.id == pid }
            n++
        }
        return names
    }

    private fun manifestEntry(f: FileEntity): JSONObject {
        val o = JSONObject()
        o.put("id", f.internalName)
        o.put("name", f.name)
        o.put("ext", f.ext)
        o.put("size", f.size)
        o.put("category", categories.value.firstOrNull { it.id == f.categoryId }?.name ?: "")
        val path = JSONArray()
        for (n in folderPathNames(f.folderId)) path.put(n)
        o.put("folderPath", path)
        o.put("favorite", f.favorite)
        o.put("importedAt", f.importedAt)
        o.put("private", false)
        return o
    }

    private fun catEntry(c: CategoryEntity): JSONObject {
        val o = JSONObject()
        o.put("name", c.name)
        o.put("icon", c.icon)
        o.put("colorIdx", c.colorIdx)
        o.put("position", c.position)
        o.put("private", false)
        return o
    }

    private fun folderEntry(f: FolderEntity, catName: String): JSONObject {
        val o = JSONObject()
        o.put("category", catName)
        val path = JSONArray()
        for (n in folderPathNames(f.id)) path.put(n)
        o.put("path", path)
        o.put("icon", f.icon)
        o.put("colorIdx", f.colorIdx)
        return o
    }

    private fun folderKey(o: JSONObject): String {
        val sb = StringBuilder(o.optString("category", ""))
        val arr = o.optJSONArray("path")
        if (arr != null) {
            for (i in 0 until arr.length()) sb.append('\u0002').append(arr.getString(i))
        }
        return sb.toString()
    }

    private fun jsonStrings(arr: JSONArray?): List<String> {
        val out = ArrayList<String>()
        if (arr != null) {
            for (i in 0 until arr.length()) out.add(arr.getString(i))
        }
        return out
    }

    private fun updateManifest(
        s3: S3Client,
        addFiles: List<JSONObject>,
        removeFiles: List<String>,
        addCats: List<JSONObject> = emptyList(),
        addFolders: List<JSONObject> = emptyList(),
        removeCats: List<String> = emptyList()
    ) {
        val cur = s3.getBytes(manifestKey)
        val root = if (cur == null) JSONObject() else JSONObject(String(cur, Charsets.UTF_8))
        root.put("format", "vault-manifest")
        root.put("version", 2)

        val fm = LinkedHashMap<String, JSONObject>()
        val fa = root.optJSONArray("files")
        if (fa != null) {
            for (i in 0 until fa.length()) {
                val o = fa.getJSONObject(i)
                fm[o.getString("id")] = o
            }
        }
        for (id in removeFiles) fm.remove(id)
        for (e in addFiles) fm[e.getString("id")] = e

        val cm = LinkedHashMap<String, JSONObject>()
        val ca = root.optJSONArray("categories")
        if (ca != null) {
            for (i in 0 until ca.length()) {
                val o = ca.getJSONObject(i)
                cm[o.getString("name")] = o
            }
        }
        for (n in removeCats) cm.remove(n)
        for (e in addCats) cm[e.getString("name")] = e

        val gm = LinkedHashMap<String, JSONObject>()
        val ga = root.optJSONArray("folders")
        if (ga != null) {
            for (i in 0 until ga.length()) {
                val o = ga.getJSONObject(i)
                if (!removeCats.contains(o.optString("category", ""))) gm[folderKey(o)] = o
            }
        }
        for (e in addFolders) gm[folderKey(e)] = e

        val fo = JSONArray()
        for (o in fm.values) fo.put(o)
        val co = JSONArray()
        for (o in cm.values) co.put(o)
        val go = JSONArray()
        for (o in gm.values) go.put(o)
        root.put("files", fo)
        root.put("categories", co)
        root.put("folders", go)
        root.put("updatedAt", System.currentTimeMillis())
        s3.putBytes(manifestKey, root.toString().toByteArray(Charsets.UTF_8))
    }

    fun uploadToCloud(f: FileEntity) {
        if (isPrivateFile(f)) {
            toast.tryEmit("Arquivos privados ainda não podem ir para a nuvem")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            working.value = "Enviando para a nuvem…"
            try {
                val cfg = cloudConfig() ?: throw Exception("Nuvem não conectada")
                val file = fileOf(f)
                if (!file.exists()) throw Exception("Arquivo não está neste aparelho")
                val s3 = S3Client(cfg)
                s3.putFile(cloudKey(f), file)
                updateManifest(s3, listOf(manifestEntry(f)), emptyList())
                val cur = dao.fileById(f.id)
                if (cur != null) dao.updateFile(cur.copy(cloud = 1))
                toast.tryEmit("Enviado para a nuvem")
            } catch (e: Exception) {
                e.printStackTrace()
                toast.tryEmit("Falha ao enviar: " + e.message)
            }
            working.value = null
        }
    }

    fun uploadCategoryToCloud(c: CategoryEntity) {
        if (c.isPrivate) {
            toast.tryEmit("Categorias privadas ainda não podem ir para a nuvem")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            working.value = "Preparando envio…"
            var ok = 0
            var fail = 0
            var skipped = 0
            try {
                val cfg = cloudConfig() ?: throw Exception("Nuvem não conectada")
                val s3 = S3Client(cfg)
                val inCat = dao.filesInCategory(c.id)
                val candidates = inCat.filter { !it.isPrivate }
                skipped = inCat.size - candidates.size
                val todo = candidates.filter { it.cloud == 0 && fileOf(it).exists() }
                var i = 0
                for (f in todo) {
                    i++
                    working.value = "Enviando " + i + " de " + todo.size + "…"
                    try {
                        s3.putFile(cloudKey(f), fileOf(f))
                        val cur = dao.fileById(f.id)
                        if (cur != null) dao.updateFile(cur.copy(cloud = 1))
                        ok++
                    } catch (e: Exception) {
                        e.printStackTrace()
                        fail++
                    }
                }
                working.value = "Atualizando a lista na nuvem…"
                val entries = ArrayList<JSONObject>()
                for (f in dao.filesInCategory(c.id)) {
                    if (!f.isPrivate && f.cloud > 0) entries.add(manifestEntry(f))
                }
                val fe = ArrayList<JSONObject>()
                for (fo in folders.value) {
                    if (fo.categoryId == c.id) fe.add(folderEntry(fo, c.name))
                }
                updateManifest(s3, entries, emptyList(), listOf(catEntry(c)), fe)
                var msg = "Categoria enviada: " + ok + " arquivo(s)"
                if (fail > 0) msg += ", " + fail + " com falha"
                if (skipped > 0) msg += ", " + skipped + " privado(s) não enviado(s)"
                toast.tryEmit(msg)
            } catch (e: Exception) {
                e.printStackTrace()
                toast.tryEmit("Falha ao enviar a categoria: " + e.message)
            }
            working.value = null
        }
    }

    fun downloadFromCloud(f: FileEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            working.value = "Baixando da nuvem…"
            try {
                val cfg = cloudConfig() ?: throw Exception("Nuvem não conectada")
                S3Client(cfg).getToFile(cloudKey(f), fileOf(f))
                val cur = dao.fileById(f.id)
                if (cur != null) dao.updateFile(cur.copy(cloud = 1, size = fileOf(f).length()))
                toast.tryEmit("Arquivo baixado")
            } catch (e: Exception) {
                e.printStackTrace()
                toast.tryEmit("Falha ao baixar: " + e.message)
            }
            working.value = null
        }
    }

    fun downloadCategory(c: CategoryEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            working.value = "Preparando download…"
            var ok = 0
            var fail = 0
            try {
                val cfg = cloudConfig() ?: throw Exception("Nuvem não conectada")
                val s3 = S3Client(cfg)
                val todo = dao.filesInCategory(c.id).filter { it.cloud == 2 }
                var i = 0
                for (f in todo) {
                    i++
                    working.value = "Baixando " + i + " de " + todo.size + "…"
                    try {
                        s3.getToFile(cloudKey(f), fileOf(f))
                        val cur = dao.fileById(f.id)
                        if (cur != null) dao.updateFile(cur.copy(cloud = 1, size = fileOf(f).length()))
                        ok++
                    } catch (e: Exception) {
                        e.printStackTrace()
                        fail++
                    }
                }
                var msg = ok.toString() + " arquivo(s) baixado(s)"
                if (fail > 0) msg += ", " + fail + " com falha"
                toast.tryEmit(msg)
            } catch (e: Exception) {
                e.printStackTrace()
                toast.tryEmit("Falha ao baixar a categoria: " + e.message)
            }
            working.value = null
        }
    }

    fun removeLocalCopy(f: FileEntity) {
        if (f.cloud != 1) return
        viewModelScope.launch(Dispatchers.IO) {
            fileOf(f).delete()
            val cur = dao.fileById(f.id)
            if (cur != null) dao.updateFile(cur.copy(cloud = 2))
            toast.tryEmit("Removido do aparelho. Continua na nuvem.")
        }
    }

    fun deleteFromCloud(f: FileEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            working.value = "Apagando da nuvem…"
            try {
                val cfg = cloudConfig() ?: throw Exception("Nuvem não conectada")
                val s3 = S3Client(cfg)
                s3.delete(cloudKey(f))
                updateManifest(s3, emptyList(), listOf(f.internalName))
                val cur = dao.fileById(f.id)
                if (cur != null) {
                    if (cur.cloud == 2) dao.deleteFile(cur) else dao.updateFile(cur.copy(cloud = 0))
                }
                toast.tryEmit("Apagado da nuvem")
            } catch (e: Exception) {
                e.printStackTrace()
                toast.tryEmit("Falha ao apagar da nuvem: " + e.message)
            }
            working.value = null
        }
    }

    fun deleteCategoryFromCloud(c: CategoryEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            working.value = "Apagando da nuvem…"
            try {
                val cfg = cloudConfig() ?: throw Exception("Nuvem não conectada")
                val s3 = S3Client(cfg)
                val onCloud = dao.filesInCategory(c.id).filter { it.cloud > 0 }
                val ids = ArrayList<String>()
                var i = 0
                for (f in onCloud) {
                    i++
                    working.value = "Apagando " + i + " de " + onCloud.size + "…"
                    try {
                        s3.delete(cloudKey(f))
                        ids.add(f.internalName)
                        val cur = dao.fileById(f.id)
                        if (cur != null) {
                            if (cur.cloud == 2) dao.deleteFile(cur) else dao.updateFile(cur.copy(cloud = 0))
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
                updateManifest(s3, emptyList(), ids, emptyList(), emptyList(), listOf(c.name))
                toast.tryEmit("Categoria apagada da nuvem")
            } catch (e: Exception) {
                e.printStackTrace()
                toast.tryEmit("Falha ao apagar da nuvem: " + e.message)
            }
            working.value = null
        }
    }

    private suspend fun ensureFolderPath(catId: Long, path: List<String>, lastIcon: String, lastColor: Int): Long? {
        var parent: Long? = null
        for ((idx, nm) in path.withIndex()) {
            val last = idx == path.size - 1
            val fo = dao.folderByName(catId, nm, parent)
            parent = fo?.id ?: dao.insertFolder(
                FolderEntity(
                    name = nm,
                    categoryId = catId,
                    parentId = parent,
                    icon = if (last) lastIcon else "folder",
                    colorIdx = if (last) lastColor else 0
                )
            )
        }
        return parent
    }

    private suspend fun ensureCategory(name: String, icon: String, colorIdx: Int, position: Int): Long {
        val cat = dao.categoryByName(name)
        if (cat != null) return cat.id
        return dao.insertCategory(
            CategoryEntity(name = name, icon = icon, position = position, colorIdx = colorIdx)
        )
    }

    fun syncFromCloud() {
        viewModelScope.launch(Dispatchers.IO) {
            working.value = "Sincronizando…"
            try {
                val cfg = cloudConfig() ?: throw Exception("Nuvem não conectada")
                val data = S3Client(cfg).getBytes(manifestKey)
                if (data == null) {
                    toast.tryEmit("Ainda não há nada na nuvem")
                } else {
                    val root = JSONObject(String(data, Charsets.UTF_8))
                    var added = 0

                    val ca = root.optJSONArray("categories")
                    if (ca != null) {
                        for (i in 0 until ca.length()) {
                            val o = ca.getJSONObject(i)
                            ensureCategory(
                                o.getString("name"),
                                o.optString("icon", "folder"),
                                o.optInt("colorIdx", 0),
                                o.optInt("position", dao.maxPosition() + 1)
                            )
                        }
                    }
                    val ga = root.optJSONArray("folders")
                    if (ga != null) {
                        for (i in 0 until ga.length()) {
                            val o = ga.getJSONObject(i)
                            val catId = ensureCategory(o.getString("category"), "folder", 0, dao.maxPosition() + 1)
                            val path = jsonStrings(o.optJSONArray("path"))
                            if (path.isNotEmpty()) {
                                ensureFolderPath(catId, path, o.optString("icon", "folder"), o.optInt("colorIdx", 0))
                            }
                        }
                    }

                    val arr = root.optJSONArray("files") ?: JSONArray()
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        val id = o.getString("id")
                        val ex = dao.fileByInternal(id)
                        if (ex != null) {
                            if (ex.cloud == 0) dao.updateFile(ex.copy(cloud = 1))
                        } else {
                            val catName = o.optString("category", "").ifBlank { "Importados" }
                            val catId = ensureCategory(catName, "folder", 0, dao.maxPosition() + 1)
                            val path = jsonStrings(o.optJSONArray("folderPath"))
                            val parent = if (path.isEmpty()) null else ensureFolderPath(catId, path, "folder", 0)
                            dao.insertFile(
                                FileEntity(
                                    name = o.getString("name"),
                                    ext = o.optString("ext", ""),
                                    categoryId = catId,
                                    folderId = parent,
                                    internalName = id,
                                    size = o.optLong("size", 0),
                                    importedAt = o.optLong("importedAt", System.currentTimeMillis()),
                                    favorite = o.optBoolean("favorite", false),
                                    isPrivate = false,
                                    cloud = 2
                                )
                            )
                            added++
                        }
                    }
                    toast.tryEmit(if (added == 0) "Tudo em dia" else added.toString() + " arquivo(s) novo(s) da nuvem")
                }
            } catch (e: Exception) {
                e.printStackTrace()
                toast.tryEmit("Falha ao sincronizar: " + e.message)
            }
            working.value = null
        }
    }
}
