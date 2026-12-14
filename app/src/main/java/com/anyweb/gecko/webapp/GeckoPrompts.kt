package com.anyweb.gecko.webapp

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.anyweb.gecko.R
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSession.PromptDelegate

/**
 * Creates a [PromptDelegate] backed by Material 3 dialogs and Android document pickers,
 * suitable for both [WebAppScreen] and embedded add-on settings pages.
 */
@Composable
fun rememberGeckoPromptDelegate(): PromptDelegate {
    val context = LocalContext.current
    var jsPrompt by remember { mutableStateOf<JsPrompt?>(null) }
    var filePrompt by remember { mutableStateOf<PromptDelegate.FilePrompt?>(null) }
    var pendingFileResult by remember { mutableStateOf<GeckoResult<PromptDelegate.PromptResponse>?>(null) }

    val singleFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        val prompt = filePrompt
        filePrompt = null
        val result = pendingFileResult
        pendingFileResult = null
        if (prompt == null || result == null) return@rememberLauncherForActivityResult
        result.complete(if (uri == null) prompt.dismiss() else prompt.confirm(context, uri))
    }

    val multipleFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        val prompt = filePrompt
        filePrompt = null
        val result = pendingFileResult
        pendingFileResult = null
        if (prompt == null || result == null) return@rememberLauncherForActivityResult
        result.complete(
            if (uris.isNullOrEmpty()) prompt.dismiss() else prompt.confirm(context, uris.toTypedArray()),
        )
    }

    val folderLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        val prompt = filePrompt
        filePrompt = null
        val result = pendingFileResult
        pendingFileResult = null
        if (prompt == null || result == null) return@rememberLauncherForActivityResult
        result.complete(if (uri == null) prompt.dismiss() else prompt.confirm(context, uri))
    }

    LaunchedEffect(filePrompt) {
        val prompt = filePrompt ?: return@LaunchedEffect
        val mimeTypes = prompt.mimeTypes?.takeIf { it.isNotEmpty() } ?: arrayOf("*/*")
        when (prompt.type) {
            PromptDelegate.FilePrompt.Type.SINGLE -> singleFileLauncher.launch(mimeTypes)
            PromptDelegate.FilePrompt.Type.MULTIPLE -> multipleFileLauncher.launch(mimeTypes)
            else -> folderLauncher.launch(null)
        }
    }

    val delegate = remember(context) {
        object : PromptDelegate {
            override fun onAlertPrompt(
                session: GeckoSession,
                prompt: PromptDelegate.AlertPrompt,
            ): GeckoResult<PromptDelegate.PromptResponse> {
                val result = GeckoResult<PromptDelegate.PromptResponse>()
                jsPrompt = JsPrompt.Message(
                    title = prompt.title,
                    message = prompt.message,
                    confirm = { result.complete(prompt.dismiss()) },
                    dismiss = { result.complete(prompt.dismiss()) },
                )
                return result
            }

            override fun onButtonPrompt(
                session: GeckoSession,
                prompt: PromptDelegate.ButtonPrompt,
            ): GeckoResult<PromptDelegate.PromptResponse> {
                val result = GeckoResult<PromptDelegate.PromptResponse>()
                jsPrompt = JsPrompt.Message(
                    title = prompt.title,
                    message = prompt.message,
                    buttonLabel = context.getString(R.string.action_continue),
                    confirm = {
                        result.complete(prompt.confirm(PromptDelegate.ButtonPrompt.Type.POSITIVE))
                    },
                    dismiss = { result.complete(prompt.dismiss()) },
                )
                return result
            }

            override fun onBeforeUnloadPrompt(
                session: GeckoSession,
                prompt: PromptDelegate.BeforeUnloadPrompt,
            ): GeckoResult<PromptDelegate.PromptResponse> {
                val result = GeckoResult<PromptDelegate.PromptResponse>()
                jsPrompt = JsPrompt.Message(
                    title = context.getString(R.string.prompt_leave_title),
                    message = context.getString(R.string.prompt_leave_body),
                    buttonLabel = context.getString(R.string.prompt_leave_action),
                    confirm = { result.complete(prompt.confirm(AllowOrDeny.ALLOW)) },
                    dismiss = { result.complete(prompt.confirm(AllowOrDeny.DENY)) },
                )
                return result
            }

            override fun onRepostConfirmPrompt(
                session: GeckoSession,
                prompt: PromptDelegate.RepostConfirmPrompt,
            ): GeckoResult<PromptDelegate.PromptResponse> {
                val result = GeckoResult<PromptDelegate.PromptResponse>()
                jsPrompt = JsPrompt.Message(
                    title = context.getString(R.string.prompt_repost_title),
                    message = context.getString(R.string.prompt_repost_body),
                    buttonLabel = context.getString(R.string.prompt_repost_action),
                    confirm = { result.complete(prompt.confirm(AllowOrDeny.ALLOW)) },
                    dismiss = { result.complete(prompt.confirm(AllowOrDeny.DENY)) },
                )
                return result
            }

            override fun onTextPrompt(
                session: GeckoSession,
                prompt: PromptDelegate.TextPrompt,
            ): GeckoResult<PromptDelegate.PromptResponse> {
                val result = GeckoResult<PromptDelegate.PromptResponse>()
                jsPrompt = JsPrompt.TextInput(
                    title = prompt.title,
                    message = prompt.message,
                    initial = prompt.defaultValue.orEmpty(),
                    confirm = { value -> result.complete(prompt.confirm(value)) },
                    dismiss = { result.complete(prompt.dismiss()) },
                )
                return result
            }

            override fun onAuthPrompt(
                session: GeckoSession,
                prompt: PromptDelegate.AuthPrompt,
            ): GeckoResult<PromptDelegate.PromptResponse> {
                val result = GeckoResult<PromptDelegate.PromptResponse>()
                jsPrompt = JsPrompt.AuthInput(
                    title = prompt.title,
                    message = prompt.message
                        ?: context.getString(R.string.prompt_auth_default_body),
                    initialUser = prompt.authOptions.username.orEmpty(),
                    confirm = { user, password ->
                        result.complete(prompt.confirm(user, password))
                    },
                    dismiss = { result.complete(prompt.dismiss()) },
                )
                return result
            }

            override fun onChoicePrompt(
                session: GeckoSession,
                prompt: PromptDelegate.ChoicePrompt,
            ): GeckoResult<PromptDelegate.PromptResponse> {
                val result = GeckoResult<PromptDelegate.PromptResponse>()
                val entries = flattenChoices(prompt.choices)
                val multiple = prompt.type == PromptDelegate.ChoicePrompt.Type.MULTIPLE
                jsPrompt = JsPrompt.Select(
                    title = prompt.title,
                    message = prompt.message,
                    entries = entries,
                    multiple = multiple,
                    confirmSingle = { id ->
                        result.complete(
                            if (id != null) prompt.confirm(id) else prompt.dismiss(),
                        )
                    },
                    confirmMultiple = { ids ->
                        result.complete(prompt.confirm(ids.toTypedArray()))
                    },
                    dismiss = { result.complete(prompt.dismiss()) },
                )
                return result
            }

            override fun onFilePrompt(
                session: GeckoSession,
                prompt: PromptDelegate.FilePrompt,
            ): GeckoResult<PromptDelegate.PromptResponse> {
                val result = GeckoResult<PromptDelegate.PromptResponse>()
                filePrompt = prompt
                pendingFileResult = result
                return result
            }
        }
    }

    jsPrompt?.let { prompt ->
        JsPromptDialog(
            prompt = prompt,
            onDismiss = {
                jsPrompt = null
                prompt.dismissAction()
            },
            onResolved = { jsPrompt = null },
        )
    }

    return delegate
}

private sealed interface ChoiceRow {
    data object Divider : ChoiceRow
    data class GroupHeader(val label: String) : ChoiceRow
    data class Option(
        val id: String,
        val label: String,
        val selected: Boolean,
        val disabled: Boolean,
    ) : ChoiceRow
}

private fun flattenChoices(
    choices: Array<PromptDelegate.ChoicePrompt.Choice>,
): List<ChoiceRow> = buildList {
    for (choice in choices) {
        if (choice.separator) {
            add(ChoiceRow.Divider)
            continue
        }
        val children = choice.items
        if (!children.isNullOrEmpty()) {
            if (!choice.label.isNullOrBlank()) {
                add(ChoiceRow.GroupHeader(choice.label))
            }
            for (child in children) {
                if (child.separator) {
                    add(ChoiceRow.Divider)
                } else {
                    add(
                        ChoiceRow.Option(
                            id = child.id,
                            label = child.label.ifBlank { child.id },
                            selected = child.selected,
                            disabled = choice.disabled || child.disabled,
                        ),
                    )
                }
            }
        } else {
            add(
                ChoiceRow.Option(
                    id = choice.id,
                    label = choice.label.ifBlank { choice.id },
                    selected = choice.selected,
                    disabled = choice.disabled,
                ),
            )
        }
    }
}

private sealed interface JsPrompt {
    val title: String?
    val message: String?

    fun dismissAction()

    class Message(
        override val title: String?,
        override val message: String?,
        val buttonLabel: String = "OK",
        private val confirm: () -> Unit,
        private val dismiss: () -> Unit,
    ) : JsPrompt {
        private var completed = false
        fun confirmAction() {
            if (completed) return
            completed = true
            confirm()
        }

        override fun dismissAction() {
            if (completed) return
            completed = true
            dismiss()
        }
    }

    class TextInput(
        override val title: String?,
        override val message: String?,
        val initial: String,
        private val confirm: (String) -> Unit,
        private val dismiss: () -> Unit,
    ) : JsPrompt {
        private var completed = false
        fun confirmAction(value: String) {
            if (completed) return
            completed = true
            confirm(value)
        }

        override fun dismissAction() {
            if (completed) return
            completed = true
            dismiss()
        }
    }

    class AuthInput(
        override val title: String?,
        override val message: String?,
        val initialUser: String,
        private val confirm: (String, String) -> Unit,
        private val dismiss: () -> Unit,
    ) : JsPrompt {
        private var completed = false
        fun confirmAction(user: String, password: String) {
            if (completed) return
            completed = true
            confirm(user, password)
        }

        override fun dismissAction() {
            if (completed) return
            completed = true
            dismiss()
        }
    }

    class Select(
        override val title: String?,
        override val message: String?,
        val entries: List<ChoiceRow>,
        val multiple: Boolean,
        private val confirmSingle: (String?) -> Unit,
        private val confirmMultiple: (List<String>) -> Unit,
        private val dismiss: () -> Unit,
    ) : JsPrompt {
        private var completed = false
        fun confirmSingleAction(id: String?) {
            if (completed) return
            completed = true
            confirmSingle(id)
        }

        fun confirmMultipleAction(ids: List<String>) {
            if (completed) return
            completed = true
            confirmMultiple(ids)
        }

        override fun dismissAction() {
            if (completed) return
            completed = true
            dismiss()
        }
    }
}

@Composable
private fun JsPromptDialog(
    prompt: JsPrompt,
    onDismiss: () -> Unit,
    onResolved: () -> Unit,
) {
    var text by remember(prompt) {
        mutableStateOf(
            when (prompt) {
                is JsPrompt.TextInput -> prompt.initial
                else -> ""
            },
        )
    }
    var user by remember(prompt) {
        mutableStateOf((prompt as? JsPrompt.AuthInput)?.initialUser.orEmpty())
    }
    var password by remember(prompt) { mutableStateOf("") }

    val selectableOptions = remember(prompt) {
        (prompt as? JsPrompt.Select)?.entries?.filterIsInstance<ChoiceRow.Option>().orEmpty()
    }
    var selectedId by remember(prompt) {
        mutableStateOf(
            selectableOptions.firstOrNull { it.selected }?.id
                ?: selectableOptions.firstOrNull { !it.disabled }?.id,
        )
    }
    val selectedIds = remember(prompt) {
        mutableStateListOf<String>().apply {
            addAll(selectableOptions.filter { it.selected }.map { it.id })
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = prompt.title?.takeIf { it.isNotBlank() }?.let { { Text(it) } },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                prompt.message?.takeIf { it.isNotBlank() }?.let { Text(it) }

                when (prompt) {
                    is JsPrompt.TextInput -> {
                        OutlinedTextField(
                            value = text,
                            onValueChange = { text = it },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    is JsPrompt.AuthInput -> {
                        OutlinedTextField(
                            value = user,
                            onValueChange = { user = it },
                            label = { Text(stringResource(R.string.prompt_username)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        )
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text(stringResource(R.string.prompt_password)) },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth(),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done,
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    prompt.confirmAction(user, password)
                                    onResolved()
                                },
                            ),
                        )
                    }

                    is JsPrompt.Select -> {
                        prompt.entries.forEach { row ->
                            when (row) {
                                ChoiceRow.Divider -> HorizontalDivider()

                                is ChoiceRow.GroupHeader -> {
                                    Text(
                                        text = row.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
                                    )
                                }

                                is ChoiceRow.Option -> {
                                    val isChecked = if (prompt.multiple) {
                                        row.id in selectedIds
                                    } else {
                                        selectedId == row.id
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(enabled = !row.disabled) {
                                                if (prompt.multiple) {
                                                    if (row.id in selectedIds) {
                                                        selectedIds.remove(row.id)
                                                    } else {
                                                        selectedIds.add(row.id)
                                                    }
                                                } else {
                                                    selectedId = row.id
                                                    prompt.confirmSingleAction(row.id)
                                                    onResolved()
                                                }
                                            }
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        if (prompt.multiple) {
                                            Checkbox(
                                                checked = isChecked,
                                                enabled = !row.disabled,
                                                onCheckedChange = { checked ->
                                                    if (checked) {
                                                        if (row.id !in selectedIds) selectedIds.add(row.id)
                                                    } else {
                                                        selectedIds.remove(row.id)
                                                    }
                                                },
                                            )
                                        } else {
                                            RadioButton(
                                                selected = isChecked,
                                                enabled = !row.disabled,
                                                onClick = {
                                                    selectedId = row.id
                                                    prompt.confirmSingleAction(row.id)
                                                    onResolved()
                                                },
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = row.label,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = if (row.disabled) {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    is JsPrompt.Message -> Unit
                }
            }
        },
        confirmButton = {
            if (prompt !is JsPrompt.Select || prompt.multiple) {
                TextButton(
                    onClick = {
                        when (prompt) {
                            is JsPrompt.TextInput -> prompt.confirmAction(text)
                            is JsPrompt.AuthInput -> prompt.confirmAction(user, password)
                            is JsPrompt.Select -> prompt.confirmMultipleAction(selectedIds.toList())
                            is JsPrompt.Message -> prompt.confirmAction()
                        }
                        onResolved()
                    },
                ) {
                    Text(
                        when (prompt) {
                            is JsPrompt.Message -> prompt.buttonLabel
                            else -> stringResource(R.string.action_ok)
                        },
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}
