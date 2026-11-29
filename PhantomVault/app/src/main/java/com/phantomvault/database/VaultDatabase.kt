package com.phantomvault.database

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

/** Names, MIME types and APK metadata are stored AES-GCM encrypted (Base64) with the Keystore master key. */
@Entity(tableName = "items")
data class ItemEntity(
    @PrimaryKey val id: String,
    val encName: String,
    val encMime: String,
    val kind: String,
    val size: Long,
    val addedAt: Long,
    val folderId: String?,
    val encMeta: String?,
    val hasIcon: Boolean
)

@Entity(tableName = "folders")
data class FolderEntity(
    @PrimaryKey val id: String,
    val encName: String,
    val parentId: String?,
    val createdAt: Long
)

@Dao
interface VaultDao {
    @Query("SELECT * FROM items") fun observeItems(): Flow<List<ItemEntity>>
    @Query("SELECT * FROM folders") fun observeFolders(): Flow<List<FolderEntity>>
    @Query("SELECT * FROM items WHERE id = :id") suspend fun item(id: String): ItemEntity?
    @Query("SELECT * FROM items") suspend fun allItems(): List<ItemEntity>
    @Query("SELECT * FROM folders") suspend fun allFolders(): List<FolderEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putItem(e: ItemEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putFolder(e: FolderEntity)
    @Query("DELETE FROM items WHERE id = :id") suspend fun deleteItem(id: String)
    @Query("DELETE FROM folders WHERE id = :id") suspend fun deleteFolder(id: String)
}

@Database(entities = [ItemEntity::class, FolderEntity::class], version = 1, exportSchema = false)
abstract class VaultDatabase : RoomDatabase() {
    abstract fun dao(): VaultDao

    companion object {
        @Volatile private var instance: VaultDatabase? = null

        fun get(context: Context): VaultDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, VaultDatabase::class.java, "vault.db")
                .build().also { instance = it }
        }
    }
}
