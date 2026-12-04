package com.pixgo.app.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.pixgo.app.R
import com.pixgo.app.core.asset.AssetSummary
import com.pixgo.app.ui.localization.pixGoStringResource as stringResource
import kotlinx.coroutines.withTimeoutOrNull

/** Stable content identity: favorites and index timestamps must not restart image decoding. */
fun AssetSummary.photoContentKey(): String = listOf(asset.assetId, primaryFile?.filePath,
    primaryFile?.contentHash, primaryFile?.byteSize).joinToString("|")

@Composable
fun AssetPhoto(asset: AssetSummary?, load: suspend (AssetSummary) -> Bitmap?, modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop, emptyLabel: String? = null) {
    val key = asset?.photoContentKey()
    var retry by remember(key) { mutableIntStateOf(0) }
    var bitmap by remember(key) { mutableStateOf<Bitmap?>(null) }
    var loading by remember(key) { mutableStateOf(asset != null) }
    LaunchedEffect(key, retry) {
        bitmap = null
        loading = asset != null
        try { bitmap = asset?.let { withTimeoutOrNull(12000) { load(it) } } }
        catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
        catch (_: Exception) { bitmap = null }
        finally { loading = false }
    }
    Surface(modifier, color = MaterialTheme.colorScheme.surfaceVariant) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val ready = bitmap
            when {
                ready != null && !ready.isRecycled -> Image(ready.asImageBitmap(), asset?.asset?.displayName,
                    Modifier.fillMaxSize().testTag("photo_ready_${asset?.asset?.assetId}"), contentScale = contentScale)
                loading -> CircularProgressIndicator(Modifier.size(22.dp).testTag("photo_loading"), strokeWidth = 2.dp)
                asset != null -> Column(horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(8.dp).testTag("photo_error_${asset.asset.assetId}")) {
                    Text(stringResource(R.string.ai_photo_load_failed), style = MaterialTheme.typography.labelSmall)
                    TextButton(onClick = { retry++ }) { Text(stringResource(R.string.ai_photo_retry)) }
                }
                else -> Text(emptyLabel ?: stringResource(R.string.ai_no_source), Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
