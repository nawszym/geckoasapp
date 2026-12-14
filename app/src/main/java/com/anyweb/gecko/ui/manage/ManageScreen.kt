package com.anyweb.gecko.ui.manage

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.anyweb.gecko.R
import com.anyweb.gecko.data.db.ContainerEntity
import com.anyweb.gecko.data.db.UserAgentMode
import com.anyweb.gecko.data.prefs.AppPreferences
import com.anyweb.gecko.data.prefs.ThemeMode
import com.anyweb.gecko.engine.AddonManager
import com.anyweb.gecko.engine.AddonPrompts
import com.anyweb.gecko.engine.Downloader
import com.anyweb.gecko.engine.GeckoRuntimeManager
import com.anyweb.gecko.util.ExternalLinkRouter
import com.anyweb.gecko.webapp.rememberGeckoPromptDelegate
import kotlinx.coroutines.launch
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.WebResponse
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val PALETTE = listOf(
    0xFF1F6F4A, 0xFF1B6CA8, 0xFF9A3E2E, 0xFF6B4C9A,
    0xFFB07A2A, 0xFF2F6E6B, 0xFF8A3B60, 0xFF4A5568,
).map { it.toInt() }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManageScreen(
    onBack: () -> Unit,
    viewModel: ManageViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var editingContainer by remember { mutableStateOf<ContainerEntity?>(null) }
    var createDialogVisible by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<ContainerEntity?>(null) }
    var clearDataTarget by remember { mutableStateOf<ContainerEntity?>(null) }

    val addons by viewModel.addons.collectAsStateWithLifecycle()
    val pendingBackupAddons by viewModel.pendingBackupAddons.collectAsStateWithLifecycle()
    var amoDialogVisible by remember { mutableStateOf(false) }
    var installingAddon by remember { mutableStateOf(false) }
    var uninstallTarget by remember { mutableStateOf<AddonManager.Entry?>(null) }
    var optionsAddon by remember { mutableStateOf<AddonManager.Entry?>(null) }
    val installRequest = AddonPrompts.request

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            viewModel.exportBackup(uri) { success ->
                Toast.makeText(
                    context,
                    context.getString(
                        if (success) R.string.manage_backup_saved else R.string.manage_backup_write_error,
                    ),
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.importBackup(uri) { result ->
                Toast.makeText(
                    context,
                    if (result != null) {
                        context.getString(R.string.manage_backup_restored, result.apps, result.containers)
                    } else {
                        context.getString(R.string.manage_backup_invalid)
                    },
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    val addonFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            val name = displayNameOf(context, uri)
            installingAddon = true
            viewModel.installAddon(uri, name) { error ->
                installingAddon = false
                Toast.makeText(
                    context,
                    error ?: context.getString(R.string.manage_addon_installed),
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    BackHandler(enabled = optionsAddon == null, onBack = onBack)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.manage_title), style = MaterialTheme.typography.titleLargeEmphasized) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
            )
        },
    ) { insets ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(insets),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(
                    stringResource(R.string.manage_section_appearance),
                    style = MaterialTheme.typography.titleMediumEmphasized,
                )
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                stringResource(R.string.manage_theme_label),
                                style = MaterialTheme.typography.titleSmall,
                            )
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                ThemeMode.entries.forEachIndexed { index, mode ->
                                    SegmentedButton(
                                        selected = settings.themeMode == mode,
                                        onClick = { viewModel.setThemeMode(mode) },
                                        shape = SegmentedButtonDefaults.itemShape(
                                            index = index,
                                            count = ThemeMode.entries.size,
                                        ),
                                        label = {
                                            Text(
                                                stringResource(
                                                    when (mode) {
                                                        ThemeMode.SYSTEM -> R.string.manage_theme_system
                                                        ThemeMode.LIGHT -> R.string.manage_theme_light
                                                        ThemeMode.DARK -> R.string.manage_theme_dark
                                                    },
                                                ),
                                            )
                                        },
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    stringResource(R.string.manage_dynamic_colors_title),
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                                Text(
                                    text = stringResource(R.string.manage_dynamic_colors_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = settings.dynamicColor,
                                onCheckedChange = viewModel::setDynamicColor,
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                stringResource(R.string.manage_default_ua_label),
                                style = MaterialTheme.typography.titleSmall,
                            )
                            val uaOptions = listOf(UserAgentMode.DESKTOP, UserAgentMode.MOBILE)
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                uaOptions.forEachIndexed { index, mode ->
                                    SegmentedButton(
                                        selected = settings.defaultUserAgent == mode,
                                        onClick = { viewModel.setDefaultUserAgent(mode) },
                                        shape = SegmentedButtonDefaults.itemShape(
                                            index = index,
                                            count = uaOptions.size,
                                        ),
                                        label = {
                                            Text(
                                                stringResource(
                                                    if (mode == UserAgentMode.DESKTOP) {
                                                        R.string.editor_ua_desktop
                                                    } else {
                                                        R.string.editor_ua_mobile
                                                    },
                                                ),
                                            )
                                        },
                                    )
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    stringResource(R.string.manage_default_zoom_label),
                                    style = MaterialTheme.typography.titleSmall,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(
                                    onClick = {
                                        viewModel.setDefaultPageZoomPercent(
                                            settings.defaultPageZoomPercent - AppPreferences.ZOOM_STEP,
                                        )
                                    },
                                    enabled = settings.defaultPageZoomPercent > AppPreferences.MIN_ZOOM,
                                ) {
                                    Icon(Icons.Rounded.Remove, contentDescription = stringResource(R.string.webapp_zoom_out))
                                }
                                Text(
                                    text = "${settings.defaultPageZoomPercent}%",
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                IconButton(
                                    onClick = {
                                        viewModel.setDefaultPageZoomPercent(
                                            settings.defaultPageZoomPercent + AppPreferences.ZOOM_STEP,
                                        )
                                    },
                                    enabled = settings.defaultPageZoomPercent < AppPreferences.MAX_ZOOM,
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.webapp_zoom_in))
                                }
                            }
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                listOf(85, 100, 115, 125, 150).forEach { preset ->
                                    FilterChip(
                                        selected = settings.defaultPageZoomPercent == preset,
                                        onClick = { viewModel.setDefaultPageZoomPercent(preset) },
                                        label = { Text("$preset%") },
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    stringResource(R.string.manage_default_external_title),
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                                Text(
                                    text = stringResource(R.string.manage_default_external_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = settings.defaultAllowExternalLinks,
                                onCheckedChange = viewModel::setDefaultAllowExternalLinks,
                            )
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    stringResource(R.string.manage_section_containers),
                    style = MaterialTheme.typography.titleMediumEmphasized,
                )
            }

            item {
                Text(
                    text = stringResource(R.string.manage_containers_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            items(state.containers, key = { it.id }) { container ->
                ContainerCard(
                    container = container,
                    appCount = state.appCount(container.id),
                    canDelete = state.containers.size > 1,
                    onEdit = { editingContainer = container },
                    onClearData = { clearDataTarget = container },
                    onDelete = { deleteTarget = container },
                )
            }

            item {
                FilledTonalButton(
                    onClick = { createDialogVisible = true },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(stringResource(R.string.manage_new_container))
                }
            }

            item {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    stringResource(R.string.manage_section_backup),
                    style = MaterialTheme.typography.titleMediumEmphasized,
                )
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.manage_backup_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(
                                onClick = {
                                    val name = "geckoasapp-backup-${
                                        SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
                                    }.json"
                                    exportLauncher.launch(name)
                                },
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.FileDownload, contentDescription = null)
                                Spacer(modifier = Modifier.size(8.dp))
                                Text(stringResource(R.string.manage_backup_export))
                            }
                            FilledTonalButton(
                                onClick = {
                                    importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                },
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.FileUpload, contentDescription = null)
                                Spacer(modifier = Modifier.size(8.dp))
                                Text(stringResource(R.string.manage_backup_import))
                            }
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    stringResource(R.string.manage_section_addons),
                    style = MaterialTheme.typography.titleMediumEmphasized,
                )
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.manage_addons_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(
                                onClick = {
                                    addonFileLauncher.launch(
                                        arrayOf(
                                            "application/x-xpinstall",
                                            "application/zip",
                                            "application/octet-stream",
                                            "*/*",
                                        ),
                                    )
                                },
                                enabled = !installingAddon,
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.FileUpload, contentDescription = null)
                                Spacer(modifier = Modifier.size(8.dp))
                                Text(stringResource(R.string.manage_addons_install_file))
                            }
                            FilledTonalButton(
                                onClick = { amoDialogVisible = true },
                                enabled = !installingAddon,
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null)
                                Spacer(modifier = Modifier.size(8.dp))
                                Text(stringResource(R.string.manage_addons_from_amo))
                            }
                        }
                        if (installingAddon) {
                            Spacer(modifier = Modifier.height(8.dp))
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }

            if (pendingBackupAddons.isNotEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.manage_addons_from_backup),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                items(pendingBackupAddons, key = { "pending-${it.extensionId}" }) { ext ->
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        ),
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = ext.name,
                                    style = MaterialTheme.typography.titleMediumEmphasized,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = ext.sourceUri.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            TextButton(
                                onClick = {
                                    val url = ext.sourceUri ?: return@TextButton
                                    installingAddon = true
                                    viewModel.installAddonFromUrl(url) { error ->
                                        installingAddon = false
                                        Toast.makeText(
                                            context,
                                            error ?: context.getString(R.string.manage_addon_installed),
                                            Toast.LENGTH_LONG,
                                        ).show()
                                    }
                                },
                                enabled = !installingAddon,
                            ) {
                                Text(stringResource(R.string.action_install))
                            }
                            IconButton(onClick = { viewModel.dismissPendingAddon(ext.extensionId) }) {
                                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_dismiss))
                            }
                        }
                    }
                }
            }

            if (addons.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.manage_addons_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(addons, key = { it.id }) { addon ->
                    AddonCard(
                        addon = addon,
                        onToggle = { enabled -> viewModel.setAddonEnabled(addon, enabled) },
                        onOpenOptions = if (addon.enabled && !addon.optionsPageUrl.isNullOrBlank()) {
                            { optionsAddon = addon }
                        } else {
                            null
                        },
                        onUninstall = { uninstallTarget = addon },
                    )
                }
            }
        }
    }

    if (createDialogVisible) {
        ContainerEditorDialog(
            initial = null,
            onDismiss = { createDialogVisible = false },
            onSave = { container ->
                viewModel.saveContainer(container)
                createDialogVisible = false
            },
        )
    }

    editingContainer?.let { container ->
        ContainerEditorDialog(
            initial = container,
            onDismiss = { editingContainer = null },
            onSave = { updated ->
                viewModel.saveContainer(updated)
                editingContainer = null
            },
        )
    }

    clearDataTarget?.let { container ->
        AlertDialog(
            onDismissRequest = { clearDataTarget = null },
            title = { Text(stringResource(R.string.manage_container_clear_title, container.name)) },
            text = { Text(stringResource(R.string.manage_container_clear_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        val target = container
                        clearDataTarget = null
                        viewModel.clearContainerData(target.id)
                        Toast.makeText(context, context.getString(R.string.manage_container_cleared), Toast.LENGTH_SHORT).show()
                    },
                ) {
                    Text(stringResource(R.string.action_clear))
                }
            },
            dismissButton = {
                TextButton(onClick = { clearDataTarget = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    deleteTarget?.let { container ->
        val count = state.appCount(container.id)
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(stringResource(R.string.dashboard_delete_title, container.name)) },
            text = {
                Text(
                    if (count == 0) {
                        stringResource(R.string.manage_container_delete_empty)
                    } else {
                        stringResource(R.string.manage_container_delete_non_empty, count)
                    },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val target = container
                        deleteTarget = null
                        viewModel.deleteContainer(target) { success ->
                            Toast.makeText(
                                context,
                                context.getString(
                                    if (success) R.string.manage_container_deleted else R.string.manage_container_last_error,
                                ),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    if (amoDialogVisible) {
        AmoInstallDialog(
            onDismiss = { amoDialogVisible = false },
            onInstall = { url ->
                amoDialogVisible = false
                installingAddon = true
                viewModel.installAddonFromUrl(url) { error ->
                    installingAddon = false
                    Toast.makeText(
                        context,
                        error ?: context.getString(R.string.manage_addon_installed),
                        Toast.LENGTH_LONG,
                    ).show()
                }
            },
        )
    }

    uninstallTarget?.let { addon ->
        AlertDialog(
            onDismissRequest = { uninstallTarget = null },
            title = { Text(stringResource(R.string.manage_addon_remove_title, addon.name)) },
            text = { Text(stringResource(R.string.manage_addon_remove_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        val target = addon
                        uninstallTarget = null
                        viewModel.uninstallAddon(target) { success ->
                            Toast.makeText(
                                context,
                                context.getString(
                                    if (success) R.string.manage_addon_removed else R.string.manage_addon_remove_failed,
                                ),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
                ) {
                    Text(stringResource(R.string.action_remove))
                }
            },
            dismissButton = {
                TextButton(onClick = { uninstallTarget = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    installRequest?.let { pending ->
        AddonPermissionDialog(
            request = pending,
            onDecision = { allow -> AddonPrompts.resolve(allow) },
        )
    }

    optionsAddon?.let { addon ->
        val url = addon.optionsPageUrl
        if (!url.isNullOrBlank()) {
            AddonOptionsOverlay(
                title = addon.name,
                url = url,
                onClose = { optionsAddon = null },
            )
        } else {
            optionsAddon = null
        }
    }
}

@Composable
private fun AddonOptionsOverlay(
    title: String,
    url: String,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val runtime = remember { GeckoRuntimeManager.get(context) }
    val scope = rememberCoroutineScope()
    val promptDelegate = rememberGeckoPromptDelegate()
    val session = remember(url) {
        GeckoSession(
            GeckoSessionSettings.Builder()
                .useTrackingProtection(false)
                .build(),
        )
    }
    var pageTitle by remember(url) { mutableStateOf(title) }
    var progress by remember(url) { mutableIntStateOf(0) }
    var canGoBack by remember(url) { mutableStateOf(false) }

    BackHandler {
        if (canGoBack) {
            session.goBack()
        } else {
            onClose()
        }
    }

    DisposableEffect(session, runtime, url, promptDelegate) {
        session.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onTitleChange(session: GeckoSession, newTitle: String?) {
                if (!newTitle.isNullOrBlank()) pageTitle = newTitle
            }

            override fun onCloseRequest(session: GeckoSession) {
                onClose()
            }

            override fun onExternalResponse(session: GeckoSession, response: WebResponse) {
                scope.launch {
                    runCatching { Downloader.save(context, response) }
                        .onSuccess { name ->
                            Toast.makeText(
                                context,
                                context.getString(R.string.webapp_download_saved, name),
                                Toast.LENGTH_LONG,
                            ).show()
                        }
                        .onFailure {
                            Toast.makeText(
                                context,
                                context.getString(R.string.webapp_download_failed),
                                Toast.LENGTH_LONG,
                            ).show()
                        }
                }
            }
        }
        session.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onProgressChange(session: GeckoSession, value: Int) {
                progress = value
            }

            override fun onPageStop(session: GeckoSession, success: Boolean) {
                progress = 100
            }
        }
        session.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onCanGoBack(session: GeckoSession, value: Boolean) {
                canGoBack = value
            }

            override fun onNewSession(session: GeckoSession, uri: String): GeckoResult<GeckoSession> {
                if (uri.startsWith("http://", ignoreCase = true) || uri.startsWith("https://", ignoreCase = true)) {
                    ExternalLinkRouter.openExternally(context, uri)
                    return GeckoResult.fromValue(null)
                }
                session.loadUri(uri)
                return GeckoResult.fromValue(null)
            }
        }
        session.promptDelegate = promptDelegate
        if (!session.isOpen) {
            session.open(runtime)
        }
        session.loadUri(url)

        onDispose {
            session.contentDelegate = null
            session.progressDelegate = null
            session.navigationDelegate = null
            session.promptDelegate = null
            if (session.isOpen) session.close()
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = pageTitle,
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(R.string.manage_addon_settings),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.manage_addon_close_settings))
                }
            }

            if (progress in 1..99) {
                LinearProgressIndicator(
                    progress = { progress / 100f },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            AndroidView(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                factory = { viewContext ->
                    GeckoView(viewContext).apply { setSession(session) }
                },
                update = { geckoView ->
                    if (geckoView.session !== session) {
                        geckoView.setSession(session)
                    }
                },
            )
        }
    }
}

@Composable
private fun AddonCard(
    addon: AddonManager.Entry,
    onToggle: (Boolean) -> Unit,
    onOpenOptions: (() -> Unit)?,
    onUninstall: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Extension,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
            Spacer(modifier = Modifier.size(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = addon.name,
                    style = MaterialTheme.typography.titleMediumEmphasized,
                )
                val subtitle = buildString {
                    if (addon.version.isNotBlank()) append(addon.version)
                    if (addon.description.isNotBlank()) {
                        if (isNotEmpty()) append(" · ")
                        append(addon.description)
                    }
                }
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                    )
                }
            }
            Switch(checked = addon.enabled, onCheckedChange = onToggle)
            if (onOpenOptions != null) {
                IconButton(onClick = onOpenOptions) {
                    Icon(Icons.Rounded.Settings, contentDescription = stringResource(R.string.manage_addon_settings))
                }
            }
            IconButton(onClick = onUninstall) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = stringResource(R.string.manage_addon_remove_desc))
            }
        }
    }
}

@Composable
private fun AddonPermissionDialog(
    request: com.anyweb.gecko.engine.InstallRequest,
    onDecision: (Boolean) -> Unit,
) {
    AlertDialog(
        onDismissRequest = { onDecision(false) },
        title = { Text(stringResource(R.string.manage_addon_perm_title, request.name)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(stringResource(R.string.manage_addon_perm_body))
                if (request.permissions.isEmpty() && request.origins.isEmpty()) {
                    Text(
                        text = stringResource(R.string.manage_addon_perm_none),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    request.permissions.forEach { permission ->
                        Text("• $permission", style = MaterialTheme.typography.bodySmall)
                    }
                    request.origins.take(8).forEach { origin ->
                        Text("• $origin", style = MaterialTheme.typography.bodySmall)
                    }
                    if (request.origins.size > 8) {
                        Text(
                            text = stringResource(R.string.manage_addon_perm_more, request.origins.size - 8),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onDecision(true) }) { Text(stringResource(R.string.action_add)) }
        },
        dismissButton = {
            TextButton(onClick = { onDecision(false) }) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
private fun AmoInstallDialog(
    onDismiss: () -> Unit,
    onInstall: (String) -> Unit,
) {
    var url by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.manage_amo_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.manage_amo_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text(stringResource(R.string.manage_amo_label)) },
                    placeholder = { Text("https://addons.mozilla.org/…") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onInstall(url) },
                enabled = url.isNotBlank(),
            ) {
                Text(stringResource(R.string.action_install))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
private fun ContainerCard(
    container: ContainerEntity,
    appCount: Int,
    canDelete: Boolean,
    onEdit: () -> Unit,
    onClearData: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(Color(container.colorArgb)),
            )
            Spacer(modifier = Modifier.size(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = container.name,
                    style = MaterialTheme.typography.titleMediumEmphasized,
                )
                val baseCount = if (appCount == 1) {
                    stringResource(R.string.manage_container_one_app)
                } else {
                    stringResource(R.string.manage_container_many_apps, appCount)
                }
                val privateSuffix = if (container.isPrivate) {
                    stringResource(R.string.manage_container_private_suffix)
                } else {
                    ""
                }
                Text(
                    text = baseCount + privateSuffix,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.manage_container_options))
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.manage_container_rename)) },
                        leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onEdit()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.manage_container_clear_data)) },
                        leadingIcon = { Icon(Icons.Rounded.DeleteSweep, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onClearData()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_delete)) },
                        enabled = canDelete,
                        leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onDelete()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ContainerEditorDialog(
    initial: ContainerEntity?,
    onDismiss: () -> Unit,
    onSave: (ContainerEntity) -> Unit,
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var colorArgb by remember { mutableStateOf(initial?.colorArgb ?: PALETTE.first()) }
    var isPrivate by remember { mutableStateOf(initial?.isPrivate ?: false) }
    var nameError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (initial == null) R.string.manage_new_container else R.string.manage_edit_container,
                ),
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        nameError = false
                    },
                    label = { Text(stringResource(R.string.editor_name_label)) },
                    placeholder = { Text("Work") },
                    isError = nameError,
                    supportingText = if (nameError) {
                        { Text(stringResource(R.string.manage_container_name_error)) }
                    } else {
                        null
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.manage_container_color_label), style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PALETTE.forEach { color ->
                            val selected = color == colorArgb
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(Color(color))
                                    .then(
                                        if (selected) {
                                            Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .clickable { colorArgb = color },
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.manage_container_private_title), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = stringResource(R.string.manage_container_private_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = isPrivate, onCheckedChange = { isPrivate = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isBlank()) {
                        nameError = true
                        return@Button
                    }
                    onSave(
                        (initial ?: ContainerEntity(
                            id = "container-${System.currentTimeMillis()}",
                            name = name.trim(),
                            colorArgb = colorArgb,
                        )).copy(
                            name = name.trim(),
                            colorArgb = colorArgb,
                            isPrivate = isPrivate,
                        ),
                    )
                },
            ) {
                Text(stringResource(if (initial == null) R.string.action_create else R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

private fun displayNameOf(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver
        .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
}.getOrNull()
