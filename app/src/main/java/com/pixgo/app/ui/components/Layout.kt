package com.pixgo.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

object PixGoLayout {
    val screenPadding = 16.dp
    val compactScreenPadding = 12.dp
    val cardMaxWidth = 620.dp
    val pageMaxWidth = 720.dp
    val galleryMaxWidth = 960.dp
}

enum class PixGoWidthClass {
    COMPACT,
    MEDIUM,
    EXPANDED
}

enum class PixGoResolutionThemeId {
    SMALL,
    PHONE,
    TABLET
}

@Immutable
data class PixGoResolutionTheme(
    val id: PixGoResolutionThemeId,
    val pagePadding: Dp,
    val cardMaxWidth: Dp,
    val galleryMaxWidth: Dp,
    val sectionHorizontalPadding: Dp,
    val sectionVerticalPadding: Dp,
    val sectionGap: Dp,
    val rowHorizontalPadding: Dp,
    val rowVerticalPadding: Dp,
    val rowGap: Dp,
    val controlGap: Dp,
    val compactControlMinWidth: Dp,
    val controlHeight: Dp,
    val menuButtonHeight: Dp,
    val menuButtonHorizontalPadding: Dp,
    val menuIconSize: Dp,
    val menuStackBreakpoint: Dp,
    val iconContainerSize: Dp,
    val iconSize: Dp,
    val cardCornerRadius: Dp,
    val rowCornerRadius: Dp,
    val actionLabelMinWidth: Dp,
    val actionLabelHorizontalPadding: Dp,
    val themeSwatchSize: Dp,
    val themePreviewIconSize: Dp,
    val actionButtonHeight: Dp,
    val actionButtonMaxWidth: Dp,
    val browserGridMinColumns: Int,
    val browserGridMaxColumns: Int,
    val browserWaterfallMaxColumns: Int
)

@Immutable
data class PixGoAdaptiveLayout(
    val widthClass: PixGoWidthClass,
    val screenWidthDp: Int,
    val screenHeightDp: Int,
    val resolutionTheme: PixGoResolutionTheme,
    val pagePadding: Dp,
    val contentMaxWidth: Dp,
    val compactControlMinWidth: Dp,
    val isCompact: Boolean,
    val isSmallScreen: Boolean,
    val isMainstreamPhone: Boolean,
    val isTabletTheme: Boolean,
    val isNarrowCompact: Boolean,
    val isShortScreen: Boolean,
    val isMedium: Boolean,
    val isExpanded: Boolean
)

/**
 * The width supplied by the app shell is the width the current destination can
 * actually use. This matters in split-screen, freeform windows and landscape,
 * where Configuration.screenWidthDp can be wider than the destination itself.
 */
internal val LocalPixGoAdaptiveLayoutOverride =
    staticCompositionLocalOf<PixGoAdaptiveLayout?> { null }

private val SmallScreenTheme = PixGoResolutionTheme(
    id = PixGoResolutionThemeId.SMALL,
    pagePadding = 10.dp,
    cardMaxWidth = 560.dp,
    galleryMaxWidth = 600.dp,
    sectionHorizontalPadding = 10.dp,
    sectionVerticalPadding = 14.dp,
    sectionGap = 8.dp,
    rowHorizontalPadding = 8.dp,
    rowVerticalPadding = 5.dp,
    rowGap = 8.dp,
    controlGap = 6.dp,
    compactControlMinWidth = 128.dp,
    controlHeight = 38.dp,
    menuButtonHeight = 42.dp,
    menuButtonHorizontalPadding = 10.dp,
    menuIconSize = 24.dp,
    menuStackBreakpoint = 430.dp,
    iconContainerSize = 34.dp,
    iconSize = 24.dp,
    cardCornerRadius = 14.dp,
    rowCornerRadius = 12.dp,
    actionLabelMinWidth = 58.dp,
    actionLabelHorizontalPadding = 10.dp,
    themeSwatchSize = 40.dp,
    themePreviewIconSize = 44.dp,
    actionButtonHeight = 44.dp,
    actionButtonMaxWidth = 320.dp,
    browserGridMinColumns = 2,
    browserGridMaxColumns = 4,
    browserWaterfallMaxColumns = 4
)

private val PhoneTheme = PixGoResolutionTheme(
    id = PixGoResolutionThemeId.PHONE,
    pagePadding = 16.dp,
    cardMaxWidth = PixGoLayout.cardMaxWidth,
    galleryMaxWidth = PixGoLayout.galleryMaxWidth,
    sectionHorizontalPadding = 12.dp,
    sectionVerticalPadding = 16.dp,
    sectionGap = 10.dp,
    rowHorizontalPadding = 8.dp,
    rowVerticalPadding = 5.dp,
    rowGap = 12.dp,
    controlGap = 8.dp,
    compactControlMinWidth = 148.dp,
    controlHeight = 40.dp,
    menuButtonHeight = 44.dp,
    menuButtonHorizontalPadding = 12.dp,
    menuIconSize = 25.dp,
    menuStackBreakpoint = 460.dp,
    iconContainerSize = 36.dp,
    iconSize = 25.dp,
    cardCornerRadius = 16.dp,
    rowCornerRadius = 12.dp,
    actionLabelMinWidth = 64.dp,
    actionLabelHorizontalPadding = 11.dp,
    themeSwatchSize = 44.dp,
    themePreviewIconSize = 48.dp,
    actionButtonHeight = 46.dp,
    actionButtonMaxWidth = 360.dp,
    browserGridMinColumns = 3,
    browserGridMaxColumns = 6,
    browserWaterfallMaxColumns = 5
)

private val TabletTheme = PixGoResolutionTheme(
    id = PixGoResolutionThemeId.TABLET,
    pagePadding = 24.dp,
    cardMaxWidth = 720.dp,
    galleryMaxWidth = PixGoLayout.galleryMaxWidth,
    sectionHorizontalPadding = 18.dp,
    sectionVerticalPadding = 18.dp,
    sectionGap = 12.dp,
    rowHorizontalPadding = 12.dp,
    rowVerticalPadding = 6.dp,
    rowGap = 16.dp,
    controlGap = 12.dp,
    compactControlMinWidth = 180.dp,
    controlHeight = 42.dp,
    menuButtonHeight = 46.dp,
    menuButtonHorizontalPadding = 14.dp,
    menuIconSize = 28.dp,
    menuStackBreakpoint = 560.dp,
    iconContainerSize = 40.dp,
    iconSize = 28.dp,
    cardCornerRadius = 18.dp,
    rowCornerRadius = 14.dp,
    actionLabelMinWidth = 72.dp,
    actionLabelHorizontalPadding = 12.dp,
    themeSwatchSize = 48.dp,
    themePreviewIconSize = 52.dp,
    actionButtonHeight = 48.dp,
    actionButtonMaxWidth = 420.dp,
    browserGridMinColumns = 4,
    browserGridMaxColumns = 8,
    browserWaterfallMaxColumns = 7
)

internal fun resolvePixGoResolutionTheme(
    screenWidthDp: Int
): PixGoResolutionTheme {
    val baseTheme = when {
        screenWidthDp < 380 -> SmallScreenTheme
        screenWidthDp < 600 -> PhoneTheme
        else -> TabletTheme
    }

    val resolvedPagePadding = when {
        screenWidthDp < 360 -> 10.dp
        screenWidthDp < 380 -> PixGoLayout.compactScreenPadding
        screenWidthDp < 600 -> PixGoLayout.screenPadding
        screenWidthDp < 840 -> 24.dp
        else -> 32.dp
    }

    return baseTheme.copy(pagePadding = resolvedPagePadding)
}

internal fun resolvePixGoWidthClass(screenWidthDp: Int): PixGoWidthClass {
    return when {
        screenWidthDp < 600 -> PixGoWidthClass.COMPACT
        screenWidthDp < 840 -> PixGoWidthClass.MEDIUM
        else -> PixGoWidthClass.EXPANDED
    }
}

internal fun resolvePixGoAdaptiveLayout(
    screenWidthDp: Int,
    screenHeightDp: Int,
    contentMaxWidth: Dp = PixGoLayout.pageMaxWidth
): PixGoAdaptiveLayout {
    val widthClass = resolvePixGoWidthClass(screenWidthDp)
    val resolutionTheme = resolvePixGoResolutionTheme(screenWidthDp)
    val isNarrowCompact = screenWidthDp < 380
    val safeScreenHeightDp = screenHeightDp.coerceAtLeast(1)

    return PixGoAdaptiveLayout(
        widthClass = widthClass,
        screenWidthDp = screenWidthDp,
        screenHeightDp = safeScreenHeightDp,
        resolutionTheme = resolutionTheme,
        pagePadding = resolutionTheme.pagePadding,
        contentMaxWidth = contentMaxWidth,
        compactControlMinWidth = resolutionTheme.compactControlMinWidth,
        isCompact = widthClass == PixGoWidthClass.COMPACT,
        isSmallScreen = resolutionTheme.id == PixGoResolutionThemeId.SMALL,
        isMainstreamPhone = resolutionTheme.id == PixGoResolutionThemeId.PHONE,
        isTabletTheme = resolutionTheme.id == PixGoResolutionThemeId.TABLET,
        isNarrowCompact = isNarrowCompact,
        isShortScreen = safeScreenHeightDp < 640,
        isMedium = widthClass == PixGoWidthClass.MEDIUM,
        isExpanded = widthClass == PixGoWidthClass.EXPANDED
    )
}

@Composable
fun rememberPixGoAdaptiveLayout(
    contentMaxWidth: Dp = PixGoLayout.pageMaxWidth
): PixGoAdaptiveLayout {
    val configuration = LocalConfiguration.current
    val layout = LocalPixGoAdaptiveLayoutOverride.current ?: resolvePixGoAdaptiveLayout(
        screenWidthDp = configuration.screenWidthDp,
        screenHeightDp = configuration.screenHeightDp
    )
    return if (layout.contentMaxWidth == contentMaxWidth) {
        layout
    } else {
        layout.copy(contentMaxWidth = contentMaxWidth)
    }
}

/**
 * Returns a dialog height that follows the current window while preserving a
 * small vertical margin. The minimum is reduced automatically for very short
 * windows so landscape and split-screen layouts do not overflow.
 */
fun PixGoAdaptiveLayout.dialogMaxHeight(
    fraction: Float = 0.88f,
    minHeight: Dp = if (isCompact) 520.dp else 560.dp,
    verticalMargin: Dp = 48.dp
): Dp {
    val windowHeight = screenHeightDp.dp
    val safeMinimum = minOf(
        minHeight,
        (windowHeight - verticalMargin / 2f).coerceAtLeast(0.dp)
    )
    val safeMaximum = (windowHeight - verticalMargin).coerceAtLeast(safeMinimum)
    return (windowHeight * fraction.coerceIn(0f, 1f)).coerceIn(safeMinimum, safeMaximum)
}

fun Modifier.pixgoContentWidth(maxWidth: Dp = PixGoLayout.pageMaxWidth): Modifier {
    return widthIn(max = maxWidth).fillMaxWidth()
}

fun Modifier.pixgoAdaptiveContentWidth(
    layout: PixGoAdaptiveLayout,
    maxWidth: Dp = layout.contentMaxWidth
): Modifier {
    return padding(horizontal = layout.pagePadding)
        .pixgoContentWidth(maxWidth)
}

/**
 * 水平方向遵守 safeDrawing（状态栏 / 导航栏 / 异形屏 cutout 的左右侧），
 * 上下不抢占，保留竖屏纵向布局与外部点击关闭行为的可用空间。
 * 竖屏刘海在顶部 / 底部时返回 0；横屏打孔屏侧自动避让。
 */
@Composable
fun Modifier.pixgoSafeHorizontalInsets(): Modifier =
    this.windowInsetsPadding(
        WindowInsets.safeDrawing.only(WindowInsetsSides.Start + WindowInsetsSides.End)
    )
