package com.pixgo.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pixgo.app.R
import com.pixgo.app.core.ai.*
import com.pixgo.app.core.asset.AssetSummary
import com.pixgo.app.ui.components.*
import com.pixgo.app.ui.icons.Icon
import com.pixgo.app.ui.icons.PixGoIcons
import com.pixgo.app.ui.localization.pixGoStringResource as stringResource
import com.pixgo.app.ui.test.PixGoTestTags
import com.pixgo.app.viewmodel.AiRetouchUiState
import com.pixgo.app.viewmodel.AiRetouchViewModel

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun AiGenerationWorkspace(state: AiRetouchUiState, vm: AiRetouchViewModel, chooseModel: () -> Unit,
    configure: () -> Unit, pickReference: () -> Unit, pickLibrary: () -> Unit, view: (AssetSummary) -> Unit) {
    val allJobs = state.jobs.filter { it.kind == "GENERATE" }
    val rootId = state.creationRootId.ifBlank { allJobs.firstOrNull()?.versionRootId.orEmpty() }
    val jobs = allJobs.filter { it.versionRootId == rootId }
    val versions = jobs.filter { it.status == "SUCCEEDED" }
    val selected = versions.firstOrNull { it.jobId == state.creationSelectedId } ?: versions.firstOrNull()
    val asset = state.assets.firstOrNull { it.asset.assetId == selected?.outputAssetId }
    val busy = state.submitting || state.importingPhotos || state.jobs.any { it.status in setOf("PENDING", "RUNNING") && (it.kind == "GENERATE" || it.jobId == state.creationPromptJobId) }
    val config = state.configuration
    val selection = state.creationModel ?: config.defaultFor(AiModelUse.GENERATE)
    val service = config.services.firstOrNull { it.id == selection?.serviceId }
    val model = service?.models?.firstOrNull { it.id == selection?.modelId }
    val modelReady = service?.enabled == true && model?.enabled == true && model.modelType == AiModelType.IMAGE
    val referenceReady = modelReady
    val fields = service?.let { adapter(it).imageParameters }.orEmpty()
    val description = state.creationPrompt.ifBlank { state.creationInstruction }
    val clipboard = LocalClipboardManager.current
    var focus by rememberSaveable { mutableIntStateOf(if (asset != null) 1 else 0) }
    var parameter by rememberSaveable { mutableStateOf("") }
    var lastRoot by rememberSaveable { mutableStateOf(state.creationRootId) }
    LaunchedEffect(state.creationRootId) {
        if (lastRoot != state.creationRootId) {
            lastRoot = state.creationRootId
            if (state.creationRootId.isNotBlank()) focus = 1
        }
    }
    val inputScroll = rememberScrollState()
    val canvasScroll = rememberScrollState()
    val historyScroll = rememberScrollState()
    fun editDescription(text: String) { vm.setCreationPrompt(text); vm.setCreationInstruction("") }
    val prompt: @Composable () -> Unit = {
        AiWorkspaceSection(stringResource(R.string.ai_create_description)) {
            OutlinedTextField(description, ::editDescription, Modifier.fillMaxWidth().testTag("ai_creation_prompt"), minLines = 4, maxLines = 12,
                placeholder = { Text(stringResource(R.string.ai_create_placeholder)) }, shape = MaterialTheme.shapes.medium, enabled = !busy)
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton({ editDescription("") }, enabled = !busy && description.isNotBlank(), modifier = Modifier.testTag(PixGoTestTags.AI_GENERATION_CLEAR)) { Text(stringResource(R.string.ai_create_clear)) }
                TextButton({ clipboard.setText(AnnotatedString(description)) }, enabled = description.isNotBlank()) { Text(stringResource(R.string.ai_create_copy)) }
                TextButton({ clipboard.getText()?.text?.let(::editDescription) }, enabled = !busy, modifier = Modifier.testTag(PixGoTestTags.AI_GENERATION_PASTE)) { Text(stringResource(R.string.ai_create_paste)) }
                TextButton(vm::optimizeCreationPrompt, enabled = !busy && description.isNotBlank() && config.defaultFor(AiModelUse.GENERATION_PROMPT) != null) { Text(stringResource(R.string.ai_creation_optimize)) }
            }
        }
    }
    val references: @Composable () -> Unit = {
        AiWorkspaceSection(stringResource(R.string.ai_reference), action = {
            Text(stringResource(R.string.ai_create_ref_count, state.creationReferences.size), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }) {
            if (referenceReady || state.creationReferences.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (referenceReady && state.creationReferences.size < 5) item {
                        OutlinedCard(onClick = pickReference, enabled = !busy, modifier = Modifier.size(88.dp).testTag(PixGoTestTags.AI_CREATION_REFERENCE)) {
                            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                Icon(PixGoIcons.AddCircle, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
                                Text(stringResource(R.string.ai_add_reference), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    items(state.creationReferences, key = { it }) { id ->
                        val reference = state.assets.firstOrNull { it.asset.assetId == id }
                        Box(Modifier.size(88.dp)) {
                            Card(onClick = { reference?.let(view) }, modifier = Modifier.fillMaxSize()) {
                                AssetPhoto(reference, vm::thumbnail, Modifier.fillMaxSize(), ContentScale.Fit)
                            }
                            Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f), modifier = Modifier.align(Alignment.TopEnd).size(32.dp)) {
                                IconButton({ vm.setCreationReferences(state.creationReferences - id) }, enabled = !busy) {
                                    Icon(PixGoIcons.Close, stringResource(R.string.ai_delete), Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
                if (referenceReady) TextButton(pickLibrary, enabled = !busy && state.creationReferences.size < 5) { Text(stringResource(R.string.ai_existing_photos)) }
                else Text(stringResource(R.string.ai_create_refs_incompatible), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            } else Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.ai_create_no_ref), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                IconButton(chooseModel, enabled = !busy) { Icon(PixGoIcons.ChevronRight, stringResource(R.string.ai_choose_model), Modifier.size(20.dp)) }
            }
        }
    }
    val parameters: @Composable () -> Unit = {
        AiWorkspaceSection(stringResource(R.string.ai_create_parameters), modifier = Modifier.testTag(PixGoTestTags.AI_GENERATION_PARAMETERS)) {
            AiDisclosureRow(stringResource(R.string.ai_create_choose_model), model?.displayName ?: stringResource(R.string.ai_create_choose_model), false,
                chooseModel, modifier = Modifier.testTag(PixGoTestTags.AI_GENERATION_MODEL), enabled = !busy) {}
            if (service != null) Text(service.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            val specs = listOf(Triple("size", R.string.ai_create_size, state.creationSize), Triple("quality", R.string.ai_create_quality, state.creationQuality), Triple("aspectRatio", R.string.ai_create_ratio, state.creationRatio))
            specs.filter { it.first in fields }.forEach { (field, label, current) ->
                val supported = field in fields
                AiDisclosureRow(stringResource(label), if (!supported || current.isBlank()) stringResource(R.string.ai_create_auto) else current,
                    parameter == field, { parameter = if (parameter == field) "" else field }, enabled = !busy && supported) {
                    val options = when (field) { "size" -> listOf("", "1024x1024", "1024x1536", "1536x1024"); "quality" -> listOf("", "auto", "low", "medium", "high", "standard", "hd"); else -> listOf("", "1:1", "2:3", "3:2", "3:4", "4:3", "9:16", "16:9") }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        options.forEach { value -> FilterChip(current == value, {
                            when (field) { "size" -> vm.setCreationParameters(size = value); "quality" -> vm.setCreationParameters(quality = value); else -> vm.setCreationParameters(ratio = value) }
                            parameter = ""
                        }, label = { Text(if (value.isBlank()) stringResource(R.string.ai_create_auto) else value) }) }
                    }
                }
            }
            if (fields.isEmpty()) Text(stringResource(R.string.ai_create_params_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(configure, enabled = !busy) { Text(stringResource(R.string.ai_create_manage_models)) }
        }
    }
    val canvas: @Composable () -> Unit = {
        jobs.firstOrNull()?.let { job ->
            when (job.status) {
                "PENDING", "RUNNING" -> AiWorkspaceSection(stringResource(if (job.status == "PENDING") R.string.ai_queued else R.string.ai_running)) {
                    LinearProgressIndicator(Modifier.fillMaxWidth().testTag("ai_creation_progress"))
                    TextButton({ vm.cancel(job.jobId) }, enabled = !state.submitting) { Text(stringResource(R.string.ai_cancel)) }
                }
                "FAILED" -> { AiError(job.errorCode); TextButton({ vm.retryJob(job.jobId) }, enabled = !busy) { Text(stringResource(R.string.ai_photo_retry)) } }
                "CANCELLED" -> Text(stringResource(R.string.ai_cancelled), style = MaterialTheme.typography.bodySmall)
            }
        }
        if (asset == null && !busy) StudioEmptyState(stringResource(R.string.ai_creation_empty), stringResource(R.string.ai_creation_empty_hint), Modifier.fillMaxWidth())
        else if (asset != null) {
            Card(onClick = { view(asset) }, modifier = Modifier.fillMaxWidth().testTag("ai_creation_canvas")) {
                AssetPhoto(asset, vm::thumbnail, Modifier.fillMaxWidth().aspectRatio((asset.asset.width.toFloat() / asset.asset.height.coerceAtLeast(1)).coerceIn(0.6f, 1.6f)), ContentScale.Fit)
            }
            Text("${asset.asset.width} × ${asset.asset.height} · ${selected?.modelId.orEmpty()}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton({ vm.exportResult(asset.asset.assetId) }, enabled = !busy) { Text(stringResource(R.string.ai_save_phone)) }
                TextButton({ vm.chooseFinal(selected!!.jobId) }, enabled = !busy) { Text(stringResource(if (selected?.isFinal == true) R.string.ai_final_version else R.string.ai_choose_final)) }
                TextButton({ vm.shareResult(asset.asset.assetId) }, enabled = !busy) { Text(stringResource(R.string.ai_share_work)) }
            }
            ArtworkVersionComparison(versions.mapNotNull { job -> state.assets.firstOrNull { it.asset.assetId == job.outputAssetId }?.let { ArtworkComparisonItem(it.asset.assetId, "V" + (versions.size - versions.indexOf(job)), it) } }, vm::thumbnail, view)
            OutlinedButton({ vm.generateArtwork(selected!!.jobId) }, Modifier.fillMaxWidth(), enabled = !busy && modelReady) { Text(stringResource(R.string.ai_creation_regenerate)) }
        }
    }
    val history: @Composable () -> Unit = {
        val completed = allJobs.filter { it.status == "SUCCEEDED" }
        if (completed.isEmpty()) StudioEmptyState(stringResource(R.string.ai_create_history_empty), stringResource(R.string.ai_creation_empty_hint), Modifier.fillMaxWidth())
        completed.forEach { job ->
            val item = state.assets.firstOrNull { it.asset.assetId == job.outputAssetId }
            OutlinedCard(onClick = { vm.selectCreationVersion(job); focus = 1 }, modifier = Modifier.fillMaxWidth(),
                border = BorderStroke(if (selected?.jobId == job.jobId) 2.dp else 1.dp, if (selected?.jobId == job.jobId) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)) {
                Row(Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    AssetPhoto(item, vm::thumbnail, Modifier.size(68.dp), ContentScale.Fit)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(job.prompt, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                        Text(job.modelId, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (job.isFinal) Text(stringResource(R.string.ai_final_version), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
    Column(Modifier.fillMaxSize().imePadding()) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            if (maxWidth >= 680.dp) Row(Modifier.fillMaxSize().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(inputScroll).padding(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) { prompt(); references(); parameters() }
                Column(Modifier.weight(1.05f).fillMaxHeight().verticalScroll(canvasScroll).padding(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    canvas(); Text(stringResource(R.string.ai_creation_history), style = MaterialTheme.typography.titleMedium); history()
                }
            } else Column(Modifier.fillMaxSize()) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
                    listOf(R.string.ai_create_compose, R.string.ai_create_result, R.string.ai_creation_history_short).forEachIndexed { index, title ->
                        SegmentedButton(focus == index, { focus = index }, shape = SegmentedButtonDefaults.itemShape(index, 3), icon = {},
                            modifier = Modifier.testTag("ai_creation_focus_" + index)) { Text(stringResource(title), style = MaterialTheme.typography.labelLarge, maxLines = 1) }
                    }
                }
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(when (focus) { 0 -> inputScroll; 1 -> canvasScroll; else -> historyScroll })
                    .padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    when (focus) { 0 -> { prompt(); references(); parameters() }; 1 -> canvas(); else -> history() }
                }
            }
        }
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (state.error.isNotBlank()) AiError(state.error)
                if (state.notice == "EXPORTED") Text(stringResource(R.string.ai_export_success), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
                if (state.importingPhotos) Text(stringResource(R.string.ai_importing_photos), style = MaterialTheme.typography.bodySmall)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(if (modelReady) stringResource(R.string.ai_create_ready, if ("size" in fields && state.creationSize.isNotBlank()) state.creationSize else stringResource(R.string.ai_create_auto)) else stringResource(R.string.ai_create_model_unavailable),
                            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                        if (modelReady) Text(model!!.displayName, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Button({ vm.generateArtwork() }, Modifier.heightIn(min = 48.dp).testTag("ai_generate_image"),
                        enabled = !busy && modelReady && (state.creationReferences.isEmpty() || referenceReady) && description.isNotBlank()) {
                        if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Icon(PixGoIcons.Palette, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(if (busy) R.string.ai_running else R.string.ai_creation_generate))
                    }
                }
            }
        }
    }
}
