package com.pixgo.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pixgo.app.R
import com.pixgo.app.ui.icons.Icon
import com.pixgo.app.ui.icons.PixGoIcons
import com.pixgo.app.ui.localization.pixGoStringResource as stringResource
import com.pixgo.app.ui.test.PixGoTestTags
import com.pixgo.app.ui.theme.PillShape

private data class StudioDestination(val title: Int, val icon: ImageVector, val tag: String)
private val studioDestinations = listOf(
    StudioDestination(R.string.studio_nav_home, PixGoIcons.Home, PixGoTestTags.STUDIO_NAV_HOME),
    StudioDestination(R.string.studio_nav_assets, PixGoIcons.PhotoLibrary, PixGoTestTags.STUDIO_NAV_ASSETS),
    StudioDestination(R.string.studio_nav_ai, PixGoIcons.Palette, PixGoTestTags.STUDIO_NAV_AI),
    StudioDestination(R.string.studio_nav_works, PixGoIcons.Landscape, PixGoTestTags.STUDIO_NAV_WORKS),
    StudioDestination(R.string.studio_nav_settings, PixGoIcons.Settings, PixGoTestTags.STUDIO_NAV_SETTINGS)
)

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
fun PixGoNavigationShell(selected: Int, expanded: Boolean, onNavigate: (Int) -> Unit, content: @Composable () -> Unit) {
    val visible = selected in studioDestinations.indices
    val density = LocalDensity.current
    var collapsed by remember(selected, expanded) { mutableStateOf(false) }
    val scroll = remember(selected, expanded, density) {
        object : NestedScrollConnection {
            var distance = 0f
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && visible && !expanded) {
                    if (consumed.y * distance < 0) distance = 0f
                    distance += consumed.y
                    if (distance < with(density) { -36.dp.toPx() }) collapsed = true
                    if (distance > with(density) { 16.dp.toPx() }) collapsed = false
                }
                return Offset.Zero
            }
        }
    }
    Row(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }) {
        if (visible && expanded) {
            NavigationRail(containerColor = MaterialTheme.colorScheme.surface, modifier = Modifier.width(96.dp)) {
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(Modifier.height(16.dp))
                    studioDestinations.forEachIndexed { index, destination ->
                        NavigationRailItem(selected = selected == index, onClick = { onNavigate(index) },
                            icon = { Icon(destination.icon, null, Modifier.size(24.dp)) },
                            label = { Text(stringResource(destination.title), maxLines = 1) },
                            modifier = Modifier.testTag(destination.tag))
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight().nestedScroll(scroll)) {
            val bottomSafe = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            val keyboardVisible = WindowInsets.ime.getBottom(density) > 0
            val floatingVisible = visible && !expanded && !keyboardVisible
            val floatingInset = if (floatingVisible) 76.dp + bottomSafe else 0.dp
            CompositionLocalProvider(LocalPixGoPrimaryDestination provides visible,
                LocalPixGoBottomNavigation provides (visible && !expanded),
                LocalPixGoBottomNavigationInset provides floatingInset) { content() }
            if (floatingVisible) {
                val width by animateDpAsState(if (collapsed) 56.dp else minOf(maxWidth - 24.dp, 440.dp), label = "navigation-width")
                val alignment by animateFloatAsState(if (collapsed) 1f else 0f, label = "navigation-position")
                val horizontalLabels = maxWidth >= 380.dp && density.fontScale <= 1.2f
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                    .padding(horizontal = 12.dp, vertical = 10.dp)) {
                    Surface(modifier = Modifier.align(Alignment.BottomCenter).width(width).height(56.dp)
                        .graphicsLayer { translationX = (this@BoxWithConstraints.maxWidth.toPx() - 24.dp.toPx() - width.toPx()) / 2f * alignment }
                        .testTag(PixGoTestTags.STUDIO_NAV_FLOATING),
                        shape = PillShape, color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)), shadowElevation = 4.dp) {
                        if (collapsed) {
                            IconButton(onClick = { collapsed = false }, modifier = Modifier.fillMaxSize().testTag(PixGoTestTags.STUDIO_NAV_EXPAND)) {
                                Icon(PixGoIcons.Camera, stringResource(R.string.studio_nav_expand), Modifier.size(26.dp), tint = MaterialTheme.colorScheme.primary)
                            }
                        } else Row(Modifier.fillMaxSize().padding(horizontal = 4.dp).selectableGroup(), verticalAlignment = Alignment.CenterVertically) {
                            studioDestinations.forEachIndexed { index, destination ->
                                val active = selected == index
                                val background by animateColorAsState(if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.10f) else Color.Transparent, label = "navigation-chip")
                                val scale by animateFloatAsState(if (active) 1f else 0.94f, animationSpec = spring(dampingRatio = 0.6f), label = "navigation-icon")
                                val label = stringResource(destination.title)
                                Box(Modifier.weight(if (!horizontalLabels && active) 1.7f else 1f).fillMaxHeight()
                                    .selectable(active, role = Role.Tab, onClick = { collapsed = false; onNavigate(index) })
                                    .semantics { contentDescription = label }.testTag(destination.tag), contentAlignment = Alignment.Center) {
                                    Surface(shape = MaterialTheme.shapes.medium, color = background) {
                                        Row(Modifier.padding(horizontal = 6.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Icon(destination.icon, null, Modifier.size(21.dp).graphicsLayer { scaleX = scale; scaleY = scale },
                                                tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                                            if (horizontalLabels || active) Text(label, maxLines = 1, style = MaterialTheme.typography.labelSmall,
                                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                                color = if (active) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
