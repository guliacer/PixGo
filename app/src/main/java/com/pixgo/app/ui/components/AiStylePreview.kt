package com.pixgo.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.pixgo.app.R
import com.pixgo.app.core.ai.AiPhotoCategory
import com.pixgo.app.core.ai.AiPhotoStyle
import com.pixgo.app.ui.icons.Icon
import com.pixgo.app.ui.icons.PixGoIcons
import com.pixgo.app.ui.localization.pixGoStringResource as stringResource
import com.pixgo.app.ui.test.PixGoTestTags

/** Bundled illustrative previews are never sent as the user's analysis references. */
@Composable
fun AiStylePreviewImage(style: AiPhotoStyle, modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop, describe: Boolean = false) {
    Image(painterResource(style.preview),
        if (describe) stringResource(R.string.ai_style_preview_description, stringResource(style.title)) else null,
        modifier.testTag(PixGoTestTags.aiStyleImage(style.id)), contentScale = contentScale)
}

@Composable
fun AiPhotoStyleCard(style: AiPhotoStyle, isSelected: Boolean, open: () -> Unit) {
    OutlinedCard(onClick = open,
        modifier = Modifier.fillMaxWidth().testTag(PixGoTestTags.aiStyleCard(style.id)).semantics { selected = isSelected },
        border = BorderStroke(1.dp,
            if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Box {
            AiStylePreviewImage(style, Modifier.fillMaxWidth().aspectRatio(1f))
            if (isSelected) Surface(Modifier.align(Alignment.TopEnd).padding(6.dp),
                shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.primary) {
                Icon(PixGoIcons.Check, stringResource(R.string.ai_style_selected),
                    Modifier.padding(4.dp).size(14.dp), tint = MaterialTheme.colorScheme.onPrimary)
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp).heightIn(min = 24.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(style.title), Modifier.weight(1f), maxLines = 2,
                overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
        }
    }
}

@Composable
fun AiStylePreviewDialog(style: AiPhotoStyle, category: AiPhotoCategory, isSelected: Boolean,
    dismiss: () -> Unit, apply: () -> Unit) {
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(Modifier.widthIn(max = 760.dp).fillMaxWidth().padding(horizontal = 24.dp, vertical = 24.dp)) {
            val wide = maxWidth >= 600.dp && maxWidth > maxHeight
            Surface(shape = MaterialTheme.shapes.large, tonalElevation = 6.dp,
                modifier = Modifier.fillMaxWidth().heightIn(max = maxHeight).testTag(PixGoTestTags.AI_STYLE_PREVIEW_DIALOG)) {
                if (wide) {
                    Row(Modifier.height(maxHeight.coerceAtMost(440.dp))) {
                        AiStylePreviewImage(style, Modifier.weight(1f).fillMaxHeight(), ContentScale.Fit, describe = true)
                        Column(Modifier.weight(1f).fillMaxHeight().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                StylePreviewDescription(style, category)
                            }
                            StylePreviewActions(isSelected, dismiss, apply)
                        }
                    }
                } else {
                    Column {
                        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                AiStylePreviewImage(style, Modifier.widthIn(max = 320.dp).fillMaxWidth().aspectRatio(1f), ContentScale.Fit, describe = true)
                            }
                            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                StylePreviewDescription(style, category)
                            }
                        }
                        Box(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 16.dp)) {
                            StylePreviewActions(isSelected, dismiss, apply)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StylePreviewDescription(style: AiPhotoStyle, category: AiPhotoCategory) {
    Text(stringResource(category.title), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
    Text(stringResource(style.title), style = MaterialTheme.typography.titleLarge)
    Text(stringResource(style.brief), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
    Text(stringResource(R.string.ai_style_preview_note), style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f))
}

@Composable
private fun StylePreviewActions(isSelected: Boolean, dismiss: () -> Unit, apply: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(onClick = dismiss, modifier = Modifier.testTag(PixGoTestTags.AI_STYLE_CLOSE)) {
            Text(stringResource(R.string.ai_close))
        }
        Button(onClick = apply, modifier = Modifier.weight(1f).testTag(PixGoTestTags.AI_STYLE_APPLY)) {
            Text(stringResource(if (isSelected) R.string.ai_style_keep else R.string.ai_style_apply))
        }
    }
}
