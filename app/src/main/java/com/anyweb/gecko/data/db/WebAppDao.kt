package com.anyweb.gecko.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface WebAppDao {

    @Query("SELECT * FROM web_apps ORDER BY sortOrder ASC, createdAt ASC")
    fun observeAll(): Flow<List<WebAppEntity>>

    @Query("SELECT * FROM web_apps WHERE id = :id")
    fun observeById(id: Long): Flow<WebAppEntity?>

    @Query("SELECT * FROM web_apps WHERE id = :id")
    suspend fun getById(id: Long): WebAppEntity?

    @Query("SELECT * FROM web_apps WHERE containerId = :containerId ORDER BY sortOrder ASC, createdAt ASC")
    suspend fun getByContainer(containerId: String): List<WebAppEntity>

    @Query("SELECT * FROM web_apps ORDER BY sortOrder ASC, createdAt ASC")
    suspend fun getAll(): List<WebAppEntity>

    @Query("SELECT COALESCE(MAX(sortOrder), 0) FROM web_apps")
    suspend fun maxSortOrder(): Int

    @Insert
    suspend fun insert(app: WebAppEntity): Long

    @Update
    suspend fun update(app: WebAppEntity)

    @Query("DELETE FROM web_apps WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("UPDATE web_apps SET lastLaunchedAt = :timestamp WHERE id = :id")
    suspend fun markLaunched(id: Long, timestamp: Long)

    @Query("UPDATE web_apps SET containerId = :targetContainerId WHERE containerId = :sourceContainerId")
    suspend fun reassignContainer(sourceContainerId: String, targetContainerId: String)

    @Query("DELETE FROM web_apps")
    suspend fun clearAll()
}
