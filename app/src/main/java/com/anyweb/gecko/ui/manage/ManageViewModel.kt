package com.anyweb.gecko.ui.manage

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.anyweb.gecko.R
import com.anyweb.gecko.data.backup.BackupManager
import com.anyweb.gecko.data.db.ContainerEntity
import com.anyweb.gecko.data.db.ExtensionEntity
import com.anyweb.gecko.data.db.UserAgentMode
import com.anyweb.gecko.data.db.WebAppEntity
import com.anyweb.gecko.data.prefs.AppSettings
import com.anyweb.gecko.data.prefs.ThemeMode
import com.anyweb.gecko.data.repo.WebAppRepository
import com.anyweb.gecko.di.AppGraph
import com.anyweb.gecko.engine.AddonManager
import com.anyweb.gecko.engine.GeckoRuntimeManager
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ManageUiState(
    val containers: List<ContainerEntity> = emptyList(),
    val apps: List<WebAppEntity> = emptyList(),
) {
    fun appCount(containerId: String): Int = apps.count { it.containerId == containerId }
}

class ManageViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: WebAppRepository = AppGraph.repository(application)
    private val preferences = AppGraph.preferences(application)
    private val backup = BackupManager(application, repository)
    private val runtime by lazy { GeckoRuntimeManager.get(application) }

    private val _addons = MutableStateFlow<List<AddonManager.Entry>>(emptyList())
    val addons: StateFlow<List<AddonManager.Entry>> = _addons.asStateFlow()

    val pendingBackupAddons: StateFlow<List<ExtensionEntity>> =
        combine(repository.extensions, _addons) { saved, installed ->
            val installedIds = installed.mapTo(mutableSetOf()) { it.id }
            saved.filter { ext ->
                ext.extensionId !in installedIds &&
                    ext.sourceUri?.startsWith("http", ignoreCase = true) == true
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    val settings: StateFlow<AppSettings> = preferences.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppSettings(),
    )

    val state: StateFlow<ManageUiState> =
        combine(repository.containers, repository.webApps) { containers, apps ->
            ManageUiState(containers = containers, apps = apps)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ManageUiState(),
        )

    init {
        refreshAddons()
    }

    fun refreshAddons() {
        AddonManager.list(runtime) { entries -> _addons.value = entries }
    }

    /** Copies a picked .xpi into app storage so Gecko can install it reliably. */
    fun installAddon(uri: Uri, displayName: String?, onResult: (String?) -> Unit) {
        viewModelScope.launch {
            val file = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = File(getApplication<Application>().filesDir, "addons").apply { mkdirs() }
                    val safeName = (displayName ?: "addon-${System.currentTimeMillis()}")
                        .replace(Regex("[^A-Za-z0-9._-]"), "_")
                        .let { if (it.endsWith(".xpi")) it else "$it.xpi" }
                    val dest = File(dir, safeName)
                    getApplication<Application>().contentResolver.openInputStream(uri)
                        ?.use { input -> dest.outputStream().use { output -> input.copyTo(output) } }
                        ?: error("Cannot read the selected file")
                    dest
                }.getOrNull()
            }
            if (file == null) {
                onResult(getApplication<Application>().getString(R.string.manage_addon_read_error))
                return@launch
            }
            AddonManager.installFromFile(runtime, file) { extension ->
                if (extension == null) {
                    onResult(getApplication<Application>().getString(R.string.manage_addon_invalid_file))
                } else {
                    rememberAddon(extension, file.toURI().toString())
                    onResult(null)
                }
                refreshAddons()
            }
        }
    }

    fun installAddonFromUrl(url: String, onResult: (String?) -> Unit) {
        val trimmed = url.trim()
        if (!trimmed.startsWith("https://") && !trimmed.startsWith("http://")) {
            onResult(getApplication<Application>().getString(R.string.manage_addon_invalid_url))
            return
        }
        viewModelScope.launch {
            val resolvedUrl = AddonManager.resolveInstallUrl(trimmed)
            if (resolvedUrl == null) {
                onResult(getApplication<Application>().getString(R.string.manage_addon_install_url_error))
                return@launch
            }
            AddonManager.installFromUrl(runtime, resolvedUrl) { extension ->
                if (extension == null) {
                    onResult(getApplication<Application>().getString(R.string.manage_addon_install_url_error))
                } else {
                    rememberAddon(extension, trimmed)
                    onResult(null)
                }
                refreshAddons()
            }
        }
    }

    fun setAddonEnabled(entry: AddonManager.Entry, enabled: Boolean) {
        AddonManager.setEnabled(runtime, entry.extension, enabled) { success ->
            if (success) {
                viewModelScope.launch {
                    val existing = repository.extension(entry.id)
                    repository.saveExtension(
                        (existing ?: ExtensionEntity(
                            extensionId = entry.id,
                            name = entry.name,
                            version = entry.version,
                        )).copy(
                            name = entry.name,
                            version = entry.version,
                            enabled = enabled,
                        ),
                    )
                }
            }
            refreshAddons()
        }
    }

    fun uninstallAddon(entry: AddonManager.Entry, onResult: (Boolean) -> Unit) {
        AddonManager.uninstall(runtime, entry.extension) { success ->
            if (success) {
                viewModelScope.launch { repository.deleteExtension(entry.id) }
            }
            refreshAddons()
            onResult(success)
        }
    }

    fun dismissPendingAddon(extensionId: String) {
        viewModelScope.launch { repository.deleteExtension(extensionId) }
    }

    private fun rememberAddon(extension: org.mozilla.geckoview.WebExtension, source: String?) {
        val entity = ExtensionEntity(
            extensionId = extension.id,
            name = extension.metaData.name ?: extension.id,
            version = extension.metaData.version.orEmpty(),
            sourceUri = source,
            enabled = extension.metaData.enabled,
        )
        viewModelScope.launch { repository.saveExtension(entity) }
    }

    fun saveContainer(container: ContainerEntity) {
        viewModelScope.launch { repository.saveContainer(container) }
    }

    fun clearContainerData(containerId: String) {
        GeckoRuntimeManager.clearContextData(getApplication(), containerId)
    }

    /**
     * Deletes [container]. When it still holds apps they are moved to the first remaining
     * container; the last container can never be deleted.
     */
    fun deleteContainer(container: ContainerEntity, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val current = state.value
            if (current.containers.size <= 1) {
                onResult(false)
                return@launch
            }
            val fallback = current.containers.firstOrNull { it.id != container.id }
                ?: return@launch onResult(false)
            if (current.appCount(container.id) > 0) {
                repository.moveApps(container.id, fallback.id)
            }
            val deleted = repository.deleteContainer(container.id)
            if (deleted) {
                GeckoRuntimeManager.clearContextData(getApplication(), container.id)
            }
            onResult(deleted)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferences.setThemeMode(mode) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { preferences.setDynamicColor(enabled) }
    }

    fun setDefaultUserAgent(mode: UserAgentMode) {
        viewModelScope.launch { preferences.setDefaultUserAgent(mode) }
    }

    fun setDefaultAllowExternalLinks(enabled: Boolean) {
        viewModelScope.launch { preferences.setDefaultAllowExternalLinks(enabled) }
    }

    fun setDefaultPageZoomPercent(percent: Int) {
        viewModelScope.launch { preferences.setDefaultPageZoomPercent(percent) }
    }

    fun exportBackup(uri: Uri, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val success = runCatching {
                val json = backup.exportJson()
                withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver.openOutputStream(uri)?.use { output ->
                        output.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("Cannot open destination")
                }
            }.isSuccess
            onResult(success)
        }
    }

    fun importBackup(uri: Uri, onResult: (BackupManager.ImportResult?) -> Unit) {
        viewModelScope.launch {
            val result = runCatching {
                val json = withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver.openInputStream(uri)
                        ?.bufferedReader()
                        ?.use { it.readText() }
                        ?: error("Cannot open backup file")
                }
                backup.importJson(json)
            }.getOrNull()
            onResult(result)
        }
    }
}
