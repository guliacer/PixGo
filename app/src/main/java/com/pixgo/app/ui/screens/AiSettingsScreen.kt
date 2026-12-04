package com.pixgo.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pixgo.app.R
import com.pixgo.app.core.ai.*
import com.pixgo.app.ui.components.*
import com.pixgo.app.ui.icons.Icon
import com.pixgo.app.ui.icons.PixGoIcons
import com.pixgo.app.ui.localization.pixGoStringResource as stringResource
import com.pixgo.app.ui.test.PixGoTestTags
import com.pixgo.app.viewmodel.AiSettingsViewModel

/** Mirrors SuYan's connection / credentials / model-list composition at phone and wide sizes. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
fun AiSettingsScreen(viewModel: AiSettingsViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsState()
    val draft = state.draft
    val selected = state.configuration.services.firstOrNull { it.id == draft.id }
    val focus = LocalFocusManager.current
    val clipboard = LocalClipboardManager.current
    val windowSize = LocalWindowInfo.current.containerSize
    val compactLandscape = with(LocalDensity.current) { windowSize.width.toDp() >= 720.dp && windowSize.height.toDp() < 480.dp }
    var keyVisible by remember(draft.id) { mutableStateOf(false) }
    var manualModel by rememberSaveable(draft.id) { mutableStateOf("") }
    var query by rememberSaveable(draft.id) { mutableStateOf("") }
    var candidateQuery by rememberSaveable { mutableStateOf("") }
    var checked by remember { mutableStateOf(emptySet<String>()) }
    var deleteService by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    var pendingNavigation by remember { mutableStateOf<String?>(null) }
    val navigate: (String) -> Unit = { target ->
        focus.clearFocus()
        viewModel.clearRevealedKey()
        if (target == "back") onBack() else viewModel.selectService(target.takeIf { it.isNotEmpty() })
    }
    val requestNavigation: (String) -> Unit = { target ->
        if (state.dirty) pendingNavigation = target else navigate(target)
    }
    BackHandler(enabled = state.dirty) { pendingNavigation = "back" }
    DisposableEffect(viewModel) { onDispose { viewModel.clearRevealedKey() } }
    LaunchedEffect(state.candidates) {
        candidateQuery = ""
        checked = draft.models.map { it.id }.filter { it in state.candidates }.toSet()
    }
    val canSave = !state.busy && draft.url.isNotBlank() &&
        (selected != null || draft.key.isNotBlank()) && draft.models.isNotEmpty() && (state.dirty || draft.id == null)
    val canDiscover = !state.busy && draft.url.isNotBlank() && (draft.key.isNotBlank() || selected != null)
    val models = draft.models.filter { it.id.contains(query, true) || it.displayName.contains(query, true) }
    val savedKey = selected != null && draft.key.isEmpty()
    val keyValue = draft.key.ifEmpty { state.revealedKey.orEmpty() }
    val renameAction = { name = draft.name; rename = true; Unit }

    val credentials: @Composable () -> Unit = {
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth().testTag(PixGoTestTags.AI_SERVICE_EDITOR)) {
            Column {
                Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.ai_connection_current), Modifier.padding(start = 8.dp),
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton(renameAction, enabled = !state.busy, contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier.testTag(PixGoTestTags.AI_SERVICE_RENAME)) {
                            Text(draft.name.ifBlank { stringResource(R.string.ai_connection_new) },
                                Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleMedium,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.width(8.dp)); Icon(PixGoIcons.Edit, stringResource(R.string.ai_connection_rename), Modifier.size(16.dp))
                        }
                    }
                    Text(stringResource(R.string.ai_connection_enabled), style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(6.dp))
                    Switch(draft.enabled, viewModel::setEnabled, enabled = !state.busy,
                        modifier = Modifier.testTag(PixGoTestTags.AI_SERVICE_ENABLED))
                    Box {
                        IconButton({ menu = true }, enabled = !state.busy, modifier = Modifier.testTag(PixGoTestTags.AI_SERVICE_MENU)) {
                            Icon(PixGoIcons.MoreHoriz, stringResource(R.string.ai_connection_actions), Modifier.size(22.dp))
                        }
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.ai_connection_rename)) },
                                leadingIcon = { Icon(PixGoIcons.Edit, null, Modifier.size(18.dp)) }, onClick = { menu = false; renameAction() })
                            if (selected != null) DropdownMenuItem(text = { Text(stringResource(R.string.ai_delete)) },
                                leadingIcon = { Icon(PixGoIcons.Delete, null, Modifier.size(18.dp)) },
                                modifier = Modifier.testTag(PixGoTestTags.AI_SERVICE_DELETE), onClick = { menu = false; deleteService = true })
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                val urlField: @Composable (Modifier) -> Unit = { modifier ->
                    OutlinedTextField(draft.url, viewModel::setUrl, modifier.testTag("ai_service_url"),
                        label = { Text(stringResource(R.string.ai_base_url)) }, placeholder = { Text("https://api.example.com/v1") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        singleLine = true, enabled = !state.busy, textStyle = MaterialTheme.typography.bodyMedium,
                        trailingIcon = { IconButton({ clipboard.setText(AnnotatedString(draft.url)) }, enabled = draft.url.isNotBlank(),
                            modifier = Modifier.testTag(PixGoTestTags.AI_URL_COPY)) {
                            Icon(PixGoIcons.ContentCopy, stringResource(R.string.ai_connection_copy_url), Modifier.size(18.dp))
                        } })
                }
                val keyField: @Composable (Modifier) -> Unit = { modifier ->
                    OutlinedTextField(keyValue, viewModel::setKey, modifier.testTag("ai_service_key"),
                        label = { Text(stringResource(R.string.ai_api_key)) },
                        placeholder = { if (savedKey) Text(stringResource(R.string.ai_connection_key_saved)) },
                        supportingText = { if (savedKey) Text(stringResource(R.string.ai_config_saved_key), style = MaterialTheme.typography.labelSmall) },
                        visualTransformation = if (keyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        singleLine = true, enabled = !state.busy, textStyle = MaterialTheme.typography.bodyMedium,
                        trailingIcon = { IconButton({
                            keyVisible = !keyVisible
                            if (keyVisible && savedKey) viewModel.revealKey() else if (!keyVisible) viewModel.clearRevealedKey()
                        }, modifier = Modifier.testTag(PixGoTestTags.AI_KEY_VISIBILITY)) {
                            Icon(if (keyVisible) PixGoIcons.VisibilityOff else PixGoIcons.Visibility,
                                stringResource(if (keyVisible) R.string.ai_config_key_hide else R.string.ai_config_key_show), Modifier.size(20.dp))
                        } })
                }
                BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                    if (maxWidth >= 480.dp) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        urlField(Modifier.weight(1f)); keyField(Modifier.weight(1f))
                    } else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        urlField(Modifier.fillMaxWidth()); keyField(Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
    val modelHeader: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.ai_models), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            OutlinedButton({ focus.clearFocus(); viewModel.discover() }, enabled = canDiscover,
                contentPadding = PaddingValues(horizontal = 12.dp), modifier = Modifier.testTag(PixGoTestTags.AI_FETCH_MODELS)) {
                Icon(PixGoIcons.Refresh, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.ai_connection_query))
            }
        }
        if (draft.models.size > 6 || query.isNotBlank()) OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().testTag(PixGoTestTags.AI_MODEL_SEARCH),
            placeholder = { Text(stringResource(R.string.ai_config_search)) }, singleLine = true)
        if (draft.models.isEmpty()) Text(stringResource(R.string.ai_config_select_before_save),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        else Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 16.dp, top = 6.dp, bottom = 4.dp)) {
            Text(stringResource(R.string.ai_connection_model), Modifier.weight(1f), style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(R.string.ai_connection_default), style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    val manual: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(manualModel, { manualModel = it }, Modifier.weight(1f).testTag(PixGoTestTags.AI_MODEL_MANUAL_INPUT),
                label = { Text(stringResource(R.string.ai_manual_model)) }, placeholder = { Text(stringResource(R.string.ai_connection_manual_hint)) },
                singleLine = true, enabled = !state.busy, textStyle = MaterialTheme.typography.bodyMedium)
            FilledTonalIconButton({ viewModel.addModels(listOf(manualModel.trim())); manualModel = ""; focus.clearFocus() },
                enabled = !state.busy && manualModel.isNotBlank(), modifier = Modifier.size(48.dp).testTag(PixGoTestTags.AI_MODEL_MANUAL_ADD)) {
                Icon(PixGoIcons.AddCircle, stringResource(R.string.ai_add_models), Modifier.size(22.dp))
            }
        }
    }
    PixGoScaffold(topBar = {
        PixGoTopAppBar(title = { Text(stringResource(R.string.ai_services_title)) },
            navigationIcon = { StudioBackButton({ requestNavigation("back") }, stringResource(R.string.ai_back)) },
            actions = { if (compactLandscape) {
                if (state.busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                TextButton({ focus.clearFocus(); keyVisible = false; viewModel.save() }, enabled = canSave,
                    modifier = Modifier.testTag(PixGoTestTags.AI_SAVE_SERVICE)) { Text(stringResource(R.string.ai_config_save)) }
            } })
    }, bottomBar = {
        if (!compactLandscape) Surface(color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                .imePadding().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (state.busy) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text(stringResource(if (state.operation == "FETCH") R.string.ai_config_fetching else R.string.ai_connection_saving),
                        Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    if (state.operation == "FETCH") TextButton(viewModel::cancelOperation) { Text(stringResource(R.string.ai_cancel)) }
                }
                if (state.error.isNotBlank()) AiError(state.error)
                if (state.status == "SAVED") Text(stringResource(R.string.ai_config_saved), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary)
                Button({ focus.clearFocus(); keyVisible = false; viewModel.save() }, enabled = canSave,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(PixGoTestTags.AI_SAVE_SERVICE)) {
                    Text(stringResource(R.string.ai_config_save_all))
                }
            }
        }
    }) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding).testTag(PixGoTestTags.AI_SETTINGS_ROOT)) {
            val wide = maxWidth >= 720.dp
            val sidebarWidth = if (maxWidth >= 1000.dp) 220.dp else 176.dp
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(if (wide) 16.dp else 0.dp)) {
                if (wide) AiConnectionList(state.configuration.services, draft.id, state.busy,
                    { requestNavigation(it) }, { requestNavigation("") }, Modifier.width(sidebarWidth).fillMaxHeight())
                LazyColumn(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 16.dp),
                    contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (compactLandscape && state.error.isNotBlank()) item { AiError(state.error) }
                    if (compactLandscape && state.busy && state.operation == "FETCH") item {
                        TextButton(viewModel::cancelOperation) { Text(stringResource(R.string.ai_cancel)) }
                    }
                    if (!wide) item { AiConnectionSelector(state.configuration.services, draft.id, state.busy,
                        { requestNavigation(it) }, { requestNavigation("") }) }
                    item { credentials() }
                    item { modelHeader() }
                    items(models, key = { it.id }) { model ->
                        val isDefault = model.id == if (model.modelType == AiModelType.TEXT) draft.textDefaultId else draft.imageDefaultId
                        AiConfigurationModelRow(model, isDefault, !state.busy, viewModel::setModelType,
                            { viewModel.setDefault(model.id) }, { viewModel.removeModel(model.id) })
                    }
                    if (draft.models.isNotEmpty() && models.isEmpty()) item {
                        Text(stringResource(R.string.ai_config_no_matches), Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall)
                    }
                    item { manual() }
                }
            }
        }
    }
    if (rename) AlertDialog(modifier = Modifier.semantics { testTagsAsResourceId = true }, onDismissRequest = { rename = false },
        title = { Text(stringResource(R.string.ai_connection_rename)) },
        text = { OutlinedTextField(name, { name = it }, singleLine = true, label = { Text(stringResource(R.string.ai_service_name)) },
            modifier = Modifier.testTag("ai_service_name")) },
        confirmButton = { TextButton({ viewModel.setName(name.trim()); rename = false }, enabled = name.isNotBlank()) { Text(stringResource(R.string.ai_connection_done)) } },
        dismissButton = { TextButton({ rename = false }) { Text(stringResource(R.string.ai_connection_cancel)) } })
    if (state.candidates.isNotEmpty()) ModalBottomSheet(onDismissRequest = viewModel::clearCandidates,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.82f).padding(horizontal = 20.dp).imePadding().semantics { testTagsAsResourceId = true }.testTag(PixGoTestTags.AI_MODEL_CANDIDATES), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.ai_select_models), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                IconButton(viewModel::clearCandidates) { Icon(PixGoIcons.Close, stringResource(R.string.ai_back)) }
            }
            OutlinedTextField(candidateQuery, { candidateQuery = it }, Modifier.fillMaxWidth().testTag(PixGoTestTags.AI_MODEL_CANDIDATE_SEARCH),
                placeholder = { Text(stringResource(R.string.ai_config_search)) }, singleLine = true)
            val candidates = state.candidates.filter { it.contains(candidateQuery, true) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.ai_config_checked, checked.size), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                TextButton({ checked = checked + candidates }) { Text(stringResource(R.string.ai_config_check_all)) }
                TextButton({ checked = checked - candidates.toSet() }) { Text(stringResource(R.string.ai_config_uncheck_all)) }
            }
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(candidates, key = { it }) { id ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(id in checked, role = Role.Checkbox,
                        onValueChange = { checked = if (it) checked + id else checked - id }).testTag(PixGoTestTags.aiCandidateModel(id)),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Checkbox(id in checked, null)
                        Text(id, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Button({ viewModel.addModels(checked.toList()) }, enabled = checked.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().testTag(PixGoTestTags.AI_MODEL_CANDIDATE_APPLY)) { Text(stringResource(R.string.ai_add_to_configuration)) }
            Spacer(Modifier.height(8.dp))
        }
    }
    if (deleteService && selected != null) AlertDialog(onDismissRequest = { deleteService = false },
        title = { Text(stringResource(R.string.ai_delete_service_title)) }, text = { Text(selected.name) },
        confirmButton = { TextButton({ viewModel.removeService(selected.id); deleteService = false }) { Text(stringResource(R.string.ai_delete)) } },
        dismissButton = { TextButton({ deleteService = false }) { Text(stringResource(R.string.ai_back)) } })
    pendingNavigation?.let { target -> AlertDialog(onDismissRequest = { pendingNavigation = null },
        title = { Text(stringResource(R.string.ai_discard_title)) }, text = { Text(stringResource(R.string.ai_discard_message)) },
        confirmButton = { TextButton({ pendingNavigation = null; navigate(target) }) { Text(stringResource(R.string.ai_discard)) } },
        dismissButton = { TextButton({ pendingNavigation = null }) { Text(stringResource(R.string.ai_keep_editing)) } }) }
}
