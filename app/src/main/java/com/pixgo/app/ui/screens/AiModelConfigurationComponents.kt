package com.pixgo.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pixgo.app.R
import com.pixgo.app.core.ai.AiModelConfig
import com.pixgo.app.core.ai.AiModelType
import com.pixgo.app.core.ai.AiServiceConfig
import com.pixgo.app.ui.icons.Icon
import com.pixgo.app.ui.icons.PixGoIcons
import com.pixgo.app.ui.localization.pixGoStringResource as stringResource
import com.pixgo.app.ui.test.PixGoTestTags

@Composable
internal fun AiConnectionSelector(services: List<AiServiceConfig>, selectedId: String?, busy: Boolean,
    onSelect: (String) -> Unit, onAdd: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val selected = services.firstOrNull { it.id == selectedId }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f)) {
            Surface(onClick = { expanded = true }, enabled = !busy && services.isNotEmpty(),
                color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth().testTag(PixGoTestTags.AI_SERVICE_SELECTOR)) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(stringResource(R.string.ai_connection_list), style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(selected?.name ?: stringResource(R.string.ai_connection_new), style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(PixGoIcons.ExpandMore, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            DropdownMenu(expanded, { expanded = false }) {
                services.forEach { service -> DropdownMenuItem(
                    text = { Column {
                        Text(service.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(stringResource(if (service.enabled) R.string.ai_config_model_count else R.string.ai_connection_disabled, service.models.size),
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } }, leadingIcon = { if (service.id == selectedId) Icon(PixGoIcons.Check, null, Modifier.size(18.dp)) },
                    modifier = Modifier.testTag(PixGoTestTags.aiService(service.id)),
                    onClick = { expanded = false; if (service.id != selectedId) onSelect(service.id) }) }
            }
        }
        OutlinedIconButton(onAdd, enabled = !busy, modifier = Modifier.size(48.dp).testTag(PixGoTestTags.AI_SERVICE_ADD)) {
            Icon(PixGoIcons.AddCircle, stringResource(R.string.ai_config_new), Modifier.size(22.dp))
        }
    }
}

@Composable
internal fun AiConnectionList(services: List<AiServiceConfig>, selectedId: String?, busy: Boolean,
    onSelect: (String) -> Unit, onAdd: () -> Unit, modifier: Modifier = Modifier) {
    Surface(modifier.testTag(PixGoTestTags.AI_SERVICE_LIST), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.ai_connection_list), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                IconButton(onAdd, enabled = !busy, modifier = Modifier.testTag(PixGoTestTags.AI_SERVICE_ADD)) {
                    Icon(PixGoIcons.AddCircle, stringResource(R.string.ai_config_new), Modifier.size(20.dp))
                }
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(services, key = { it.id }) { service ->
                    val selected = service.id == selectedId
                    Surface(onClick = { if (!selected) onSelect(service.id) }, enabled = !busy, shape = MaterialTheme.shapes.small,
                        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth().testTag(PixGoTestTags.aiService(service.id))) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(service.name, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(stringResource(if (service.enabled) R.string.ai_config_model_count else R.string.ai_connection_disabled, service.models.size),
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AiConfigurationModelRow(model: AiModelConfig, isDefault: Boolean, enabled: Boolean,
    onType: (String, AiModelType) -> Unit, onDefault: () -> Unit, onRemove: () -> Unit) {
    val typeActions: @Composable RowScope.() -> Unit = {
        AiModelType.entries.forEach { type ->
            val label = stringResource(if (type == AiModelType.TEXT) R.string.ai_connection_type_text else R.string.ai_connection_type_image)
            FilterChip(model.modelType == type, { onType(model.id, type) }, enabled = enabled,
                label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                leadingIcon = { Icon(if (type == AiModelType.TEXT) PixGoIcons.TextModel else PixGoIcons.Image, null, Modifier.size(14.dp)) },
                modifier = Modifier.testTag(PixGoTestTags.aiModelTypeOption(model.id, type.name)))
        }
    }
    val statusActions: @Composable RowScope.() -> Unit = {
        IconToggleButton(isDefault, { onDefault() }, enabled = enabled,
            modifier = Modifier.testTag(PixGoTestTags.aiModelDefault(model.id))) {
            Icon(if (isDefault) PixGoIcons.CheckCircle else PixGoIcons.StarBorder,
                stringResource(if (isDefault) R.string.ai_model_default else R.string.ai_model_set_default), Modifier.size(20.dp),
                tint = if (isDefault) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onRemove, enabled = enabled, modifier = Modifier.testTag(PixGoTestTags.aiRemoveModel(model.id))) {
            Icon(PixGoIcons.Close, stringResource(R.string.ai_remove_model), Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth().testTag(PixGoTestTags.aiConfiguredModel(model.id))) {
        val wideRow = maxWidth >= 520.dp
        Column {
            if (wideRow) Row(Modifier.fillMaxWidth().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AiModelName(model, Modifier.weight(1f)); typeActions(); statusActions()
            } else Column(Modifier.padding(start = 12.dp, top = 6.dp)) {
                AiModelName(model, Modifier.fillMaxWidth().padding(end = 12.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    typeActions(); Spacer(Modifier.weight(1f)); statusActions()
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        }
    }
}

@Composable
private fun AiModelName(model: AiModelConfig, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(model.displayName, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (model.displayName != model.id) Text(model.id, style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
