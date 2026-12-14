package com.anyweb.gecko.ui.dashboard

import com.anyweb.gecko.data.db.WebAppEntity
import com.anyweb.gecko.data.prefs.AppSettings
import com.anyweb.gecko.data.prefs.DashboardSort
import org.junit.Assert.assertEquals
import org.junit.Test

class DashboardUiStateTest {

    private val apps = listOf(
        WebAppEntity(id = 1, name = "YouTube", startUrl = "https://youtube.com", containerId = "home", sortOrder = 1, lastLaunchedAt = 100L),
        WebAppEntity(id = 2, name = "Admin", startUrl = "https://admin.work.local", containerId = "work", sortOrder = 2, lastLaunchedAt = 500L),
        WebAppEntity(id = 3, name = "Docs", startUrl = "https://docs.example.com", containerId = "work", sortOrder = 3, lastLaunchedAt = null),
    )

    @Test
    fun filtersByContainerAndQuery() {
        val state = DashboardUiState(
            apps = apps,
            selectedContainerId = "work",
            query = "doc",
        )
        assertEquals(listOf(3L), state.visibleApps.map { it.id })
    }

    @Test
    fun sortsByRecentAndName() {
        val recent = DashboardUiState(
            apps = apps,
            settings = AppSettings(dashboardSort = DashboardSort.RECENT),
        )
        assertEquals(listOf(2L, 1L, 3L), recent.visibleApps.map { it.id })

        val byName = DashboardUiState(
            apps = apps,
            settings = AppSettings(dashboardSort = DashboardSort.NAME),
        )
        assertEquals(listOf(2L, 3L, 1L), byName.visibleApps.map { it.id })
    }
}
