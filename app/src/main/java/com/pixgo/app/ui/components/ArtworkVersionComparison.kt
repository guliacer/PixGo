package com.pixgo.app.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.pixgo.app.R
import com.pixgo.app.core.asset.AssetSummary
import com.pixgo.app.ui.localization.pixGoStringResource as stringResource

data class ArtworkComparisonItem(val id: String, val label: String, val asset: AssetSummary)

/** Compares immutable originals/versions without modifying their files or metadata. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArtworkVersionComparison(items: List<ArtworkComparisonItem>, load: suspend (AssetSummary) -> Bitmap?, view: (AssetSummary) -> Unit) {
    val candidates = items.distinctBy { it.id }
    if (candidates.size < 2) return
    var choosing by rememberSaveable { mutableStateOf(false) }
    var comparing by rememberSaveable { mutableStateOf(false) }
    var ids by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    val selected = candidates.filter { it.id in ids }
    OutlinedButton(onClick = {
        ids = ArrayList(ids.filter { id -> candidates.any { it.id == id } }.ifEmpty { candidates.take(2).map { it.id } })
        choosing = true
    }, modifier = Modifier.fillMaxWidth().testTag("ai_compare_versions")) { Text(stringResource(R.string.ai_compare_versions)) }
    if (choosing) ModalBottomSheet(onDismissRequest = { choosing = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.88f).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.ai_compare_pick), style = MaterialTheme.typography.titleLarge)
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(candidates, key = { it.id }) { item ->
                    val checked = item.id in ids
                    OutlinedCard(onClick = { if (checked) ids = ArrayList(ids - item.id) else if (ids.size < 4) ids = ArrayList(ids + item.id) },
                        enabled = checked || ids.size < 4, modifier = Modifier.fillMaxWidth(),
                        border = BorderStroke(if (checked) 2.dp else 1.dp, if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)) {
                        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            AssetPhoto(item.asset, load, Modifier.size(64.dp), ContentScale.Fit)
                            Text(item.label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                            Checkbox(checked, onCheckedChange = null)
                        }
                    }
                }
            }
            Button(onClick = { choosing = false; comparing = true }, enabled = selected.size in 2..4, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.ai_compare_open) + " (" + selected.size + "/4)")
            }
        }
    }
    if (comparing) Dialog(onDismissRequest = { comparing = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize().testTag("ai_version_comparison"), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.safeDrawingPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.ai_compare_versions), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    TextButton({ comparing = false }) { Text(stringResource(R.string.ai_close)) }
                }
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    val columns = if (maxWidth >= 700.dp) selected.size else 2
                    val rowCount = (selected.size + columns - 1) / columns.coerceAtLeast(1)
                    val columnWidth = (maxWidth - 12.dp * (columns - 1).coerceAtLeast(0)) / columns.coerceAtLeast(1)
                    val rowHeight = (maxHeight - 12.dp * (rowCount - 1).coerceAtLeast(0)) / rowCount.coerceAtLeast(1)
                    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        selected.chunked(columns.coerceAtLeast(1)).forEach { row ->
                            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                row.forEach { item ->
                                    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) {
                                        Text(item.label, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                                        val ratio = if (item.asset.asset.width > 0 && item.asset.asset.height > 0) item.asset.asset.width.toFloat() / item.asset.asset.height else 1f
                                        val photoHeight = minOf(columnWidth / ratio.coerceIn(0.4f, 2.5f), (rowHeight - 40.dp).coerceAtLeast(48.dp))
                                        Card(onClick = { comparing = false; view(item.asset) }, modifier = Modifier.fillMaxWidth().height(photoHeight)) {
                                            AssetPhoto(item.asset, load, Modifier.fillMaxSize(), ContentScale.Fit)
                                        }
                                    }
                                }
                                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
        }
    }
}
