package com.anyweb.gecko.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class UserAgentMode {
    DESKTOP,
    MOBILE,
    CUSTOM,
}

/**
 * A cookie/storage isolation bucket. Every web app points at exactly one container,
 * and the container id becomes GeckoView's `contextId`.
 */
@Entity(tableName = "containers")
data class ContainerEntity(
    @PrimaryKey val id: String,
    val name: String,
    val colorArgb: Int,
    val isPrivate: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "web_apps")
data class WebAppEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val startUrl: String,
    val iconPath: String? = null,
    val containerId: String,
    val useIsolatedContext: Boolean = false,
    val userAgentMode: UserAgentMode = UserAgentMode.DESKTOP,
    val customUserAgent: String? = null,
    val isFullscreen: Boolean = false,
    val keepScreenOn: Boolean = false,
    val allowExternalLinks: Boolean = true,
    val pageZoomPercent: Int = 100,
    val customCss: String = "",
    val customJs: String = "",
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val lastLaunchedAt: Long? = null,
) {
    /** Gecko context id: per-app isolation wins over the shared container. */
    val contextId: String
        get() = if (useIsolatedContext) "app-$id" else containerId
}

@Entity(tableName = "extensions")
data class ExtensionEntity(
    @PrimaryKey val extensionId: String,
    val name: String,
    val version: String,
    val sourceUri: String? = null,
    val enabled: Boolean = true,
    val installedAt: Long = System.currentTimeMillis(),
)
