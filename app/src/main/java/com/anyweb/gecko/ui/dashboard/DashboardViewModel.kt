package com.anyweb.gecko.ui.dashboard

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.anyweb.gecko.R
import com.anyweb.gecko.data.db.ContainerEntity
import com.anyweb.gecko.data.db.WebAppEntity
import com.anyweb.gecko.data.prefs.AppSettings
import com.anyweb.gecko.data.prefs.DashboardSort
import com.anyweb.gecko.data.repo.WebAppRepository
import com.anyweb.gecko.di.AppGraph
import com.anyweb.gecko.engine.GeckoRuntimeManager
import com.anyweb.gecko.engine.ShortcutHelper
import com.anyweb.gecko.util.IconFetcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DashboardUiState(
    val apps: List<WebAppEntity> = emptyList(),
    val containers: List<ContainerEntity> = emptyList(),
    val query: String = "",
    val selectedContainerId: String? = null,
    val settings: AppSettings = AppSettings(),
    val isLoading: Boolean = true,
) {
    val visibleApps: List<WebAppEntity>
        get() {
            val byContainer = if (selectedContainerId == null) {
                apps
            } else {
                apps.filter { it.containerId == selectedContainerId }
            }
            val byQuery = if (query.isBlank()) {
                byContainer
            } else {
                byContainer.filter { app ->
                    app.name.contains(query, ignoreCase = true) ||
                        app.startUrl.contains(query, ignoreCase = true)
                }
            }
            return when (settings.dashboardSort) {
                DashboardSort.CUSTOM -> byQuery
                DashboardSort.RECENT -> byQuery.sortedWith(
                    compareByDescending<WebAppEntity> { it.lastLaunchedAt ?: 0L }
                        .thenBy { it.sortOrder },
                )
                DashboardSort.NAME -> byQuery.sortedBy { it.name.lowercase() }
            }
        }

    fun containerOf(containerId: String): ContainerEntity? =
        containers.firstOrNull { it.id == containerId }
}

class DashboardViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: WebAppRepository = AppGraph.repository(application)
    private val preferences = AppGraph.preferences(application)
    private val iconFetcher = IconFetcher(application)
    private val query = MutableStateFlow("")
    private val selectedContainerId = MutableStateFlow<String?>(null)

    val state: StateFlow<DashboardUiState> =
        combine(
            repository.webApps,
            repository.containers,
            query,
            selectedContainerId,
            preferences.settings,
        ) { apps, containers, search, containerFilter, settings ->
            val validFilter = containerFilter?.takeIf { id -> containers.any { it.id == id } }
            DashboardUiState(
                apps = apps,
                containers = containers,
                query = search,
                selectedContainerId = validFilter,
                settings = settings,
                isLoading = false,
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = DashboardUiState(),
        )

    init {
        viewModelScope.launch { repository.ensureSeeded() }
    }

    fun setQuery(value: String) {
        query.value = value
    }

    fun setContainerFilter(containerId: String?) {
        selectedContainerId.value = containerId
    }

    fun setSort(sort: DashboardSort) {
        viewModelScope.launch { preferences.setDashboardSort(sort) }
    }

    fun save(app: WebAppEntity, onSaved: (Long) -> Unit = {}) {
        viewModelScope.launch {
            val previous = if (app.id != 0L) repository.webApp(app.id) else null
            val urlChanged = previous != null && previous.startUrl != app.startUrl
            val iconManuallyChanged = previous != null && previous.iconPath != app.iconPath

            val id = repository.save(app)
            onSaved(id)

            if (iconManuallyChanged && !previous.iconPath.isNullOrBlank()) {
                IconFetcher.deleteIcon(getApplication(), previous.iconPath)
            }

            var stored = app.copy(id = id)
            val shouldFetchIcon = when {
                iconManuallyChanged -> false
                app.iconPath.isNullOrBlank() -> true
                urlChanged -> true
                else -> false
            }
            if (shouldFetchIcon) {
                val iconPath = iconFetcher.fetchIcon(app.startUrl)
                if (iconPath != null) {
                    val oldIcon = previous?.iconPath
                    repository.webApp(id)?.let { current ->
                        stored = current.copy(iconPath = iconPath)
                        repository.save(stored)
                    }
                    if (oldIcon != null && oldIcon != iconPath) {
                        IconFetcher.deleteIcon(getApplication(), oldIcon)
                    }
                }
            }
            refreshShortcut(stored)
        }
    }

    fun delete(app: WebAppEntity) {
        viewModelScope.launch {
            repository.delete(app)
            IconFetcher.deleteIcon(getApplication(), app.iconPath)
            if (app.useIsolatedContext) {
                GeckoRuntimeManager.clearContextData(getApplication(), app.contextId)
            }
            ShortcutHelper.disable(
                getApplication(),
                app.id,
                getApplication<Application>().getString(R.string.shortcut_disabled_removed),
            )
        }
    }

    private suspend fun refreshShortcut(app: WebAppEntity) {
        val color = repository.container(app.containerId)?.colorArgb
            ?: WebAppRepository.DEFAULT_CONTAINER_COLOR
        ShortcutHelper.update(getApplication(), app, color)
    }

    fun markLaunched(id: Long) {
        viewModelScope.launch { repository.markLaunched(id) }
    }

    fun repository(): WebAppRepository = repository
}
