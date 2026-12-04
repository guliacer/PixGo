package com.pixgo.app.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Main destinations share system insets with the persistent navigation shell. */
val LocalPixGoPrimaryDestination = staticCompositionLocalOf { false }
val LocalPixGoBottomNavigation = staticCompositionLocalOf { false }
val LocalPixGoBottomNavigationInset = staticCompositionLocalOf { 0.dp }

@Composable
fun PixGoScaffold(
    modifier: Modifier = Modifier,
    topBar: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    snackbarHost: @Composable () -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    floatingActionButtonPosition: FabPosition = FabPosition.End,
    containerColor: Color = Color.Transparent,
    contentColor: Color = MaterialTheme.colorScheme.onBackground,
    contentWindowInsets: WindowInsets = if (LocalPixGoBottomNavigation.current) WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal) else ScaffoldDefaults.contentWindowInsets,
    content: @Composable (PaddingValues) -> Unit
) {
    val floatingBottom = LocalPixGoBottomNavigationInset.current
    val direction = androidx.compose.ui.platform.LocalLayoutDirection.current
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = topBar,
        bottomBar = bottomBar,
        snackbarHost = snackbarHost,
        floatingActionButton = floatingActionButton,
        floatingActionButtonPosition = floatingActionButtonPosition,
        containerColor = if (containerColor == Color.Transparent) MaterialTheme.colorScheme.background else containerColor,
        contentColor = contentColor,
        contentWindowInsets = contentWindowInsets,
        content = { padding ->
            content(PaddingValues(start = padding.calculateStartPadding(direction), top = padding.calculateTopPadding(),
                end = padding.calculateEndPadding(direction), bottom = padding.calculateBottomPadding() + floatingBottom))
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PixGoTopAppBar(
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {}
) {
    val primaryDestination = LocalPixGoPrimaryDestination.current
    TopAppBar(
        modifier = modifier.fillMaxWidth(),
        title = {
            CompositionLocalProvider(LocalTextStyle provides MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold)) { title() }
        },
        navigationIcon = { if (!primaryDestination) navigationIcon() },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background,
            scrolledContainerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
            actionIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant
        )
    )
}
