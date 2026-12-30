package dev.ide.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.ide.ui.RailDestination
import dev.ide.ui.backend.BuildState
import dev.ide.ui.backend.RunStatus
import dev.ide.ui.components.CountBadge
import dev.ide.ui.components.busyRing
import dev.ide.ui.generated.resources.*
import dev.ide.ui.icons.CaIcons
import org.jetbrains.compose.resources.stringResource

/** Both the editor's bottom inset and the draggable dock must use the same measurements. */
internal data class WorkspaceLayout(val rows: Int, val itemHeight: Dp, val minWidth: Dp) {
    val height get() = itemHeight * rows + 10.dp
}

internal fun workspaceLayout(width: Dp, height: Dp, fontScale: Float, count: Int): WorkspaceLayout {
    // Keep controls reachable at large text sizes. Very short windows use a scrollable single row.
    val scale = fontScale.coerceAtLeast(1f)
    val minWidth = maxOf(48.dp, (42 * scale).dp)
    val itemHeight = maxOf(50.dp, (30 + 16 * scale).dp)
    val rows = if (width < minWidth * count && height >= itemHeight * 6 + 40.dp) 2 else 1
    return WorkspaceLayout(rows, itemHeight, minWidth)
}

internal class RightToolNavItem(
    val icon: ImageVector,
    val label: String,
    val open: Boolean,
    val onClick: () -> Unit,
    val busy: Boolean = false,
)

private class Destination(
    val label: String,
    val icon: ImageVector,
    val selected: Boolean = false,
    val detail: String? = null,
    val badge: Int = 0,
    val busy: Boolean = false,
    val failed: Boolean = false,
    val onClick: () -> Unit,
)

/** A single target per destination. Build never moves when the run state changes. */
@Composable
internal fun BottomNav(
    selected: RailDestination?,
    onSelect: (RailDestination) -> Unit,
    layout: WorkspaceLayout,
    build: BuildState,
    onBuild: () -> Unit,
    showSource: Boolean = true,
    rightTool: RightToolNavItem? = null,
    moreBadge: Int = 0,
) {
    val items = mutableListOf<Destination>()
    items += Destination(stringResource(Res.string.edchrome_files), CaIcons.folder, selected == RailDestination.Files) {
        onSelect(RailDestination.Files)
    }
    items += Destination(stringResource(Res.string.search), CaIcons.search, selected == RailDestination.Search) {
        onSelect(RailDestination.Search)
    }
    if (showSource) items += Destination(stringResource(Res.string.edbottomnav_source), CaIcons.gitBranch,
        selected == RailDestination.Source) { onSelect(RailDestination.Source) }
    if (rightTool != null) items += Destination(rightTool.label, rightTool.icon, rightTool.open,
        detail = if (rightTool.busy) stringResource(Res.string.buildc_working) else null,
        busy = rightTool.busy, onClick = rightTool.onClick)
    val status = when {
        build.stopped -> stringResource(Res.string.run_stopped)
        build.status == RunStatus.Failed -> stringResource(Res.string.buildc_status_failed)
        build.status == RunStatus.Running -> stringResource(Res.string.buildc_status_running)
        build.status == RunStatus.Succeeded -> stringResource(Res.string.buildc_status_succeeded)
        else -> stringResource(Res.string.buildc_status_idle)
    }
    val glyph = when {
        build.stopped -> CaIcons.minus
        build.status == RunStatus.Failed -> CaIcons.close
        build.status == RunStatus.Succeeded -> CaIcons.check
        else -> CaIcons.hammer
    }
    items += Destination(stringResource(Res.string.buildc_build), glyph, detail = status,
        busy = build.status == RunStatus.Running, failed = !build.stopped && build.status == RunStatus.Failed,
        onClick = onBuild)
    val notifications = stringResource(Res.string.notif_title)
    items += Destination(stringResource(Res.string.more), CaIcons.ellipsis, selected == RailDestination.More,
        detail = if (moreBadge > 0) "$notifications · $moreBadge" else null, badge = moreBadge) {
        onSelect(RailDestination.More)
    }
    Column(Modifier.fillMaxWidth().height(layout.height).padding(top = 10.dp).selectableGroup()) {
        val columns = (items.size + layout.rows - 1) / layout.rows
        for (group in items.chunked(columns)) {
            // A measured row inside horizontalScroll allows a 48 dp minimum even in a tiny split window.
            BoxWithConstraints(Modifier.fillMaxWidth().height(layout.itemHeight)) {
                val rowWidth = maxOf(maxWidth, layout.minWidth * group.size)
                Row(Modifier.horizontalScroll(rememberScrollState()).width(rowWidth).fillMaxHeight()) {
                    for (item in group) WorkspaceItem(item, Modifier.weight(1f).fillMaxHeight())
                }
            }
        }
    }
}

@Composable
private fun WorkspaceItem(item: Destination, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val color = when {
        item.failed -> colors.error
        item.selected || item.busy -> colors.primary
        else -> colors.onSurfaceVariant
    }
    Column(modifier.clip(RoundedCornerShape(12.dp))
        .selectable(item.selected, role = Role.Tab, onClick = item.onClick)
        .semantics(mergeDescendants = true) {
            contentDescription = item.label
            item.detail?.let { stateDescription = it }
        }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        // Reserve space for the unread count. Overlaying it hides the ellipsis at large font scales.
        Row(Modifier.heightIn(min = 26.dp).widthIn(min = 42.dp).clearAndSetSemantics { }
            .background(if (item.selected) colors.secondaryContainer else Color.Transparent, RoundedCornerShape(13.dp)),
            horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(if (item.badge > 0) 20.dp else 26.dp).busyRing(item.busy),
                contentAlignment = Alignment.Center) {
                Icon(item.icon, null, Modifier.size(20.dp), tint = if (item.selected) colors.onSecondaryContainer else color)
            }
            if (item.badge > 0) CountBadge(item.badge, Modifier)
        }
        Text(item.label, Modifier.clearAndSetSemantics { }, color = color, maxLines = 1,
            overflow = TextOverflow.Ellipsis, fontSize = 11.sp, lineHeight = 14.sp,
            fontWeight = if (item.selected) FontWeight.Bold else FontWeight.Medium)
    }
}
