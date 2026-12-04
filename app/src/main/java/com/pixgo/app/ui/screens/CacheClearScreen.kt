@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.pixgo.app.ui.screens

import com.pixgo.app.ui.components.PixGoScaffold
import com.pixgo.app.ui.components.PixGoTopAppBar
import com.pixgo.app.ui.components.StudioPageHeading

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import com.pixgo.app.ui.icons.Icon
import com.pixgo.app.ui.icons.PixGoIconDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.pixgo.app.ui.components.HapticIconButton
import com.pixgo.app.ui.components.rememberPixGoAdaptiveLayout
import com.pixgo.app.ui.icons.PixGoIcons
import com.pixgo.app.ui.localization.localizedText
import com.pixgo.app.ui.theme.PillShape
import com.pixgo.app.ui.theme.PixGoSpacing
import com.pixgo.app.ui.theme.PixGoTheme
import com.pixgo.app.viewmodel.SettingsViewModel
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val CACHE_VISUAL_LIMIT_BYTES = 256L * 1024L * 1024L

private enum class CacheClearState {
    Idle,
    Cleaning,
    Cleared
}

@Composable
fun CacheClearScreen(
    navController: NavController,
    viewModel: SettingsViewModel
) {
    var cacheSize by remember { mutableStateOf(0L) }
    var clearState by remember { mutableStateOf(CacheClearState.Idle) }
    val scope = rememberCoroutineScope()
    val adaptiveLayout = rememberPixGoAdaptiveLayout()
    val canClear = clearState != CacheClearState.Cleaning

    LaunchedEffect(Unit) {
        cacheSize = viewModel.getCacheSize()
    }

    PixGoScaffold(
        topBar = {
            PixGoTopAppBar(
                title = { Text(localizedText("清理缓存", "Clear Cache", "キャッシュをクリア")) },
                navigationIcon = {
                    HapticIconButton(onClick = { navController.popBackStack() }) {
                        Icon(PixGoIcons.Back, contentDescription = localizedText("返回", "Back", "戻る"))
                    }
                }
            )
        }
    ) { padding ->
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = adaptiveLayout.pagePadding)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                StudioPageHeading(localizedText("轻装，继续创作", "Room for your next shot", "次の一枚のための空き容量"), localizedText("仅清理可重建缓存，原始照片和作品保留。", "Rebuildable cache only. Original photos and works are preserved.", "再生成できるキャッシュのみ。原本と作品は保持されます。"), Modifier.padding(top = 24.dp))
                CacheRing(cacheSize = cacheSize, isCleared = clearState == CacheClearState.Cleared)

                Box(modifier = Modifier.height(PixGoSpacing.large))

                ClearCacheButton(
                    onClick = {
                        if (clearState == CacheClearState.Cleaning) return@ClearCacheButton
                        scope.launch {
                            clearState = CacheClearState.Cleaning
                            viewModel.clearCache()
                            delay(600)
                            cacheSize = viewModel.getCacheSize()
                            clearState = CacheClearState.Cleared
                        }
                    },
                    enabled = canClear,
                    state = clearState
                )
            }
        }
    }
}

@Composable
private fun ClearCacheButton(
    onClick: () -> Unit,
    enabled: Boolean,
    state: CacheClearState,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val isCleaning = state == CacheClearState.Cleaning
    val buttonText = when (state) {
        CacheClearState.Idle -> localizedText("一键清理", "Clear All", "すべてクリア")
        CacheClearState.Cleaning -> localizedText("正在清理中", "Cleaning", "クリア中")
        CacheClearState.Cleared -> localizedText("缓存已清理", "Cache Cleared", "キャッシュをクリアしました")
    }

    Button(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onClick()
        },
        enabled = enabled,
        modifier = modifier
            .widthIn(max = 196.dp)
            .height(46.dp),
        shape = PillShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = colorScheme.primary,
            contentColor = colorScheme.onPrimary,
            disabledContainerColor = colorScheme.primaryContainer.copy(alpha = 0.72f),
            disabledContentColor = colorScheme.onPrimaryContainer.copy(alpha = 0.96f)
        ),
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = 3.dp,
            pressedElevation = 1.dp,
            disabledElevation = 0.dp
        ),
        contentPadding = PaddingValues(horizontal = PixGoSpacing.extraLarge, vertical = PixGoSpacing.none)
    ) {
        if (isCleaning) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = colorScheme.onPrimary,
                trackColor = colorScheme.onPrimary.copy(alpha = 0.24f)
            )
        } else {
            DeleteIconBadge()
        }
        Box(modifier = Modifier.width(PixGoSpacing.small))
        Text(
            text = buttonText,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun DeleteIconBadge() {
    Box(
        modifier = Modifier.size(30.dp),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            PixGoIcons.Delete,
            contentDescription = null,
            modifier = Modifier.size(PixGoIconDefaults.DefaultSize),
            tint = Color.White,
            allowPngTint = true
        )
    }
}

@Composable
private fun CacheRing(cacheSize: Long, isCleared: Boolean) {
    val displaySize = if (isCleared) 0L else cacheSize
    val pressure = (displaySize.toFloat() / CACHE_VISUAL_LIMIT_BYTES).coerceIn(0f, 1f)
    val progress = if (displaySize == 0L) 1f else pressure.coerceAtLeast(0.06f)
    val ringTone = cacheRingTone(pressure)
    val formattedSize = remember(displaySize) { formatFileSizeParts(displaySize) }

    val (size, strokeWidth) = 188.dp to 13.dp
    val innerContentWidth = 118.dp

    Box(
        modifier = Modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .drawBehind {
                    drawRingBackground(strokeWidth.toPx(), ringTone.trackColor)
                    drawRingProgress(progress, strokeWidth.toPx(), ringTone.progressColors)
                }
        )

        Column(
            modifier = Modifier.width(innerContentWidth),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = localizedText("占用空间", "Used Space", "使用容量"),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = formattedSize.value,
                    fontSize = formattedSize.valueFontSizeSp.sp,
                    lineHeight = formattedSize.valueLineHeightSp.sp,
                    fontWeight = FontWeight.Bold,
                    color = ringTone.textColor,
                    textAlign = TextAlign.Center,
                    maxLines = 1
                )

                Box(modifier = Modifier.width(PixGoSpacing.extraSmall))

                Text(
                    text = formattedSize.unit,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = ringTone.textColor.copy(alpha = 0.86f),
                    textAlign = TextAlign.Center,
                    maxLines = 1
                )
            }
        }
    }
}

private fun DrawScope.drawRingBackground(strokeWidth: Float, color: Color) {
    drawCircle(
        color = color,
        radius = size.minDimension / 2 - strokeWidth / 2,
        style = Stroke(width = strokeWidth)
    )
}

private fun DrawScope.drawRingProgress(progress: Float, strokeWidth: Float, colors: List<Color>) {
    val sweepAngle = progress * 360f
    val radius = size.minDimension / 2 - strokeWidth / 2

    val gradient = Brush.sweepGradient(
        colors = colors,
        center = Offset(size.width / 2, size.height / 2)
    )

    drawArc(
        brush = gradient,
        startAngle = -90f,
        sweepAngle = sweepAngle,
        useCenter = false,
        topLeft = Offset(
            x = (size.width - radius * 2) / 2,
            y = (size.height - radius * 2) / 2
        ),
        size = Size(radius * 2, radius * 2),
        style = Stroke(
            width = strokeWidth,
            cap = StrokeCap.Round
        )
    )
}

@Composable
private fun cacheRingTone(pressure: Float): CacheRingTone {
    val colorScheme = MaterialTheme.colorScheme
    val extended = PixGoTheme.extendedColors
    val green = extended.cachePressureLow
    val amber = extended.cachePressureMid
    val deepRed = extended.cachePressureHigh
    val progressColor = when {
        pressure <= 0.5f -> lerp(green, amber, pressure / 0.5f)
        else -> lerp(amber, deepRed, ((pressure - 0.5f) / 0.5f).coerceIn(0f, 1f))
    }

    return CacheRingTone(
        trackColor = progressColor.copy(alpha = if (pressure == 0f) 0.20f else 0.16f),
        progressColors = listOf(
            progressColor.copy(alpha = 0.80f),
            progressColor,
            progressColor.copy(alpha = 0.94f)
        ),
        textColor = if (pressure >= 0.7f) deepRed else colorScheme.onSurface
    )
}

private data class CacheRingTone(
    val trackColor: Color,
    val progressColors: List<Color>,
    val textColor: Color
)

private data class FormattedFileSize(
    val value: String,
    val unit: String,
    val valueFontSizeSp: Int,
    val valueLineHeightSp: Int
)

private fun formatFileSizeParts(bytes: Long): FormattedFileSize {
    val (value, unit) = when {
        bytes < 1024 -> bytes.toString() to "B"
        bytes < 1024 * 1024 -> (bytes / 1024).toString() to "KB"
        bytes < 1024 * 1024 * 1024 -> String.format(Locale.US, "%.1f", bytes / (1024f * 1024f)) to "MB"
        else -> String.format(Locale.US, "%.1f", bytes / (1024f * 1024f * 1024f)) to "GB"
    }
    val valueFontSize = when {
        value.length <= 3 -> 48
        value.length <= 5 -> 42
        else -> 36
    }

    return FormattedFileSize(
        value = value,
        unit = unit,
        valueFontSizeSp = valueFontSize,
        valueLineHeightSp = valueFontSize + 4
    )
}

