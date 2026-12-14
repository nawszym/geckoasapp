package com.anyweb.gecko.data.repo

import androidx.room.withTransaction
import com.anyweb.gecko.data.db.AnyWebDatabase
import com.anyweb.gecko.data.db.ContainerEntity
import com.anyweb.gecko.data.db.ExtensionEntity
import com.anyweb.gecko.data.db.WebAppEntity
import kotlinx.coroutines.flow.Flow

class WebAppRepository(private val database: AnyWebDatabase) {

    private val webAppDao = database.webAppDao()
    private val containerDao = database.containerDao()
    private val extensionDao = database.extensionDao()

    val webApps: Flow<List<WebAppEntity>> = webAppDao.observeAll()
    val containers: Flow<List<ContainerEntity>> = containerDao.observeAll()
    val extensions: Flow<List<ExtensionEntity>> = extensionDao.observeAll()

    fun observeWebApp(id: Long): Flow<WebAppEntity?> = webAppDao.observeById(id)

    suspend fun ensureSeeded() {
        if (containerDao.count() == 0) {
            containerDao.upsert(
                ContainerEntity(
                    id = DEFAULT_CONTAINER_ID,
                    name = "Home",
                    colorArgb = DEFAULT_CONTAINER_COLOR,
                ),
            )
        }
    }

    suspend fun container(id: String): ContainerEntity? = containerDao.getById(id)

    suspend fun allContainers(): List<ContainerEntity> =
        database.withTransaction { containerDao.all() }

    suspend fun saveContainer(container: ContainerEntity) = containerDao.upsert(container)

    /**
     * Deletes a container only when it is empty; callers must move web apps first.
     * Returns false when the container still holds apps.
     */
    suspend fun deleteContainer(id: String): Boolean {
        if (containerDao.appCount(id) > 0) return false
        if (containerDao.count() <= 1) return false
        containerDao.delete(id)
        return true
    }

    suspend fun containerAppCount(id: String): Int = containerDao.appCount(id)

    suspend fun moveApps(sourceContainerId: String, targetContainerId: String) =
        webAppDao.reassignContainer(sourceContainerId, targetContainerId)

    suspend fun webApp(id: Long): WebAppEntity? = webAppDao.getById(id)

    suspend fun allWebApps(): List<WebAppEntity> = webAppDao.getAll()

    suspend fun save(app: WebAppEntity): Long {
        return if (app.id == 0L) {
            webAppDao.insert(app.copy(sortOrder = webAppDao.maxSortOrder() + 1))
        } else {
            webAppDao.update(app)
            app.id
        }
    }

    suspend fun delete(app: WebAppEntity) = webAppDao.delete(app.id)

    suspend fun markLaunched(id: Long) = webAppDao.markLaunched(id, System.currentTimeMillis())

    suspend fun allExtensions(): List<ExtensionEntity> = extensionDao.getAll()

    suspend fun extension(extensionId: String): ExtensionEntity? = extensionDao.getById(extensionId)

    suspend fun saveExtension(extension: ExtensionEntity) = extensionDao.upsert(extension)

    suspend fun deleteExtension(extensionId: String) = extensionDao.delete(extensionId)

    /** Atomically replaces all stored data, used by backup restore. */
    suspend fun replaceAll(
        containers: List<ContainerEntity>,
        apps: List<WebAppEntity>,
        extensions: List<ExtensionEntity>,
    ) {
        database.withTransaction {
            webAppDao.clearAll()
            extensionDao.clearAll()
            containerDao.clearAll()
            containers.forEach { containerDao.upsert(it) }
            apps.forEach { webAppDao.insert(it) }
            extensions.forEach { extensionDao.upsert(it) }
        }
    }

    companion object {
        const val DEFAULT_CONTAINER_ID = "default"
        const val DEFAULT_CONTAINER_COLOR = 0xFF1F6F4A.toInt()
    }
}
