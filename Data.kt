package com.vault.app

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val isPrivate: Boolean = false,
    val icon: String = "folder",
    val position: Int = 0
)

@Entity(tableName = "folders")
data class FolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val categoryId: Long,
    val parentId: Long?
)

@Entity(tableName = "files")
data class FileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val ext: String,
    val categoryId: Long,
    val folderId: Long?,
    val internalName: String,
    val size: Long,
    val importedAt: Long,
    val favorite: Boolean = false,
    val lastOpened: Long = 0,
    val isPrivate: Boolean = false
)

@Dao
interface VaultDao {
    @Query("SELECT * FROM files ORDER BY importedAt DESC")
    fun files(): Flow<List<FileEntity>>

    @Query("SELECT * FROM folders ORDER BY name COLLATE NOCASE")
    fun folders(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM categories ORDER BY position, id")
    fun categories(): Flow<List<CategoryEntity>>

    @Query("SELECT COUNT(*) FROM categories")
    suspend fun categoryCount(): Int

    @Query("SELECT COALESCE(MAX(position), 0) FROM categories")
    suspend fun maxPosition(): Int

    @Insert
    suspend fun insertFile(f: FileEntity): Long

    @Insert
    suspend fun insertFolder(f: FolderEntity): Long

    @Insert
    suspend fun insertCategory(c: CategoryEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putFiles(l: List<FileEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putFolders(l: List<FolderEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putCategories(l: List<CategoryEntity>)

    @Update
    suspend fun updateFile(f: FileEntity)

    @Update
    suspend fun updateFolder(f: FolderEntity)

    @Update
    suspend fun updateCategory(c: CategoryEntity)

    @Delete
    suspend fun deleteFile(f: FileEntity)

    @Delete
    suspend fun deleteFolder(f: FolderEntity)

    @Delete
    suspend fun deleteCategory(c: CategoryEntity)

    @Query("SELECT * FROM files")
    suspend fun allFiles(): List<FileEntity>

    @Query("SELECT * FROM folders")
    suspend fun allFolders(): List<FolderEntity>

    @Query("SELECT * FROM categories")
    suspend fun allCategories(): List<CategoryEntity>

    @Query("SELECT * FROM files WHERE folderId = :id")
    suspend fun filesIn(id: Long): List<FileEntity>

    @Query("SELECT * FROM files WHERE categoryId = :id")
    suspend fun filesInCategory(id: Long): List<FileEntity>

    @Query("SELECT * FROM folders WHERE parentId = :id")
    suspend fun childrenOf(id: Long): List<FolderEntity>

    @Query("DELETE FROM files WHERE categoryId = :id")
    suspend fun deleteFilesOfCategory(id: Long)

    @Query("DELETE FROM folders WHERE categoryId = :id")
    suspend fun deleteFoldersOfCategory(id: Long)

    @Query("DELETE FROM files")
    suspend fun clearFiles()

    @Query("DELETE FROM folders")
    suspend fun clearFolders()

    @Query("DELETE FROM categories")
    suspend fun clearCategories()

    @Query("UPDATE files SET isPrivate = 0")
    suspend fun unprivateFiles()

    @Query("UPDATE categories SET isPrivate = 0")
    suspend fun unprivateCategories()
}

@Database(
    entities = [FileEntity::class, FolderEntity::class, CategoryEntity::class],
    version = 2,
    exportSchema = false
)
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
                ).fallbackToDestructiveMigration().build().also { instance = it }
            }
        }
    }
}
