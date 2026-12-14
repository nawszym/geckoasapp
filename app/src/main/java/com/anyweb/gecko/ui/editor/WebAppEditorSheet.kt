package com.anyweb.gecko.ui.editor

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.anyweb.gecko.R
import com.anyweb.gecko.data.db.ContainerEntity
import com.anyweb.gecko.data.db.UserAgentMode
import com.anyweb.gecko.data.db.WebAppEntity
import com.anyweb.gecko.data.prefs.AppPreferences
import com.anyweb.gecko.data.repo.WebAppRepository
import com.anyweb.gecko.ui.components.WebAppIcon
import com.anyweb.gecko.util.IconFetcher
import com.anyweb.gecko.util.UrlNormalizer
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WebAppEditorSheet(
    initial: WebAppEntity?,
    containers: List<ContainerEntity>,
    initialName: String = "",
    initialUrl: String = "",
    defaultUserAgent: UserAgentMode = UserAgentMode.DESKTOP,
    defaultAllowExternalLinks: Boolean = true,
    defaultPageZoomPercent: Int = 100,
    onDismiss: () -> Unit,
    onSave: (WebAppEntity) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val iconFetcher = remember { IconFetcher(context) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var name by remember(initial?.id, initialName) { mutableStateOf(initial?.name ?: initialName) }
    var url by remember(initial?.id, initialUrl) { mutableStateOf(initial?.startUrl ?: initialUrl) }
    var iconPath by remember(initial?.id) { mutableStateOf(initial?.iconPath) }
    var fetchingIcon by remember { mutableStateOf(false) }
    val tempIcons = remember(initial?.id) { mutableStateListOf<String>() }

    var containerId by remember(initial?.id) {
        mutableStateOf(initial?.containerId ?: containers.firstOrNull()?.id ?: WebAppRepository.DEFAULT_CONTAINER_ID)
    }
    var userAgentMode by remember(initial?.id) {
        mutableStateOf(initial?.userAgentMode ?: defaultUserAgent)
    }
    var customUserAgent by remember(initial?.id) { mutableStateOf(initial?.customUserAgent.orEmpty()) }
    var isolatedStorage by remember(initial?.id) { mutableStateOf(initial?.useIsolatedContext ?: false) }
    var allowExternalLinks by remember(initial?.id) {
        mutableStateOf(initial?.allowExternalLinks ?: defaultAllowExternalLinks)
    }
    var immersive by remember(initial?.id) { mutableStateOf(initial?.isFullscreen ?: false) }
    var keepScreenOn by remember(initial?.id) { mutableStateOf(initial?.keepScreenOn ?: false) }
    var pageZoomPercent by remember(initial?.id) {
        mutableIntStateOf((initial?.pageZoomPercent ?: defaultPageZoomPercent).coerceIn(AppPreferences.MIN_ZOOM, AppPreferences.MAX_ZOOM))
    }
    var customCss by remember(initial?.id) { mutableStateOf(initial?.customCss.orEmpty()) }
    var customJs by remember(initial?.id) { mutableStateOf(initial?.customJs.orEmpty()) }
    var nameError by remember { mutableStateOf(false) }
    var urlError by remember { mutableStateOf(false) }

    val selectedContainerColor = containers.firstOrNull { it.id == containerId }?.colorArgb
        ?: WebAppRepository.DEFAULT_CONTAINER_COLOR

    fun cleanupTempIcons(keep: String?) {
        tempIcons.forEach { path ->
            if (path != keep) IconFetcher.deleteIcon(context, path)
        }
        tempIcons.clear()
    }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            fetchingIcon = true
            val imported = iconFetcher.importFromUri(uri)
            fetchingIcon = false
            if (imported != null) {
                tempIcons.add(imported)
                iconPath = imported
            } else {
                Toast.makeText(context, context.getString(R.string.editor_icon_load_failed), Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun dismissAndClean() {
        cleanupTempIcons(keep = initial?.iconPath)
        onDismiss()
    }

    fun submit() {
        val normalized = UrlNormalizer.normalize(url)
        nameError = name.isBlank()
        urlError = normalized == null
        if (normalized == null || name.isBlank()) return

        cleanupTempIcons(keep = iconPath)
        val base = initial ?: WebAppEntity(name = "", startUrl = normalized, containerId = containerId)
        onSave(
            base.copy(
                name = name.trim(),
                startUrl = normalized,
                iconPath = iconPath,
                containerId = containerId,
                userAgentMode = userAgentMode,
                customUserAgent = customUserAgent.trim().takeIf {
                    userAgentMode == UserAgentMode.CUSTOM && it.isNotBlank()
                },
                useIsolatedContext = isolatedStorage,
                allowExternalLinks = allowExternalLinks,
                isFullscreen = immersive,
                keepScreenOn = keepScreenOn,
                pageZoomPercent = pageZoomPercent,
                customCss = customCss,
                customJs = customJs,
            ),
        )
    }

    ModalBottomSheet(onDismissRequest = ::dismissAndClean, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Text(
                text = stringResource(if (initial == null) R.string.editor_new_title else R.string.editor_edit_title),
                style = MaterialTheme.typography.headlineSmallEmphasized,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                WebAppIcon(
                    app = WebAppEntity(
                        name = name.ifBlank { "?" },
                        startUrl = url,
                        iconPath = iconPath,
                        containerId = containerId,
                    ),
                    containerColor = selectedContainerColor,
                    size = 56.dp,
                )
                FilledTonalButton(
                    onClick = { imagePicker.launch("image/*") },
                    enabled = !fetchingIcon,
                ) {
                    Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.editor_pick_icon))
                }
                IconButton(
                    onClick = {
                        val normalized = UrlNormalizer.normalize(url)
                        if (normalized == null) {
                            urlError = true
                            return@IconButton
                        }
                        scope.launch {
                            fetchingIcon = true
                            val fetched = iconFetcher.fetchIcon(normalized)
                            fetchingIcon = false
                            if (fetched != null) {
                                tempIcons.add(fetched)
                                iconPath = fetched
                            } else {
                                Toast.makeText(context, context.getString(R.string.editor_icon_not_found), Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    enabled = !fetchingIcon,
                ) {
                    if (fetchingIcon) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.editor_fetch_icon_desc))
                    }
                }
                if (!iconPath.isNullOrBlank()) {
                    IconButton(
                        onClick = { iconPath = null },
                        enabled = !fetchingIcon,
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = stringResource(R.string.editor_remove_icon_desc))
                    }
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    nameError = false
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.editor_name_label)) },
                placeholder = { Text("YouTube") },
                isError = nameError,
                supportingText = if (nameError) {
                    { Text(stringResource(R.string.editor_name_error)) }
                } else {
                    null
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            )

            OutlinedTextField(
                value = url,
                onValueChange = {
                    url = it
                    urlError = false
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.editor_url_label)) },
                placeholder = { Text("https://example.com") },
                isError = urlError,
                supportingText = if (urlError) {
                    { Text(stringResource(R.string.editor_url_error)) }
                } else {
                    null
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Done,
                ),
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.editor_container_label), style = MaterialTheme.typography.titleSmall)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val selectedContainerId = containerId
                    containers.forEach { container ->
                        val selected = container.id == selectedContainerId
                        val checkIcon: (@Composable () -> Unit)? = if (selected) {
                            { Icon(Icons.Rounded.Check, contentDescription = null) }
                        } else {
                            null
                        }
                        FilterChip(
                            selected = selected,
                            onClick = { containerId = container.id },
                            label = { Text(container.name) },
                            leadingIcon = checkIcon,
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.editor_container_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.editor_ua_label), style = MaterialTheme.typography.titleSmall)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    UserAgentMode.entries.forEachIndexed { index, mode ->
                        SegmentedButton(
                            selected = userAgentMode == mode,
                            onClick = { userAgentMode = mode },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = UserAgentMode.entries.size,
                            ),
                            label = { Text(stringResource(mode.labelRes())) },
                        )
                    }
                }
                if (userAgentMode == UserAgentMode.CUSTOM) {
                    OutlinedTextField(
                        value = customUserAgent,
                        onValueChange = { customUserAgent = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.editor_ua_custom_label)) },
                        singleLine = true,
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.editor_page_zoom_label),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = {
                            pageZoomPercent = (pageZoomPercent - AppPreferences.ZOOM_STEP)
                                .coerceAtLeast(AppPreferences.MIN_ZOOM)
                        },
                        enabled = pageZoomPercent > AppPreferences.MIN_ZOOM,
                    ) {
                        Icon(Icons.Rounded.Remove, contentDescription = stringResource(R.string.webapp_zoom_out))
                    }
                    Text(
                        text = "$pageZoomPercent%",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    IconButton(
                        onClick = {
                            pageZoomPercent = (pageZoomPercent + AppPreferences.ZOOM_STEP)
                                .coerceAtMost(AppPreferences.MAX_ZOOM)
                        },
                        enabled = pageZoomPercent < AppPreferences.MAX_ZOOM,
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.webapp_zoom_in))
                    }
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(75, 85, 100, 115, 125, 150).forEach { preset ->
                        FilterChip(
                            selected = pageZoomPercent == preset,
                            onClick = { pageZoomPercent = preset },
                            label = { Text("$preset%") },
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SettingSwitch(
                    title = stringResource(R.string.editor_isolated_title),
                    subtitle = stringResource(R.string.editor_isolated_subtitle),
                    checked = isolatedStorage,
                    onCheckedChange = { isolatedStorage = it },
                )
                SettingSwitch(
                    title = stringResource(R.string.editor_external_title),
                    subtitle = stringResource(R.string.editor_external_subtitle),
                    checked = allowExternalLinks,
                    onCheckedChange = { allowExternalLinks = it },
                )
                SettingSwitch(
                    title = stringResource(R.string.editor_immersive_title),
                    subtitle = stringResource(R.string.editor_immersive_subtitle),
                    checked = immersive,
                    onCheckedChange = { immersive = it },
                )
                SettingSwitch(
                    title = stringResource(R.string.editor_keep_screen_title),
                    subtitle = stringResource(R.string.editor_keep_screen_subtitle),
                    checked = keepScreenOn,
                    onCheckedChange = { keepScreenOn = it },
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.editor_custom_css_label), style = MaterialTheme.typography.titleSmall)
                OutlinedTextField(
                    value = customCss,
                    onValueChange = { customCss = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("body { background: #101010; }") },
                    minLines = 3,
                    textStyle = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                    ),
                )
                Text(stringResource(R.string.editor_custom_js_label), style = MaterialTheme.typography.titleSmall)
                OutlinedTextField(
                    value = customJs,
                    onValueChange = { customJs = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("document.querySelector('.banner')?.remove()") },
                    minLines = 3,
                    textStyle = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                    ),
                )
                Text(
                    text = stringResource(R.string.editor_tweaks_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Button(
                onClick = { submit() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
            ) {
                Text(stringResource(if (initial == null) R.string.editor_create_button else R.string.editor_save_button))
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun SettingSwitch(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.padding(horizontal = 4.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

private fun UserAgentMode.labelRes(): Int = when (this) {
    UserAgentMode.DESKTOP -> R.string.editor_ua_desktop
    UserAgentMode.MOBILE -> R.string.editor_ua_mobile
    UserAgentMode.CUSTOM -> R.string.editor_ua_custom
}
