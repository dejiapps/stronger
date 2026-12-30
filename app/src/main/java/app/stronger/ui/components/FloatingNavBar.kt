package app.stronger.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp

/**
 * The room a tab's screen must leave under its last row so it clears the floating toolbar (and the
 * system's navigation bar). Zero on every other screen.
 */
val LocalBottomBarInset = compositionLocalOf { 0.dp }

/** One tab in the toolbar. */
class NavBarItem(val label: String, val icon: ImageVector, val onClick: () -> Unit)

/** The action at the end of the toolbar, which belongs to the tab on screen. */
@Stable
class NavBarFab(val icon: ImageVector, val label: String, val onClick: () -> Unit)

/** Each tab's action, by the tab's label, so a tab that is fading out can't clear the next one's. */
@Stable
class NavBarFabs {
    val byTab = mutableStateMapOf<String, NavBarFab>()
}

val LocalNavBarFabs = staticCompositionLocalOf<NavBarFabs?> { null }

/** Gives the tab called [tab] the toolbar's action button for as long as its screen is shown. */
@Composable
fun NavBarAction(tab: String, icon: ImageVector, label: String, onClick: () -> Unit) {
    val fabs = LocalNavBarFabs.current ?: return
    val current by rememberUpdatedState(onClick)
    DisposableEffect(fabs, tab, icon, label) {
        fabs.byTab[tab] = NavBarFab(icon, label) { current() }
        onDispose { fabs.byTab.remove(tab) }
    }
}

private val ItemSize = 48.dp
private val FabSize = 56.dp
private val LabelWidth = 72.dp
private val ItemSpacing = 4.dp
private val FabGap = 8.dp

private fun <T> bouncy() = spring<T>(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow)

/**
 * The floating toolbar the tabs live in: a primary-coloured pill of icons, where the selected tab
 * springs open into a background-coloured pill with its name, and a flat action button at the end
 * that shrinks away when [fab] is null.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FloatingNavBar(items: List<NavBarItem>, selectedIndex: Int, fab: NavBarFab?, modifier: Modifier = Modifier) {
    val haptics = LocalHapticFeedback.current
    // The name only fits on a phone of ordinary width at an ordinary text size; otherwise the selected tab is just highlighted.
    val hideLabel = LocalDensity.current.fontScale > 1.25f || LocalConfiguration.current.screenWidthDp < 400

    // Keeps the last action while the button shrinks, so its icon doesn't vanish first.
    var lastFab by remember { mutableStateOf(fab) }
    if (fab != null) lastFab = fab
    val fabScale by animateFloatAsState(if (fab != null) 1f else 0f, bouncy(), label = "fab")
    val shownFab = lastFab

    // The toolbar and its button are laid out here rather than in the toolbar's own button slot, which
    // keeps the button's room when there is none and so leaves the pill off centre.
    Row(
        modifier.windowInsetsPadding(WindowInsets.navigationBars).padding(horizontal = 16.dp).padding(bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NavBarPill(items, selectedIndex, hideLabel)
        if (fabScale > 0.01f && shownFab != null) {
            Spacer(Modifier.width(FabGap * fabScale))
            Box(Modifier.size(FabSize * fabScale), contentAlignment = Alignment.Center) {
                FloatingActionButton(
                    onClick = { if (fab != null) { haptics.performHapticFeedback(HapticFeedbackType.ContextClick); fab.onClick() } },
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shape = MaterialTheme.shapes.large,
                    elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp),
                    modifier = Modifier.requiredSize(FabSize).graphicsLayer { scaleX = fabScale; scaleY = fabScale },
                ) {
                    Icon(shownFab.icon, shownFab.label)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun NavBarPill(items: List<NavBarItem>, selectedIndex: Int, hideLabel: Boolean) {
    val haptics = LocalHapticFeedback.current
    HorizontalFloatingToolbar(
        expanded = true,
        // Lifted off the page, as it was in the toolbar's button slot.
        modifier = Modifier.shadow(3.dp, FloatingToolbarDefaults.ContainerShape),
        colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(
            toolbarContentColor = MaterialTheme.colorScheme.onSurface,
            toolbarContainerColor = MaterialTheme.colorScheme.primary,
        ),
    ) {
        items.forEachIndexed { index, item ->
            val selected = selectedIndex == index
            val showLabel = selected && !hideLabel
            val labelWidth by animateDpAsState(if (showLabel) LabelWidth else 0.dp, bouncy(), label = "label")
            val content = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.background
            IconButton(
                shapes = IconButtonDefaults.shapes(),
                onClick = {
                    if (!selected) haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                    item.onClick()
                },
                modifier = Modifier.width(ItemSize + labelWidth.coerceAtLeast(0.dp)).height(ItemSize),
                colors = IconButtonDefaults.filledIconButtonColors(
                    contentColor = content,
                    containerColor = if (selected) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.primary,
                ),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 8.dp),
                ) {
                    // The name is the icon's description unless it is written next to it.
                    Icon(item.icon, if (showLabel) null else item.label, Modifier.size(24.dp), tint = content)
                    if (showLabel) {
                        Spacer(Modifier.width(8.dp))
                        Text(item.label, style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false, color = content)
                    }
                }
            }
            if (index < items.size - 1) Spacer(Modifier.width(ItemSpacing))
        }
    }
}
