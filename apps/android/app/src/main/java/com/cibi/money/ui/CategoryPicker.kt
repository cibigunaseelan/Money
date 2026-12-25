@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LocalActivity
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cibi.money.data.CategoryGroup
import com.cibi.money.data.categoryGroup

/** Up to this many categories are all shown at once; more are folded into groups. */
private const val SHOWN_AT_ONCE = 8
private const val COLUMNS = 4

val CategoryGroup.icon: ImageVector
    get() =
        when (this) {
            CategoryGroup.FOOD -> Icons.Rounded.Restaurant
            CategoryGroup.HOME -> Icons.Rounded.Home
            CategoryGroup.TRAVEL -> Icons.Rounded.DirectionsCar
            CategoryGroup.SHOPPING -> Icons.Rounded.ShoppingBag
            CategoryGroup.HEALTH -> Icons.Rounded.Favorite
            CategoryGroup.FUN -> Icons.Rounded.LocalActivity
            CategoryGroup.PEOPLE -> Icons.Rounded.Groups
            CategoryGroup.MONEY -> Icons.Rounded.AccountBalanceWallet
            CategoryGroup.OTHER -> Icons.Rounded.Category
        }

/** One colour per family, the same in the picker and the spending ring. Lighter on dark surfaces. */
val CategoryGroup.tint: Color
    @Composable get() {
        val base =
            when (this) {
                CategoryGroup.FOOD -> Color(0xFFE8590C)
                CategoryGroup.HOME -> Color(0xFF0071E3)
                CategoryGroup.TRAVEL -> Color(0xFF0B8A8F)
                CategoryGroup.SHOPPING -> Color(0xFFD6336C)
                CategoryGroup.HEALTH -> Color(0xFF2B8A3E)
                CategoryGroup.FUN -> Color(0xFF8E44D6)
                CategoryGroup.PEOPLE -> Color(0xFFB7791F)
                CategoryGroup.MONEY -> Color(0xFF5856D6)
                CategoryGroup.OTHER -> Color(0xFF7C7C80)
            }
        val dark = Apple.colors.cell != Color.White
        return if (dark) lerp(base, Color.White, 0.28f) else base
    }

/**
 * The chosen category on one row; tapping it opens a short sheet. [options] come most used first,
 * so the first few are offered straight away and the rest wait inside their group.
 */
@Composable
fun CategoryRow(
    options: List<Pick>,
    selected: String?,
    onPick: (String) -> Unit,
    onNew: (() -> Unit)? = null,
) {
    var open by remember { mutableStateOf(false) }
    PickedRow("Category", options.firstOrNull { it.value == selected }) { open = true }
    WhileOpen(open) {
        CategorySheet(
            options,
            selected,
            onDismiss = { open = false },
            onNew =
                onNew?.let {
                    {
                        it()
                        open = false
                    }
                },
        ) {
            onPick(it)
            open = false
        }
    }
}

@Composable
private fun CategorySheet(
    options: List<Pick>,
    selected: String?,
    onDismiss: () -> Unit,
    onNew: (() -> Unit)?,
    onPick: (String) -> Unit,
) {
    // Shown as chosen at once, while the sheet stays a moment before leaving.
    var chosen by remember { mutableStateOf(selected) }
    val leaving = sheetLeaving
    val pick = { value: String ->
        if (!leaving) {
            chosen = value
            onPick(value)
        }
    }
    val groups = remember(options) { options.groupBy { categoryGroup(it.title) }.toSortedMap() }
    val folded = options.size > SHOWN_AT_ONCE
    val often = if (folded) options.take(COLUMNS) else options
    var openGroup by remember {
        mutableStateOf(options.firstOrNull { it.value == selected && it !in often }?.let { categoryGroup(it.title) })
    }
    AppSheet(onDismiss, linger = chosen != selected) {
        Column(
            Modifier
                .fillMaxWidth()
                // Never the whole screen: the entry stays in sight behind it.
                .heightIn(max = LocalConfiguration.current.screenHeightDp.dp * 0.62f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Apple.gutter),
        ) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (folded) "Often used" else "Category",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f).padding(vertical = 13.dp),
                )
                if (onNew != null) TextButton(onClick = { if (!leaving) onNew() }) { Text("New") }
            }
            InsetGroup {
                if (options.isEmpty()) NoteRow("No categories yet.")
                TileGrid(often, chosen, pick)
            }
            if (folded) {
                Spacer(Modifier.height(16.dp))
                InsetGroup {
                    groups.entries.forEachIndexed { index, (group, members) ->
                        if (index > 0) CellDivider(start = 64.dp)
                        GroupRow(group, members, open = openGroup == group) {
                            openGroup = if (openGroup == group) null else group
                        }
                        Reveal(openGroup == group) { TileGrid(members, chosen, pick) }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** A family of categories: what is in it, and an arrow that turns as it opens. */
@Composable
private fun GroupRow(
    group: CategoryGroup,
    members: List<Pick>,
    open: Boolean,
    onToggle: () -> Unit,
) {
    val turn by animateFloatAsState(if (open) 180f else 0f, Apple.settle(), label = "groupArrow")
    CellRow(modifier = Modifier.semantics { stateDescription = if (open) "Open" else "Closed" }, onClick = onToggle) {
        IconTile(group.icon, group.tint, 36.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(group.label, style = MaterialTheme.typography.bodyLarge)
            Text(
                members.joinToString(", ") { it.title },
                style = MaterialTheme.typography.bodySmall,
                color = Apple.colors.secondaryLabel,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            Icons.Rounded.KeyboardArrowDown,
            contentDescription = null,
            tint = Apple.colors.tertiaryLabel,
            modifier = Modifier.rotate(turn),
        )
    }
}

@Composable
private fun TileGrid(
    options: List<Pick>,
    selected: String?,
    onPick: (String) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(8.dp)) {
        options.chunked(COLUMNS).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { option -> CategoryTile(option, option.value == selected, Modifier.weight(1f)) { onPick(option.value) } }
                repeat(COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun CategoryTile(
    option: Pick,
    chosen: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val group = categoryGroup(option.title)
    val tint = group.tint
    val haptics = LocalHapticFeedback.current
    val touch = remember { MutableInteractionSource() }
    val fill by animateColorAsState(if (chosen) tint else tint.copy(alpha = 0.14f), Apple.settle(), label = "tileFill")
    Column(
        modifier
            .scale(pressScale(touch))
            .selectable(chosen, touch, indication = null, role = Role.RadioButton) {
                if (!chosen) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                onClick()
            }.padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier
                .size(48.dp)
                .burst(chosen, tint)
                .scale(rememberPop(chosen))
                .clip(CircleShape)
                .background(fill),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (chosen) Icons.Rounded.Check else group.icon,
                contentDescription = null,
                tint = if (chosen) Color.White else tint,
                modifier = Modifier.size(24.dp),
            )
        }
        Text(
            option.title,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
