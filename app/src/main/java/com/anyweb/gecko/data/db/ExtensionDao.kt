package com.anyweb.gecko.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface ExtensionDao {

    @Query("SELECT * FROM extensions ORDER BY installedAt ASC")
    fun observeAll(): Flow<List<ExtensionEntity>>

    @Query("SELECT * FROM extensions ORDER BY installedAt ASC")
    suspend fun getAll(): List<ExtensionEntity>

    @Query("SELECT * FROM extensions WHERE extensionId = :extensionId")
    suspend fun getById(extensionId: String): ExtensionEntity?

    @Upsert
    suspend fun upsert(extension: ExtensionEntity)

    @Query("DELETE FROM extensions WHERE extensionId = :extensionId")
    suspend fun delete(extensionId: String)

    @Query("DELETE FROM extensions")
    suspend fun clearAll()
}
