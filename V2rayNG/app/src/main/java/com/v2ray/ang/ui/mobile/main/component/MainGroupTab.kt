package net.ragiljarvis.lara.ui.mobile.main.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import net.ragiljarvis.lara.R
import net.ragiljarvis.lara.dto.UserGroupItem

/**
 * Collapsible header for one user-defined group section.
 *
 * The whole row toggles expand/collapse; the trailing icons are stop-propagated so pinging the
 * group or opening its menu does not also collapse it.
 */
@Composable
fun GroupSectionHeader(
    group: UserGroupItem,
    isTesting: Boolean,
    onToggleCollapsed: () -> Unit,
    onPingAll: () -> Unit,
    onEditGroup: () -> Unit,
    onDeleteGroup: () -> Unit,
    onAddSubgroup: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDefaultGroup = group.id.isEmpty()
    var menuOpen by remember { mutableStateOf(false) }
    val chevronRotation = if (group.collapsed) 0f else -90f

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onToggleCollapsed),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp + 16.dp * group.depth, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_expand_more_24dp),
                contentDescription = stringResource(
                    if (group.collapsed) R.string.acc_expand_group else R.string.acc_collapse_group
                ),
                modifier = Modifier
                    .size(22.dp)
                    .rotate(chevronRotation),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = group.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = group.serverCount.toString(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!isDefaultGroup) {
                IconButton(onClick = onPingAll, enabled = !isTesting) {
                    Icon(
                        painter = painterResource(R.drawable.ic_flash_on_24dp),
                        contentDescription = stringResource(R.string.acc_ping_all_in_group),
                        tint = if (isTesting) {
                            MaterialTheme.colorScheme.outline
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                    )
                }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_more_vert_24dp),
                            contentDescription = stringResource(R.string.acc_edit_group),
                        )
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        GroupSectionMenuItem(R.string.title_rename_group) {
                            menuOpen = false
                            onEditGroup()
                        }
                        GroupSectionMenuItem(R.string.title_add_subgroup) {
                            menuOpen = false
                            onAddSubgroup()
                        }
                        GroupSectionMenuItem(R.string.title_delete_group) {
                            menuOpen = false
                            onDeleteGroup()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupSectionMenuItem(labelRes: Int, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(stringResource(labelRes)) },
        onClick = onClick,
    )
}
