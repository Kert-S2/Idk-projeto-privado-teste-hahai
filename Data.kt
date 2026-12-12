package com.vault.app

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "folders")
data class FolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val category: String,
    val parentId: Long?
)

@Entity(tableName = "files")
data class FileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val ext: String,
    val category: String,
    val folderId: Long?,
    val internalName: String,
    val size: Long,
    val importedAt: Long,
    val favorite: Boolean = false,
    val lastOpened: Long = 0
)

@Dao
interface VaultDao {
    @Query("SELECT * FROM files ORDER BY importedAt DESC")
    fun files(): Flow<List<FileEntity>>

    @Query("SELECT * FROM folders ORDER BY name COLLATE NOCASE")
    fun folders(): Flow<List<FolderEntity>>

    @Insert
    suspend fun insertFile(f: FileEntity): Long

    @Insert
    suspend fun insertFolder(f: FolderEntity): Long

    @Update
    suspend fun updateFile(f: FileEntity)

    @Update
    suspend fun updateFolder(f: FolderEntity)

    @Delete
    suspend fun deleteFile(f: FileEntity)

    @Delete
    suspend fun deleteFolder(f: FolderEntity)

    @Query("SELECT * FROM files WHERE folderId = :id")
    suspend fun filesIn(id: Long): List<FileEntity>

    @Query("SELECT * FROM folders WHERE parentId = :id")
    suspend fun childrenOf(id: Long): List<FolderEntity>
}

@Database(entities = [FileEntity::class, FolderEntity::class], version = 1, exportSchema = false)
abstract class VaultDb : RoomDatabase() {
    abstract fun dao(): VaultDao

    companion object {
        @Volatile
        private var instance: VaultDb? = null

        fun get(context: Context): VaultDb {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    VaultDb::class.java,
                    "vault.db"
                ).build().also { instance = it }
            }
        }
    }
}
