package app.stronger.ui.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.SelectableDropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import app.stronger.ui.theme.menu

/**
 * A menu in Material 3 Expressive's look: its items sit in rounded groups with a gap between them, and the
 * item that is the current choice is filled in.
 *
 * [build] lists what is in it, top to bottom, and may leave items out with a plain `if`. It runs on every
 * recomposition, so it only describes the menu: the work goes in each item's `onClick`.
 */
@Composable
fun Menu(expanded: Boolean, onDismissRequest: () -> Unit, build: MenuBuilder.() -> Unit) {
    // The popup lays its content out even while closing, so the list is built whether or not it shows.
    val groups = MenuBuilder().apply(build).groups.filter { it.isNotEmpty() }
    DropdownMenuPopup(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        // The popup doesn't scroll by itself, and the exercise menu is taller than a small screen.
        // The padding inside leaves room for the groups' shadows, which the scrolling would cut off.
        modifier = Modifier.verticalScroll(rememberScrollState()).padding(MenuShadowRoom),
    ) {
        groups.forEachIndexed { g, entries ->
            if (g > 0) Spacer(Modifier.height(MenuDefaults.GroupSpacing))
            DropdownMenuGroup(shapes = MenuDefaults.groupShape(g, groups.size), containerColor = MaterialTheme.colorScheme.menu) {
                entries.forEachIndexed { i, entry ->
                    when (entry) {
                        is MenuEntry.Custom -> entry.content()
                        is MenuEntry.Item -> MenuItem(entry, i, entries.size)
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuItem(item: MenuEntry.Item, index: Int, count: Int) {
    val error = MaterialTheme.colorScheme.error
    val leading: (@Composable () -> Unit)? = item.leading ?: item.icon?.let { icon -> { Icon(icon, null, Modifier.size(MenuDefaults.LeadingIconSize)) } }
    val text = @Composable { Text(item.text) }
    val supporting: (@Composable () -> Unit)? = item.supporting?.let { { Text(it) } }
    if (item.selected != null) {
        SelectableDropdownMenuItem(
            selected = item.selected,
            onClick = item.onClick,
            text = text,
            shapes = MenuDefaults.itemShape(index, count),
            leadingIcon = leading,
            // An item with something of its own in front keeps it when chosen; the others get a tick.
            selectedLeadingIcon = leading ?: { Icon(Icons.Filled.Check, null, Modifier.size(MenuDefaults.LeadingIconSize)) },
            trailingContent = item.trailing,
            supportingText = supporting,
            enabled = item.enabled,
            // Clear, so the rows that aren't chosen don't show as tiles on the group's own colour.
            colors = MenuDefaults.selectableItemColors(containerColor = Color.Transparent),
        )
    } else {
        DropdownMenuItem(
            onClick = item.onClick,
            text = text,
            shape = MenuDefaults.itemShape(index, count).shape,
            leadingIcon = leading,
            trailingContent = item.trailing,
            supportingText = supporting,
            enabled = item.enabled,
            colors = if (item.danger) MenuDefaults.itemColors(textColor = error, leadingIconColor = error) else MenuDefaults.itemColors(),
        )
    }
}

private val MenuShadowRoom = 4.dp

/** What [Menu] shows; see there. */
class MenuBuilder {
    internal val groups = mutableListOf(mutableListOf<MenuEntry>())

    /**
     * One row. [danger] colours it as something that deletes. [selected] is for a menu that picks one of several:
     * true on the current choice, false on the others, null (the default) on a plain action.
     * [leading] replaces [icon] with anything else in front, such as a letter.
     */
    fun item(
        text: String,
        icon: ImageVector? = null,
        danger: Boolean = false,
        enabled: Boolean = true,
        selected: Boolean? = null,
        supporting: String? = null,
        leading: (@Composable () -> Unit)? = null,
        trailing: (@Composable () -> Unit)? = null,
        onClick: () -> Unit,
    ) {
        groups.last() += MenuEntry.Item(text, icon, danger, enabled, selected, supporting, leading, trailing, onClick)
    }

    /** Anything that isn't a row of text, such as a stepper. */
    fun custom(content: @Composable () -> Unit) {
        groups.last() += MenuEntry.Custom(content)
    }

    /** What follows goes in a group of its own, set a little apart: where a divider used to be. */
    fun group() {
        groups += mutableListOf<MenuEntry>()
    }
}

internal sealed interface MenuEntry {
    class Item(
        val text: String,
        val icon: ImageVector?,
        val danger: Boolean,
        val enabled: Boolean,
        val selected: Boolean?,
        val supporting: String?,
        val leading: (@Composable () -> Unit)?,
        val trailing: (@Composable () -> Unit)?,
        val onClick: () -> Unit,
    ) : MenuEntry

    class Custom(val content: @Composable () -> Unit) : MenuEntry
}
