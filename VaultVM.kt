package com.vault.app

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

class VaultVM(app: Application) : AndroidViewModel(app) {
    private val dao = VaultDb.get(app).dao()
    private val dir = File(app.filesDir, "vault").apply { mkdirs() }

    val files: StateFlow<List<FileEntity>> =
        dao.files().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val folders: StateFlow<List<FolderEntity>> =
        dao.folders().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val importing = MutableStateFlow(false)

    fun fileOf(f: FileEntity): File = File(dir, f.internalName)

    fun importFiles(uris: List<Uri>, category: String, folderId: Long?) {
        viewModelScope.launch(Dispatchers.IO) {
            importing.value = true
            val cr = getApplication<Application>().contentResolver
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
                            category = category,
                            folderId = folderId,
                            internalName = internal,
                            size = out.length(),
                            importedAt = System.currentTimeMillis()
                        )
                    )
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
            importing.value = false
        }
    }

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

    fun moveFile(f: FileEntity, category: String) {
        viewModelScope.launch(Dispatchers.IO) { dao.updateFile(f.copy(category = category, folderId = null)) }
    }

    fun deleteFile(f: FileEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            fileOf(f).delete()
            dao.deleteFile(f)
        }
    }

    fun createFolder(name: String, category: String, parentId: Long?) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.insertFolder(FolderEntity(name = name, category = category, parentId = parentId))
        }
    }

    fun renameFolder(f: FolderEntity, name: String) {
        viewModelScope.launch(Dispatchers.IO) { dao.updateFolder(f.copy(name = name)) }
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
}
