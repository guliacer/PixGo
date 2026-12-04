package com.pixgo.app.ui.screens

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext

import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pixgo.app.R
import com.pixgo.app.core.ai.*
import com.pixgo.app.core.asset.AssetSummary
import com.pixgo.app.data.AiJobRecord
import com.pixgo.app.ui.components.*
import com.pixgo.app.ui.icons.Icon
import com.pixgo.app.ui.icons.PixGoIcons
import com.pixgo.app.ui.localization.pixGoStringResource as stringResource
import com.pixgo.app.ui.test.PixGoTestTags
import com.pixgo.app.viewmodel.AiPhotoTarget
import com.pixgo.app.viewmodel.AiRetouchUiState
import com.pixgo.app.viewmodel.AiRetouchViewModel
import org.json.JSONArray
import org.json.JSONObject

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
fun AiRetouchScreen(viewModel: AiRetouchViewModel, onBack: () -> Unit, onConfigure: () -> Unit, onViewImage: (String) -> Unit) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    val shareTitle = stringResource(R.string.ai_share_work)
    LaunchedEffect(state.shareUri) {
        if (state.shareUri.isNotBlank()) {
            val uri = Uri.parse(state.shareUri)
            try {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/*"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    clipData = ClipData.newRawUri("artwork", uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(intent, shareTitle))
            } catch (_: android.content.ActivityNotFoundException) { viewModel.shareFailed() }
            finally { viewModel.consumeShare() }
        }
    }
    var creationMode by rememberSaveable { mutableStateOf(false) }
    var focus by rememberSaveable { mutableIntStateOf(0) }
    var picker by rememberSaveable { mutableStateOf("") }
    var modelPicker by rememberSaveable { mutableStateOf("") }
    var replacingReference by rememberSaveable { mutableStateOf("") }
    var referenceScope by rememberSaveable { mutableStateOf("") }
    var showTemplates by rememberSaveable { mutableStateOf(false) }
    var selectedVersion by rememberSaveable { mutableStateOf("") }
    var phoneTarget by rememberSaveable { mutableStateOf(AiPhotoTarget.SOURCE) }
    var phoneReplacement by rememberSaveable { mutableStateOf("") }
    val referenceSlots = 5 - if (creationMode) state.creationReferences.size else state.referenceIds.size
    val singlePhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.importPhonePhotos(listOf(uri), phoneTarget, phoneReplacement)
        phoneReplacement = ""
    }
    val multiplePhotos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(referenceSlots.coerceIn(2, 5))) { uris ->
        viewModel.importPhonePhotos(uris, phoneTarget)
    }
    fun pickPhone(target: AiPhotoTarget, replaceId: String = "") {
        if (state.submitting || state.importingPhotos) return
        phoneTarget = target
        phoneReplacement = replaceId
        val request = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        try {
            if (target == AiPhotoTarget.SOURCE || replaceId.isNotBlank() || referenceSlots <= 1) singlePhoto.launch(request)
            else multiplePhotos.launch(request)
        } catch (_: android.content.ActivityNotFoundException) { viewModel.photoPickerFailed() }
    }
    fun pickLibrary(target: AiPhotoTarget, replaceId: String) {
        replacingReference = replaceId
        picker = when (target) { AiPhotoTarget.SOURCE -> "source"; AiPhotoTarget.REFERENCE -> "reference"; AiPhotoTarget.CREATION -> "creation" }
    }
    val photosScroll = rememberScrollState()
    val analysisScroll = rememberScrollState()
    val resultsScroll = rememberScrollState()
    val busy = state.submitting || state.importingPhotos || state.jobs.any { (it.sourceAssetId == state.sourceId || it.versionRootId == state.sourceId) && it.status in setOf("PENDING", "RUNNING") }
    fun view(asset: AssetSummary) { viewModel.prepareViewer(asset)?.let(onViewImage) }
    val images: @Composable () -> Unit = {
        PhotoInputs(state, viewModel, busy, { pickPhone(AiPhotoTarget.SOURCE) },
            { pickPhone(AiPhotoTarget.REFERENCE) },
            { pickPhone(AiPhotoTarget.REFERENCE, it) }, ::pickLibrary, { referenceScope = it }, ::view)
        TemplateSummary(state) { if (!busy) showTemplates = true }
        SupplementalInstruction(state.instruction, viewModel::setInstruction, !busy)
    }
    val analysis: @Composable () -> Unit = {
        AnalysisPanel(state, viewModel, busy, { modelPicker = "analysis" }, onConfigure)
    }
    val results: @Composable () -> Unit = {
        PromptPanel(state, viewModel, busy, { modelPicker = "edit" }, onConfigure)
        ArtworkPanel(state, viewModel, selectedVersion, { selectedVersion = it }, busy, ::view)
    }
    PixGoScaffold(topBar = {
        PixGoTopAppBar(title = {
            Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(R.string.ai_title, R.string.ai_creation_title).forEachIndexed { index, title ->
                    val selected = creationMode == (index == 1)
                    Surface(color = if (selected) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent,
                        shape = MaterialTheme.shapes.medium) {
                        Box(Modifier.selectable(selected, role = Role.Tab, onClick = { creationMode = index == 1 })
                            .testTag(if (index == 0) "ai_mode_edit" else "ai_mode_generate")
                            .heightIn(min = 48.dp).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                            Text(stringResource(title), style = MaterialTheme.typography.titleSmall,
                                color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }, navigationIcon = {
            StudioBackButton(onBack, stringResource(R.string.ai_back))
        }, actions = {
            IconButton(onClick = onConfigure, modifier = Modifier.testTag(PixGoTestTags.AI_CONFIGURE)) {
                Icon(PixGoIcons.Settings,
                    stringResource(R.string.ai_services_title), Modifier.size(22.dp))
            }
        })
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).semantics { testTagsAsResourceId = true }) {
            if (creationMode) AiGenerationWorkspace(state, viewModel, { modelPicker = "generate" }, onConfigure, { pickPhone(AiPhotoTarget.CREATION) }, { pickLibrary(AiPhotoTarget.CREATION, "") }, ::view)
            else BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val compactLabels = maxWidth < 380.dp || LocalConfiguration.current.fontScale > 1.15f
                if (maxWidth >= 700.dp) {
                    Row(Modifier.fillMaxSize().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        Column(Modifier.weight(1f).fillMaxHeight()) {
                            Column(Modifier.weight(1f).verticalScroll(photosScroll).padding(top = 16.dp, bottom = 20.dp),
                                verticalArrangement = Arrangement.spacedBy(24.dp)) { images() }
                        }
                        Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(analysisScroll).padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) { analysis() }
                        Column(Modifier.weight(1.15f).fillMaxHeight().verticalScroll(resultsScroll).padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) { results() }
                    }
                } else {
                    Column(Modifier.fillMaxSize()) {
                        WorkspaceSteps(focus, compactLabels) { focus = it }
                        if (focus != 0 && state.sourceId.isNotBlank()) CompactPhotoStrip(state, viewModel) { focus = 0 }
                        Column(Modifier.weight(1f).fillMaxWidth()
                            .verticalScroll(when (focus) { 0 -> photosScroll; 1 -> analysisScroll; else -> resultsScroll })
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(if (focus == 0) 16.dp else 12.dp)) {
                            when (focus) {
                                0 -> images()
                                1 -> { analysis(); if (state.prompt.isNotBlank()) Button({ focus = 2 }, Modifier.fillMaxWidth().testTag("ai_open_prompt")) { Text(stringResource(R.string.ai_workspace_results)) } }
                                else -> results()
                            }
                        }
                        if (focus == 0) AnalysisEntry(state.sourceId.isNotBlank()) { focus = 1 }
                    }
                }
            }
        }
    }
    if (picker.isNotBlank()) PhotoPicker(stringResource(when {
        picker == "source" -> R.string.ai_pick_source
        replacingReference.isNotBlank() -> R.string.ai_replace_reference
        else -> R.string.ai_add_reference
    }), state.assets.filter {
        picker == "source" || (picker == "creation" && it.asset.assetId !in state.creationReferences) ||
            (picker == "reference" && it.asset.assetId != state.sourceId && it.asset.assetId !in state.referenceIds)
    }, viewModel, {
        val target = when (picker) { "source" -> AiPhotoTarget.SOURCE; "creation" -> AiPhotoTarget.CREATION; else -> AiPhotoTarget.REFERENCE }
        val previous = replacingReference
        picker = ""; replacingReference = ""
        pickPhone(target, previous)
    }, { picker = ""; replacingReference = "" }) { asset ->
        when (picker) {
            "source" -> viewModel.setSource(asset.asset.assetId)
            "creation" -> viewModel.setCreationReferences(state.creationReferences + asset.asset.assetId)
            else -> if (replacingReference.isNotBlank()) viewModel.replaceReference(replacingReference, asset.asset.assetId)
                else viewModel.addReference(asset.asset.assetId)
        }
        picker = ""; replacingReference = ""
    }
    if (showTemplates) TemplatePicker(state.templateId, { showTemplates = false }) { id, brief -> viewModel.selectTemplate(id, brief); showTemplates = false }
    if (modelPicker.isNotBlank()) ModelPicker(state.configuration, when (modelPicker) { "generate" -> AiCapability.GENERATE; "edit" -> AiCapability.EDIT; else -> AiCapability.VISION },
        { modelPicker = "" }, onConfigure) { selection -> if (modelPicker == "generate") viewModel.selectCreationModel(selection) else viewModel.selectModel(selection, modelPicker == "edit"); modelPicker = "" }
    if (referenceScope.isNotBlank()) ModalBottomSheet(onDismissRequest = { referenceScope = "" }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.ai_scopes), style = MaterialTheme.typography.titleLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(state.referenceIds, key = { it }) { id ->
                FilterChip(referenceScope == id, { referenceScope = id }, label = { Text(stringResource(R.string.ai_reference_number, state.referenceIds.indexOf(id) + 1)) })
            } }
            val scopes = runCatching { JSONObject(state.scopes).optJSONArray(referenceScope)?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() } }.getOrNull().orEmpty()
            listOf("style" to R.string.ai_style, "color" to R.string.ai_color, "lighting" to R.string.ai_light,
                "person" to R.string.ai_person, "outfit" to R.string.ai_clothing, "background" to R.string.ai_background,
                "composition" to R.string.ai_composition, "material" to R.string.ai_texture).forEach { (key, label) ->
                Row(Modifier.fillMaxWidth().clickable { viewModel.setScopes(referenceScope, if (key in scopes) scopes - key else scopes + key) }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(key in scopes, { checked -> viewModel.setScopes(referenceScope, if (checked) scopes + key else scopes - key) })
                    Text(stringResource(label))
                }
            }
            TextButton({ referenceScope = "" }) { Text(stringResource(R.string.ai_close)) }
        }
    }
}

@Composable
private fun WorkspaceSteps(focus: Int, compact: Boolean, select: (Int) -> Unit) {
    val labels = if (compact) listOf(R.string.ai_focus_photos_short, R.string.ai_focus_analysis_short, R.string.ai_focus_results_short)
        else listOf(R.string.ai_workspace_photos, R.string.ai_workspace_analysis, R.string.ai_workspace_results)
    Row(Modifier.fillMaxWidth().selectableGroup().padding(horizontal = 12.dp)) {
        labels.forEachIndexed { index, label ->
            Box(Modifier.weight(1f).heightIn(min = 48.dp).selectable(focus == index, role = Role.Tab,
                onClick = { select(index) }).testTag("ai_focus_$index"), contentAlignment = Alignment.Center) {
                Text(stringResource(label), Modifier.padding(horizontal = 4.dp, vertical = 12.dp),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (focus == index) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                if (focus == index) Box(Modifier.align(Alignment.BottomCenter).width(24.dp).height(3.dp)
                    .clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.primary))
            }
        }
    }
}

@Composable
private fun AnalysisEntry(enabled: Boolean, open: () -> Unit) {
    val hasBottomNavigation = LocalPixGoBottomNavigation.current
    Surface(color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxWidth().imePadding()
            .then(if (hasBottomNavigation) Modifier else Modifier.navigationBarsPadding())
            .padding(horizontal = 20.dp, vertical = 12.dp)) {
            Button(open, Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag(PixGoTestTags.AI_OPEN_ANALYSIS),
                enabled = enabled, shape = MaterialTheme.shapes.medium) {
                Text(stringResource(R.string.ai_workspace_analysis))
            }
        }
    }
}

@Composable
private fun SupplementalInstruction(value: String, change: (String) -> Unit, enabled: Boolean) {
    var focused by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.ai_template_extra), style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextField(value, change, Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }.testTag("ai_instruction"),
            placeholder = { Text(stringResource(R.string.ai_instruction_hint), style = MaterialTheme.typography.bodyMedium) },
            minLines = if (focused) 3 else 2, maxLines = 5, enabled = enabled,
            shape = MaterialTheme.shapes.medium, textStyle = MaterialTheme.typography.bodyMedium,
            colors = TextFieldDefaults.colors(focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent))
    }
}

@Composable
private fun PhotoInputs(state: AiRetouchUiState, vm: AiRetouchViewModel, busy: Boolean,
    pickSource: () -> Unit, pickReference: () -> Unit, replaceReference: (String) -> Unit,
    library: (AiPhotoTarget, String) -> Unit, scope: (String) -> Unit, view: (AssetSummary) -> Unit) {
    val source = state.assets.firstOrNull { it.asset.assetId == state.sourceId }
    val reference = state.assets.firstOrNull { it.asset.assetId == state.referenceIds.firstOrNull() }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.ai_photo_materials), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            if (reference != null) Row(Modifier.clip(MaterialTheme.shapes.small)
                .clickable(enabled = !busy && state.referenceIds.size < 5, role = Role.Button, onClick = pickReference)
                .padding(vertical = 8.dp).testTag(PixGoTestTags.AI_ADD_REFERENCE), verticalAlignment = Alignment.CenterVertically) {
                Icon(PixGoIcons.AddCircle, null, Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.ai_add_reference_short), style = MaterialTheme.typography.labelMedium)
            }
        }
        if (state.importingPhotos) {
            LinearProgressIndicator(Modifier.fillMaxWidth().testTag(PixGoTestTags.AI_PHOTO_IMPORT))
            Text(stringResource(R.string.ai_importing_photos), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (state.error.isNotBlank()) AiError(state.error)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                PhotoMaterial(source, stringResource(R.string.ai_source), vm, "ai_source_photo",
                    canPick = !busy, pick = pickSource, view = view, change = if (!busy && source != null) pickSource else null)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(pickSource, Modifier.weight(1f).testTag(PixGoTestTags.AI_PICK_SOURCE), enabled = !busy) {
                        Text(stringResource(if (source == null) R.string.ai_pick_source else R.string.ai_replace_source), style = MaterialTheme.typography.labelLarge)
                    }
                    IconButton({ library(AiPhotoTarget.SOURCE, "") }, enabled = !busy, modifier = Modifier.testTag(PixGoTestTags.AI_LIBRARY_SOURCE)) {
                        Icon(PixGoIcons.PhotoLibrary, stringResource(R.string.ai_library_source), Modifier.size(20.dp))
                    }
                }
            }
            Column(Modifier.weight(1f)) {
                PhotoMaterial(reference, stringResource(R.string.ai_reference), vm, PixGoTestTags.AI_REFERENCE_PHOTO,
                    canPick = !busy && source != null, pick = pickReference, view = view,
                    remove = if (!busy && reference != null) ({ vm.removeReference(reference.asset.assetId) }) else null,
                    scope = if (!busy && reference != null) ({ scope(reference.asset.assetId) }) else null)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton({ if (reference == null) pickReference() else replaceReference(reference.asset.assetId) },
                        Modifier.weight(1f).testTag(PixGoTestTags.AI_PICK_REFERENCE), enabled = !busy && source != null) {
                        Text(stringResource(if (reference == null) R.string.ai_add_reference else R.string.ai_replace_reference), style = MaterialTheme.typography.labelLarge)
                    }
                    IconButton({ library(AiPhotoTarget.REFERENCE, reference?.asset?.assetId.orEmpty()) }, enabled = !busy && source != null,
                        modifier = Modifier.testTag(PixGoTestTags.AI_LIBRARY_REFERENCE)) {
                        Icon(PixGoIcons.PhotoLibrary, stringResource(R.string.ai_library_reference), Modifier.size(20.dp))
                    }
                }
            }
        }
        if (state.referenceIds.size > 1) LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(state.referenceIds.drop(1), key = { it }) { id ->
                val item = state.assets.firstOrNull { it.asset.assetId == id }
                Column(Modifier.width(112.dp)) {
                    PhotoMaterial(item, (state.referenceIds.indexOf(id) + 1).toString(), vm,
                        "ai_reference_photo_$id", canPick = false, pick = {}, view = view,
                        remove = if (!busy) ({ vm.removeReference(id) }) else null,
                        scope = if (!busy) ({ scope(id) }) else null)
                    TextButton({ replaceReference(id) }, Modifier.fillMaxWidth(), enabled = !busy) {
                        Text(stringResource(R.string.ai_replace_reference), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun PhotoMaterial(asset: AssetSummary?, label: String, vm: AiRetouchViewModel, tag: String,
    canPick: Boolean, pick: () -> Unit, view: (AssetSummary) -> Unit, change: (() -> Unit)? = null,
    remove: (() -> Unit)? = null, scope: (() -> Unit)? = null) {
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth().aspectRatio(0.8f).testTag(tag)) {
        Box(Modifier.fillMaxSize()) {
            if (asset != null) {
                Box(Modifier.fillMaxSize().clickable { view(asset) }) {
                    AssetPhoto(asset, vm::thumbnail, Modifier.fillMaxSize(), ContentScale.Crop)
                }
            } else Column(Modifier.fillMaxSize().clickable(enabled = canPick, onClick = pick).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(if (tag == "ai_source_photo") PixGoIcons.PhotoLibrary else PixGoIcons.AddCircle, null,
                    Modifier.size(28.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(if (tag == "ai_source_photo") R.string.ai_no_source else R.string.ai_no_reference),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Surface(Modifier.align(Alignment.TopStart).padding(8.dp), shape = MaterialTheme.shapes.extraSmall,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)) {
                Text(label, Modifier.padding(horizontal = 8.dp, vertical = 5.dp), style = MaterialTheme.typography.labelSmall)
            }
            if (change != null || remove != null) Surface(Modifier.align(Alignment.TopEnd).padding(6.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f), shape = MaterialTheme.shapes.extraLarge) {
                IconButton(onClick = change ?: remove!!, modifier = Modifier.size(40.dp)) {
                    Icon(if (change != null) PixGoIcons.Refresh else PixGoIcons.Close,
                        stringResource(if (change != null) R.string.ai_replace_source else R.string.ai_delete), Modifier.size(18.dp))
                }
            }
            if (scope != null) Surface(Modifier.align(Alignment.BottomEnd).padding(6.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f), shape = MaterialTheme.shapes.extraLarge) {
                IconButton(scope, Modifier.size(40.dp).testTag(PixGoTestTags.AI_REFERENCE_SCOPES)) {
                    Icon(PixGoIcons.Settings, stringResource(R.string.ai_scopes), Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun CompactPhotoStrip(state: AiRetouchUiState, vm: AiRetouchViewModel, open: () -> Unit) {
    Surface(onClick = open, color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth().testTag("ai_compact_photos")) {
        Row(Modifier.padding(horizontal = 18.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val source = state.assets.firstOrNull { it.asset.assetId == state.sourceId }
            AssetPhoto(source, vm::thumbnail, Modifier.size(48.dp).clip(MaterialTheme.shapes.small))
            Column(Modifier.weight(1f)) {
                Text(source?.asset?.displayName ?: stringResource(R.string.ai_no_source), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
                val template = AiPhotoTemplates.style(state.templateId)
                Text(template?.let { stringResource(it.title) } ?: stringResource(R.string.ai_template_none), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
            Text(stringResource(R.string.ai_reference_count, state.referenceIds.size), style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun TemplateSummary(state: AiRetouchUiState, open: () -> Unit) {
    val template = AiPhotoTemplates.style(state.templateId)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.ai_choose_style), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Row(Modifier.clip(MaterialTheme.shapes.small).clickable(role = Role.Button, onClick = open).padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.ai_style_view_all), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Icon(PixGoIcons.ChevronRight, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
            }
        }
        Surface(onClick = open, modifier = Modifier.fillMaxWidth().testTag("ai_templates"),
            shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface) {
            Row(Modifier.heightIn(min = 88.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                if (template != null) AiStylePreviewImage(template, Modifier.size(88.dp).clip(MaterialTheme.shapes.medium))
                else Box(Modifier.size(88.dp).clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainerLow),
                    contentAlignment = Alignment.Center) {
                    Icon(PixGoIcons.Photo, null, Modifier.size(28.dp), tint = MaterialTheme.colorScheme.primary)
                }
                Column(Modifier.weight(1f).padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(template?.let { stringResource(it.title) } ?: stringResource(R.string.ai_template_none),
                        style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(template?.let { stringResource(it.brief).substringBefore("，").substringBefore("；").substringBefore(";").substringBefore(",").substringBefore("、") }
                        ?: stringResource(R.string.ai_free_style_hint),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Icon(PixGoIcons.ChevronRight, stringResource(R.string.ai_template_change),
                    Modifier.padding(end = 12.dp).size(18.dp), tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TemplatePicker(selectedId: String, dismiss: () -> Unit, select: (String, String) -> Unit) {
    var categoryId by rememberSaveable { mutableStateOf(AiPhotoTemplates.categoryFor(selectedId)?.id ?: "portrait") }
    var previewId by rememberSaveable { mutableStateOf<String?>(null) }
    val category = AiPhotoTemplates.categories.first { it.id == categoryId }
    val categoryScroll = rememberLazyListState()
    val configuration = LocalConfiguration.current
    val screenWidth = configuration.screenWidthDp
    val sheetFraction = if (configuration.screenHeightDp >= 700 && configuration.fontScale <= 1.15f) 0.82f else 0.94f
    LaunchedEffect(categoryId, screenWidth) {
        categoryScroll.scrollToItem(AiPhotoTemplates.categories.indexOf(category))
    }
    ModalBottomSheet(onDismissRequest = dismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().heightIn(max = configuration.screenHeightDp.dp * sheetFraction).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.ai_template_title), style = MaterialTheme.typography.titleLarge)
                    Text(stringResource(R.string.ai_style_browse_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(dismiss, Modifier.testTag(PixGoTestTags.AI_STYLE_BROWSER_CLOSE)) {
                    Icon(PixGoIcons.Close, stringResource(R.string.ai_close), Modifier.size(22.dp))
                }
            }
            LazyRow(state = categoryScroll, horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(AiPhotoTemplates.categories, key = { it.id }) { item ->
                FilterChip(item.id == categoryId, { categoryId = item.id }, border = null, shape = MaterialTheme.shapes.small,
                    colors = FilterChipDefaults.filterChipColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer),
                    label = { Text(stringResource(item.title), style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag(PixGoTestTags.aiStyleCategory(item.id)))
            } }
            BoxWithConstraints(Modifier.weight(1f, fill = false).fillMaxWidth()) {
                val regularColumns = when {
                    maxWidth >= 600.dp && configuration.fontScale <= 1.15f -> 4
                    maxWidth >= 380.dp && configuration.fontScale <= 1.15f -> 3
                    else -> 2
                }
                // Short landscape windows must fit an entire image and its title in the viewport.
                val cellRoom = (maxHeight - 64.dp * configuration.fontScale).coerceAtLeast(88.dp)
                val heightColumns = kotlin.math.ceil(((maxWidth + 10.dp) / (cellRoom + 10.dp)).toDouble()).toInt()
                val columns = if (maxWidth >= 520.dp && maxHeight < 240.dp)
                    maxOf(regularColumns, heightColumns).coerceAtMost(6) else regularColumns
                val cellWidth = (maxWidth - 10.dp * (columns - 1)) / columns
                val rows = (category.styles.size + columns - 1) / columns
                // Wrap six styles instead of stretching a small collection to a near-full-height sheet.
                val footerHeight = (42.dp * configuration.fontScale).coerceAtLeast(24.dp) + 16.dp
                val galleryHeight = (cellWidth + footerHeight) * rows + 10.dp * (rows - 1) + 8.dp
                key(categoryId) {
                    LazyVerticalGrid(GridCells.Fixed(columns), Modifier.fillMaxWidth().height(galleryHeight).testTag(PixGoTestTags.AI_STYLE_GRID), contentPadding = PaddingValues(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(category.styles, key = { it.id }) { style ->
                            AiPhotoStyleCard(style, selectedId == style.id) { previewId = style.id }
                        }
                    }
                }
            }
            TextButton({ select("", "") }, Modifier.align(Alignment.CenterHorizontally).testTag(PixGoTestTags.AI_STYLE_CLEAR)) { Text(stringResource(R.string.ai_template_clear)) }
        }
    }
    val preview = previewId?.let(AiPhotoTemplates::style)
    if (preview != null) {
        val brief = stringResource(preview.brief)
        AiStylePreviewDialog(preview, AiPhotoTemplates.categoryFor(preview.id)!!, selectedId == preview.id,
            dismiss = { previewId = null }, apply = { previewId = null; select(preview.id, brief) })
    }
}

@Composable
private fun AnalysisPanel(state: AiRetouchUiState, vm: AiRetouchViewModel, busy: Boolean, chooseModel: () -> Unit, configure: () -> Unit) {
    Text(stringResource(R.string.ai_workspace_analysis), style = MaterialTheme.typography.titleLarge)
    TextButton(chooseModel, enabled = !busy) { Text(modelLabel(state.configuration, state.analysisModel ?: state.configuration.defaultFor(AiModelUse.ANALYSIS)), maxLines = 2) }
    if (state.configuration.defaultFor(AiModelUse.ANALYSIS) == null && state.analysisModel == null) TextButton(configure) { Text(stringResource(R.string.ai_configure)) }
    Button(vm::startAnalysis, Modifier.fillMaxWidth().testTag(PixGoTestTags.AI_START_ANALYSIS), enabled = !busy && state.sourceId.isNotBlank() && (state.analysisModel ?: state.configuration.defaultFor(AiModelUse.ANALYSIS)) != null) { Text(stringResource(R.string.ai_start_analysis)) }
    if (busy) { LinearProgressIndicator(Modifier.fillMaxWidth()); Text(stringResource(R.string.ai_busy_status), style = MaterialTheme.typography.bodySmall) }
    if (state.error.isNotBlank()) AiError(state.error)
    val active = state.jobs.firstOrNull { it.jobId == state.analysisJobId }
    if (active != null && active.status != "SUCCEEDED") JobStatus(active, vm)
    val history = state.jobs.filter { it.kind == "ANALYZE" && it.status == "SUCCEEDED" && (state.sourceId.isBlank() || it.sourceAssetId == state.sourceId) }
    if (history.isNotEmpty()) {
        var showHistory by rememberSaveable { mutableStateOf(false) }
        TextButton({ showHistory = !showHistory }) { Text(stringResource(R.string.ai_analysis_history) + " (${history.size})") }
        if (showHistory) history.forEach { job ->
            OutlinedCard(onClick = { vm.restoreAnalysis(job) }, modifier = Modifier.fillMaxWidth(), enabled = !busy) {
                Column(Modifier.padding(12.dp)) {
                    Text(state.assets.firstOrNull { it.asset.assetId == job.sourceAssetId }?.asset?.displayName.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT).format(java.util.Date(job.createdAt)) + " · " + job.modelId, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
    if (state.analysisText.isNotBlank()) {
        val json = runCatching { JSONObject(state.analysisText) }.getOrNull()
        if (json == null) SelectionContainer { Text(state.analysisText, style = MaterialTheme.typography.bodyMedium) }
        else listOf("original" to R.string.ai_original_analysis, "references" to R.string.ai_reference_analysis,
            "differences" to R.string.ai_difference_analysis, "plan" to R.string.ai_final_plan).forEach { (key, title) ->
            var expanded by rememberSaveable(state.analysisJobId, key) { mutableStateOf(key == "original" || key == "plan") }
            OutlinedCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(14.dp)) {
                TextButton({ expanded = !expanded }, Modifier.fillMaxWidth()) { Text(stringResource(title), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall); Text(if (expanded) "−" else "+") }
                if (expanded) SelectionContainer { Text(json.optString(key), style = MaterialTheme.typography.bodyMedium) }
            } }
        }
    } else StudioEmptyState(stringResource(R.string.ai_analysis_pending), stringResource(R.string.ai_analysis_help))
}

@Composable
private fun PromptPanel(state: AiRetouchUiState, vm: AiRetouchViewModel, busy: Boolean, chooseModel: () -> Unit, configure: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    Text(stringResource(R.string.ai_prompt), style = MaterialTheme.typography.titleLarge)
    OutlinedTextField(state.prompt, vm::setPrompt, Modifier.fillMaxWidth().testTag(PixGoTestTags.AI_PROMPT), minLines = 5, maxLines = 12, enabled = !busy,
        label = { Text(stringResource(R.string.ai_prompt)) })
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        TextButton({ clipboard.setText(AnnotatedString(state.prompt)) }, enabled = state.prompt.isNotBlank(), modifier = Modifier.testTag("ai_copy_prompt")) { Text(stringResource(R.string.ai_prompt_copy), style = MaterialTheme.typography.labelMedium) }
        TextButton(vm::savePromptVersion, enabled = !busy && state.analysisJobId.isNotBlank() && state.prompt.isNotBlank()) { Text(stringResource(R.string.ai_prompt_save), style = MaterialTheme.typography.labelMedium) }
    }
    TextButton(vm::regeneratePrompt, enabled = !busy && state.analysisJobId.isNotBlank()) { Text(stringResource(R.string.ai_prompt_regenerate)) }
    val promptHistory = state.jobs.filter { it.sourceAssetId == state.sourceId && it.kind in setOf("PROMPT", "PROMPT_SAVED") && it.status == "SUCCEEDED" }
    if (promptHistory.isNotEmpty()) {
        var show by rememberSaveable { mutableStateOf(false) }
        TextButton({ show = !show }) { Text(stringResource(R.string.ai_prompt_history) + " (${promptHistory.size})") }
        if (show) promptHistory.forEach { job -> TextButton({ vm.usePromptVersion(job) }) { Text(job.prompt, maxLines = 2, overflow = TextOverflow.Ellipsis) } }
    }
    TextButton(chooseModel, enabled = !busy) { Text(modelLabel(state.configuration, state.editModel ?: state.configuration.defaultFor(AiModelUse.EDIT)), maxLines = 2) }
    if ((state.editModel ?: state.configuration.defaultFor(AiModelUse.EDIT)) == null) TextButton(configure) { Text(stringResource(R.string.ai_configure)) }
    Button(vm::confirmEdit, Modifier.fillMaxWidth().testTag(PixGoTestTags.AI_CONFIRM_EDIT),
        enabled = !busy && state.prompt.isNotBlank() && (state.editModel ?: state.configuration.defaultFor(AiModelUse.EDIT)) != null && state.jobs.any { it.jobId == state.analysisJobId && it.status == "SUCCEEDED" }) { Text(stringResource(R.string.ai_run_retouch)) }
    Text(stringResource(R.string.ai_original_safe), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (state.notice.isNotBlank()) Text(stringResource(if (state.notice == "EXPORTED") R.string.ai_export_success else R.string.ai_prompt_saved), color = MaterialTheme.colorScheme.primary)
    if (state.error.isNotBlank()) AiError(state.error)
}

@Composable
private fun ArtworkPanel(state: AiRetouchUiState, vm: AiRetouchViewModel, selectedId: String, select: (String) -> Unit, busy: Boolean, view: (AssetSummary) -> Unit) {
    val jobs = state.jobs.filter { state.sourceId.isNotBlank() && (it.sourceAssetId == state.sourceId || it.versionRootId == state.sourceId) }
    val versions = jobs.filter { it.kind == "EDIT" && it.status == "SUCCEEDED" }
    val selected = versions.firstOrNull { it.jobId == selectedId } ?: versions.firstOrNull()
    val result = state.assets.firstOrNull { it.asset.assetId == selected?.outputAssetId }
    val source = state.assets.firstOrNull { it.asset.assetId == state.sourceId }
    var compare by rememberSaveable { mutableIntStateOf(0) }
    var split by rememberSaveable { mutableFloatStateOf(0.5f) }
    Text(stringResource(R.string.ai_results), style = MaterialTheme.typography.titleLarge)
    jobs.firstOrNull { it.kind == "EDIT" && it.status != "SUCCEEDED" }?.let { JobStatus(it, vm) }
    if (result == null) { StudioEmptyState(stringResource(R.string.ai_versions_empty), stringResource(R.string.ai_versions_hint)); return }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(3) { mode ->
        FilterChip(compare == mode, { compare = mode }, label = { Text(stringResource(listOf(R.string.ai_compare_single, R.string.ai_compare_pair, R.string.ai_compare_slider)[mode])) })
    } }
    when (compare) {
        1 -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) { Text(stringResource(R.string.ai_source), style = MaterialTheme.typography.labelMedium); AssetPhoto(source, vm::thumbnail, Modifier.fillMaxWidth().aspectRatio(0.8f), ContentScale.Fit) }
            Column(Modifier.weight(1f)) { Text(stringResource(R.string.ai_view_result), style = MaterialTheme.typography.labelMedium); AssetPhoto(result, vm::thumbnail, Modifier.fillMaxWidth().aspectRatio(0.8f), ContentScale.Fit) }
        }
        2 -> {
            Box(Modifier.fillMaxWidth().aspectRatio(0.8f)) {
                AssetPhoto(result, vm::thumbnail, Modifier.fillMaxSize(), ContentScale.Fit)
                AssetPhoto(source, vm::thumbnail, Modifier.fillMaxSize().drawWithContent { clipRect(right = size.width * split) { this@drawWithContent.drawContent() } }, ContentScale.Fit)
                val dividerColor = MaterialTheme.colorScheme.primary
                androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
                    drawLine(dividerColor, androidx.compose.ui.geometry.Offset(size.width * split, 0f),
                        androidx.compose.ui.geometry.Offset(size.width * split, size.height), strokeWidth = 2.dp.toPx())
                }
            }
            Slider(split, { split = it }, modifier = Modifier.testTag("ai_compare_slider"))
        }
        else -> Card(onClick = { view(result) }, Modifier.fillMaxWidth().testTag("ai_open_result")) { AssetPhoto(result, vm::thumbnail, Modifier.fillMaxWidth().aspectRatio(0.8f), ContentScale.Fit) }
    }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.testTag("ai_version_strip")) { items(versions, key = { it.jobId }) { job ->
        val asset = state.assets.firstOrNull { it.asset.assetId == job.outputAssetId }
        OutlinedCard(onClick = { select(job.jobId) }, modifier = Modifier.width(92.dp), border = BorderStroke(if (job.jobId == selected?.jobId) 2.dp else 1.dp, MaterialTheme.colorScheme.primary)) {
            AssetPhoto(asset, vm::thumbnail, Modifier.fillMaxWidth().aspectRatio(1f))
            Text(if (job.isFinal) stringResource(R.string.ai_final_version) else "V${versions.size - versions.indexOf(job)}", Modifier.padding(8.dp), style = MaterialTheme.typography.labelMedium)
        }
    } }
    Text(selected?.modelId.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        TextButton({ vm.chooseFinal(selected!!.jobId) }, enabled = !busy) { Text(stringResource(if (selected?.isFinal == true) R.string.ai_final_version else R.string.ai_choose_final)) }
        TextButton({ vm.exportResult(result.asset.assetId) }, enabled = !busy) { Text(stringResource(R.string.ai_save_phone)) }
    }
    TextButton({ vm.shareResult(result.asset.assetId) }, enabled = !busy) { Text(stringResource(R.string.ai_share_work)) }
    ArtworkVersionComparison(listOfNotNull(source?.let { ArtworkComparisonItem(it.asset.assetId, stringResource(R.string.ai_source), it) }) + versions.mapNotNull { job -> state.assets.firstOrNull { it.asset.assetId == job.outputAssetId }?.let { ArtworkComparisonItem(it.asset.assetId, "V${versions.size - versions.indexOf(job)}", it) } }, vm::thumbnail, view)
    OutlinedButton({ vm.continueFrom(result.asset.assetId) }, Modifier.fillMaxWidth(), enabled = !busy && state.prompt.isNotBlank() && (state.editModel ?: state.configuration.defaultFor(AiModelUse.EDIT)) != null) { Text(stringResource(R.string.ai_continue_edit)) }
    var metadata by rememberSaveable { mutableStateOf(false) }
    TextButton({ metadata = !metadata }) { Text(stringResource(R.string.ai_version_metadata)) }
    if (metadata && selected != null) SelectionContainer { Text(selected.prompt, style = MaterialTheme.typography.bodySmall) }
}

@Composable
private fun JobStatus(job: AiJobRecord, vm: AiRetouchViewModel) {
    Text(stringResource(when (job.status) { "PENDING" -> R.string.ai_queued; "RUNNING" -> R.string.ai_running; "SUCCEEDED" -> R.string.ai_success; "CANCELLED" -> R.string.ai_cancelled; else -> R.string.ai_failed }), Modifier.testTag(PixGoTestTags.AI_JOB_STATUS))
    if (job.status in setOf("PENDING", "RUNNING")) TextButton({ vm.cancel(job.jobId) }) { Text(stringResource(R.string.ai_cancel)) }
    if (job.status == "FAILED") { AiError(job.errorCode); TextButton({ vm.retryJob(job.jobId) }) { Text(stringResource(R.string.ai_photo_retry)) } }
}

@Composable
private fun PhotoPicker(title: String, assets: List<AssetSummary>, vm: AiRetouchViewModel, fromPhone: () -> Unit, dismiss: () -> Unit, pick: (AssetSummary) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    AlertDialog(onDismissRequest = dismiss, title = { Text(title) }, text = {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(fromPhone, Modifier.fillMaxWidth().testTag(PixGoTestTags.AI_PHONE_PHOTOS)) {
                Icon(PixGoIcons.PhotoLibrary, null, Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.ai_phone_photos))
            }
            if (assets.isEmpty()) Text(stringResource(R.string.ai_library_empty_photos), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            else OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(R.string.ai_search_photos)) })
            LazyVerticalGrid(GridCells.Fixed(2), Modifier.fillMaxWidth().heightIn(max = 420.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(assets.filter { it.asset.displayName.contains(query, true) }, key = { it.asset.assetId }) { asset ->
                    Card(onClick = { pick(asset) }, modifier = Modifier.fillMaxWidth().testTag("ai_pick_${asset.asset.assetId}")) {
                        AssetPhoto(asset, vm::thumbnail, Modifier.fillMaxWidth().aspectRatio(1f))
                        Text(asset.asset.displayName, Modifier.padding(7.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }, confirmButton = { TextButton(dismiss) { Text(stringResource(R.string.ai_close)) } })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModelPicker(config: AiConfiguration, capability: AiCapability, dismiss: () -> Unit, configure: () -> Unit, pick: (AiModelSelection) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val services = config.services.filter { it.enabled }
    val type = if (capability == AiCapability.VISION || capability == AiCapability.TEXT) AiModelType.TEXT else AiModelType.IMAGE
    val available = services.sumOf { service -> service.models.count { it.enabled && it.modelType == type } }
    ModalBottomSheet(onDismissRequest = dismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.72f).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.ai_choose_model), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                TextButton({ dismiss(); configure() }) { Text(stringResource(R.string.ai_create_manage_models)) }
            }
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), placeholder = { Text(stringResource(R.string.ai_config_search)) }, singleLine = true)
            if (available == 0) Text(stringResource(R.string.ai_create_model_unavailable), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 20.dp)) {
                services.forEach { service ->
                    val models = service.models.filter { it.enabled && it.modelType == type && (it.id.contains(query, true) || it.displayName.contains(query, true) || service.name.contains(query, true)) }
                    if (models.isNotEmpty()) item { Text(service.name, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    items(models, key = { service.id + it.id }) { model ->
                        Surface(onClick = { pick(AiModelSelection(service.id, model.id)) }, shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(model.displayName, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(stringResource(if (type == AiModelType.TEXT) R.string.ai_model_type_text else R.string.ai_model_type_image),
                                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun modelLabel(config: AiConfiguration, selection: AiModelSelection?): String {
    val service = config.services.firstOrNull { it.id == selection?.serviceId }
    return if (selection == null || service == null) stringResource(R.string.ai_no_model) else service.name + " · " + selection.modelId
}
