package com.pixgo.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FabPosition
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import com.pixgo.app.ui.theme.PixGoMotion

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
    contentWindowInsets: WindowInsets = ScaffoldDefaults.contentWindowInsets,
    content: @Composable (PaddingValues) -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val isDarkBackdrop = colorScheme.background.luminance() < 0.5f
    val backdrop = if (isDarkBackdrop) {
        Brush.verticalGradient(
            colors = listOf(
                colorScheme.background,
                colorScheme.background
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                colorScheme.background,
                colorScheme.surface.copy(alpha = 0.96f),
                colorScheme.primaryContainer.copy(alpha = 0.10f),
                colorScheme.surfaceVariant.copy(alpha = 0.24f),
                colorScheme.background
            )
        )
    }
    var entered by remember { mutableStateOf(false) }
    val enterAlpha by animateFloatAsState(
        targetValue = if (entered) 1f else 0.96f,
        animationSpec = tween(
            durationMillis = PixGoMotion.MEDIUM_DURATION,
            easing = PixGoMotion.StandardDecelerateEasing
        )
    )
    val enterScale by animateFloatAsState(
        targetValue = if (entered) 1f else 0.992f,
        animationSpec = tween(
            durationMillis = PixGoMotion.MEDIUM_DURATION,
            easing = PixGoMotion.EmphasizedDecelerateEasing
        )
    )

    LaunchedEffect(Unit) {
        entered = true
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(backdrop)
    ) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = enterAlpha
                    scaleX = enterScale
                    scaleY = enterScale
                },
            topBar = topBar,
            bottomBar = bottomBar,
            snackbarHost = snackbarHost,
            floatingActionButton = floatingActionButton,
            floatingActionButtonPosition = floatingActionButtonPosition,
            containerColor = containerColor,
            contentColor = contentColor,
            contentWindowInsets = contentWindowInsets,
            content = content
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PixGoTopAppBar(
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {}
) {
    val colorScheme = MaterialTheme.colorScheme
    val isDarkTopBar = colorScheme.background.luminance() < 0.5f
    val topBarContainerColor = if (isDarkTopBar) {
        colorScheme.background
    } else {
        colorScheme.surface.copy(alpha = 0.94f)
    }
    val topBarScrolledContainerColor = if (isDarkTopBar) {
        colorScheme.background
    } else {
        colorScheme.surface.copy(alpha = 0.98f)
    }

    TopAppBar(
        modifier = modifier.fillMaxWidth(),
        title = title,
        navigationIcon = navigationIcon,
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = topBarContainerColor,
            scrolledContainerColor = topBarScrolledContainerColor,
            titleContentColor = colorScheme.onSurface,
            navigationIconContentColor = colorScheme.primary,
            actionIconContentColor = colorScheme.primary
        )
    )
}
