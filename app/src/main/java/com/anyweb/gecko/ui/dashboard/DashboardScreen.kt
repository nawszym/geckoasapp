package com.anyweb.gecko.ui.dashboard

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalFloatingToolbar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.anyweb.gecko.R
import com.anyweb.gecko.data.db.ContainerEntity
import com.anyweb.gecko.data.db.WebAppEntity
import com.anyweb.gecko.data.prefs.DashboardSort
import com.anyweb.gecko.data.repo.WebAppRepository
import com.anyweb.gecko.engine.ShortcutHelper
import com.anyweb.gecko.ui.components.WebAppIcon
import com.anyweb.gecko.ui.editor.WebAppEditorSheet
import com.anyweb.gecko.util.UrlNormalizer
import com.anyweb.gecko.webapp.WebAppActivity

data class SharedAppDraft(
    val name: String,
    val url: String,
)

@Composable
fun DashboardScreen(
    sharedDraft: SharedAppDraft? = null,
    onConsumeSharedDraft: () -> Unit = {},
    onManage: () -> Unit = {},
    viewModel: DashboardViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var editorVisible by remember { mutableStateOf(false) }
    var editorApp by remember { mutableStateOf<WebAppEntity?>(null) }
    var draftName by remember { mutableStateOf("") }
    var draftUrl by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<WebAppEntity?>(null) }

    LaunchedEffect(sharedDraft) {
        if (sharedDraft != null) {
            editorApp = null
            draftName = sharedDraft.name
            draftUrl = sharedDraft.url
            editorVisible = true
            onConsumeSharedDraft()
        }
    }

    val openApp: (WebAppEntity) -> Unit = { app ->
        viewModel.markLaunched(app.id)
        context.startActivity(WebAppActivity.intent(context, app.id))
    }

    val pinApp: (WebAppEntity) -> Unit = { app ->
        if (ShortcutHelper.isPinSupported(context)) {
            ShortcutHelper.requestPin(
                context = context,
                app = app,
                containerColor = state.containerOf(app.containerId)?.colorArgb
                    ?: WebAppRepository.DEFAULT_CONTAINER_COLOR,
            )
        } else {
            Toast.makeText(
                context,
                context.getString(R.string.dashboard_pin_unsupported),
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    if (editorVisible) {
        WebAppEditorSheet(
            initial = editorApp,
            containers = state.containers,
            initialName = if (editorApp == null) draftName else "",
            initialUrl = if (editorApp == null) draftUrl else "",
            defaultUserAgent = state.settings.defaultUserAgent,
            defaultAllowExternalLinks = state.settings.defaultAllowExternalLinks,
            defaultPageZoomPercent = state.settings.defaultPageZoomPercent,
            onDismiss = {
                editorVisible = false
                editorApp = null
                draftName = ""
                draftUrl = ""
            },
            onSave = { app ->
                viewModel.save(app)
                editorVisible = false
                editorApp = null
                draftName = ""
                draftUrl = ""
            },
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(stringResource(R.string.dashboard_delete_title, target.name)) },
            text = {
                Text(
                    stringResource(
                        if (target.useIsolatedContext) {
                            R.string.dashboard_delete_isolated_body
                        } else {
                            R.string.dashboard_delete_shared_body
                        },
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.delete(target)
                        deleteTarget = null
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

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val expandedLayout = maxWidth >= 840.dp
        val gridPadding = if (expandedLayout) {
            PaddingValues(start = 112.dp, end = 24.dp, bottom = 32.dp)
        } else {
            PaddingValues(start = 16.dp, end = 16.dp, bottom = 120.dp)
        }

        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Adaptive(minSize = 220.dp),
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = gridPadding,
            verticalItemSpacing = 12.dp,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(span = StaggeredGridItemSpan.FullLine) {
                DashboardHeader(
                    query = state.query,
                    appCount = state.apps.size,
                    containers = state.containers,
                    selectedContainerId = state.selectedContainerId,
                    sort = state.settings.dashboardSort,
                    onQueryChange = viewModel::setQuery,
                    onContainerSelect = viewModel::setContainerFilter,
                    onSortChange = viewModel::setSort,
                    onManage = onManage,
                )
            }

            if (state.isLoading) {
                item(span = StaggeredGridItemSpan.FullLine) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }
            } else if (state.visibleApps.isEmpty()) {
                item(span = StaggeredGridItemSpan.FullLine) {
                    EmptyState(
                        hasFilter = state.query.isNotBlank() || state.selectedContainerId != null,
                        onAdd = {
                            editorApp = null
                            editorVisible = true
                        },
                    )
                }
            } else {
                items(state.visibleApps, key = { it.id }) { app ->
                    WebAppCard(
                        app = app,
                        container = state.containerOf(app.containerId),
                        onOpen = { openApp(app) },
                        onEdit = {
                            editorApp = app
                            editorVisible = true
                        },
                        onPin = { pinApp(app) },
                        onDelete = { deleteTarget = app },
                    )
                }
            }
        }

        if (expandedLayout) {
            VerticalFloatingToolbar(
                expanded = true,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .navigationBarsPadding()
                    .padding(start = 16.dp),
            ) {
                FloatingActionButton(
                    onClick = {
                        editorApp = null
                        editorVisible = true
                    },
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.dashboard_new_app))
                }
            }
        } else {
            HorizontalFloatingToolbar(
                expanded = true,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp),
            ) {
                FloatingActionButton(
                    onClick = {
                        editorApp = null
                        editorVisible = true
                    },
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.dashboard_new_app))
                }
            }
        }
    }
}

@Composable
private fun DashboardHeader(
    query: String,
    appCount: Int,
    containers: List<ContainerEntity>,
    selectedContainerId: String?,
    sort: DashboardSort,
    onQueryChange: (String) -> Unit,
    onContainerSelect: (String?) -> Unit,
    onSortChange: (DashboardSort) -> Unit,
    onManage: () -> Unit,
) {
    var sortMenuExpanded by remember { mutableStateOf(false) }

    val clearAction: (@Composable () -> Unit)? = if (query.isNotEmpty()) {
        {
            IconButton(onClick = { onQueryChange("") }) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.dashboard_clear_search))
            }
        }
    } else {
        null
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 720.dp)
            .padding(top = 24.dp, bottom = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.displaySmallEmphasized,
                )
                Text(
                    text = when (appCount) {
                        0 -> stringResource(R.string.dashboard_no_apps)
                        1 -> stringResource(R.string.dashboard_one_app)
                        else -> stringResource(R.string.dashboard_many_apps, appCount)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (appCount > 1) {
                Box {
                    IconButton(onClick = { sortMenuExpanded = true }) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Sort,
                            contentDescription = stringResource(R.string.dashboard_sort_apps),
                        )
                    }
                    DropdownMenu(
                        expanded = sortMenuExpanded,
                        onDismissRequest = { sortMenuExpanded = false },
                    ) {
                        DashboardSort.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(stringResource(option.labelRes())) },
                                trailingIcon = if (sort == option) {
                                    { Icon(Icons.Rounded.Check, contentDescription = null) }
                                } else {
                                    null
                                },
                                onClick = {
                                    sortMenuExpanded = false
                                    onSortChange(option)
                                },
                            )
                        }
                    }
                }
            }
            IconButton(onClick = onManage) {
                Icon(
                    Icons.Rounded.Layers,
                    contentDescription = stringResource(R.string.dashboard_settings_desc),
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(stringResource(R.string.dashboard_search_placeholder)) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = clearAction,
            singleLine = true,
            shape = MaterialTheme.shapes.extraLarge,
        )
        if (containers.size > 1) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = selectedContainerId == null,
                    onClick = { onContainerSelect(null) },
                    label = { Text(stringResource(R.string.dashboard_filter_all)) },
                )
                containers.forEach { container ->
                    FilterChip(
                        selected = selectedContainerId == container.id,
                        onClick = {
                            onContainerSelect(
                                if (selectedContainerId == container.id) null else container.id,
                            )
                        },
                        leadingIcon = {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(Color(container.colorArgb)),
                            )
                        },
                        label = { Text(container.name) },
                    )
                }
            }
        }
    }
}

private fun DashboardSort.labelRes(): Int = when (this) {
    DashboardSort.CUSTOM -> R.string.dashboard_sort_default
    DashboardSort.RECENT -> R.string.dashboard_sort_recent
    DashboardSort.NAME -> R.string.dashboard_sort_name
}

@Composable
private fun WebAppCard(
    app: WebAppEntity,
    container: ContainerEntity?,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onPin: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val containerColor = container?.colorArgb ?: WebAppRepository.DEFAULT_CONTAINER_COLOR

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(184.dp)
            .clickable(onClick = onOpen),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                WebAppIcon(app = app, containerColor = containerColor, size = 48.dp)
                Spacer(modifier = Modifier.weight(1f))
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.action_more_options))
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_edit)) },
                            leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onEdit()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.dashboard_add_to_home)) },
                            leadingIcon = { Icon(Icons.Rounded.PushPin, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onPin()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_delete)) },
                            leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            },
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            Text(
                text = app.name,
                style = MaterialTheme.typography.titleMediumEmphasized,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = UrlNormalizer.host(app.startUrl) ?: app.startUrl,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun EmptyState(
    hasFilter: Boolean,
    onAdd: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 32.dp),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = Icons.Rounded.Language,
                contentDescription = null,
                modifier = Modifier.size(48.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(
                    if (hasFilter) R.string.dashboard_empty_filtered_title else R.string.dashboard_no_apps,
                ),
                style = MaterialTheme.typography.titleLargeEmphasized,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(
                    if (hasFilter) R.string.dashboard_empty_filtered_body else R.string.dashboard_empty_body,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!hasFilter) {
                Spacer(modifier = Modifier.height(20.dp))
                Button(onClick = onAdd) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.dashboard_add_app))
                }
            }
        }
    }
}
