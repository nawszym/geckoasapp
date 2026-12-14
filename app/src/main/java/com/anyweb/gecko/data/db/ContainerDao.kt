package com.anyweb.gecko.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface ContainerDao {

    @Query("SELECT * FROM containers ORDER BY createdAt ASC")
    fun observeAll(): Flow<List<ContainerEntity>>

    @Query("SELECT * FROM containers ORDER BY createdAt ASC")
    suspend fun all(): List<ContainerEntity>

    @Query("SELECT * FROM containers WHERE id = :id")
    suspend fun getById(id: String): ContainerEntity?

    @Query("SELECT COUNT(*) FROM containers")
    suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM web_apps WHERE containerId = :containerId")
    suspend fun appCount(containerId: String): Int

    @Upsert
    suspend fun upsert(container: ContainerEntity)

    @Query("DELETE FROM containers WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM containers")
    suspend fun clearAll()
}
