@file:Suppress("ktlint:standard:function-naming")
@file:OptIn(ExperimentalLayoutApi::class)

package com.cibi.money.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.cibi.money.data.CategoryGroup
import com.cibi.money.data.categoryGroup
import com.cibi.money.data.formatAmountMinor
import com.cibi.money.data.spendingByGroup
import kotlin.math.PI
import kotlin.math.atan2

private val ringSize = 208.dp
private const val GAP_DEGREES = 3f

/** The slice under a point [fromTop] degrees clockwise from the top, given each slice's [shares] of the ring. */
internal fun sliceAt(
    fromTop: Float,
    shares: List<Float>,
): Int {
    var end = 0f
    shares.forEachIndexed { index, share ->
        end += share * 360f
        if (fromTop < end) return index
    }
    return shares.lastIndex
}

/**
 * Where the money went, as a ring of category families. Tap a slice or its label: the ring turns its
 * attention to it, the middle shows its amount, and its categories open below.
 */
@Composable
fun SpendingRing(
    byCategory: List<Pair<String?, Long>>,
    nameOf: (String?) -> String,
) {
    val slices = spendingByGroup(byCategory, nameOf)
    val total = slices.sumOf { it.second }
    if (total <= 0) return
    var picked by rememberSaveable { mutableStateOf<CategoryGroup?>(null) }
    val shown = picked?.takeIf { group -> slices.any { it.first == group } }
    val haptics = LocalHapticFeedback.current
    val pick = { group: CategoryGroup ->
        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        picked = if (shown == group) null else group
    }
    InsetGroup {
        Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(contentAlignment = Alignment.Center) {
                Ring(slices.map { it.first to it.second.toFloat() / total }, shown, pick)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val amount = slices.firstOrNull { it.first == shown }?.second ?: total
                    Text(shown?.label ?: "Spent", style = MaterialTheme.typography.bodySmall, color = Apple.colors.secondaryLabel)
                    AnimatedAmount(amount, Unit, MaterialTheme.typography.titleLarge)
                    if (shown != null) {
                        Text("${amount * 100 / total}%", style = MaterialTheme.typography.bodySmall, color = Apple.colors.secondaryLabel)
                    }
                }
            }
            FlowRow(
                Modifier.fillMaxWidth().padding(top = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                slices.forEach { (group, _) -> key(group) { SliceLabel(group, group == shown) { pick(group) } } }
            }
        }
        // Keeps the last family's rows while they fold away.
        val last = remember { arrayOf(shown) }
        if (shown != null) last[0] = shown
        Reveal(shown != null) {
            Column {
                byCategory.filter { categoryGroup(nameOf(it.first)) == last[0] }.forEach { (id, amount) ->
                    CellDivider()
                    ValueRow(nameOf(id), formatAmountMinor(amount))
                }
            }
        }
    }
}

@Composable
private fun Ring(
    shares: List<Pair<CategoryGroup, Float>>,
    picked: CategoryGroup?,
    onPick: (CategoryGroup) -> Unit,
) {
    // Draws itself round once, then follows changes.
    val drawn = rememberFill(1f, delayMillis = 200)
    val current by rememberUpdatedState(shares)
    val choose by rememberUpdatedState(onPick)
    val arcs =
        shares.map { (group, share) ->
            key(group) {
                val size by animateFloatAsState(share, Apple.settle(), label = "share")
                val lift by animateFloatAsState(if (group == picked) 1f else 0f, spring(0.6f, 400f), label = "lift")
                val alpha by animateFloatAsState(if (picked == null || group == picked) 1f else 0.28f, Apple.settle(), label = "dim")
                Triple(group.tint.copy(alpha = alpha), size, lift)
            }
        }
    Canvas(
        // The labels below do the same for screen readers.
        Modifier.size(ringSize).pointerInput(Unit) {
            detectTapGestures { tap ->
                val from = tap - Offset(size.width / 2f, size.height / 2f)
                val away = from.getDistance() / (size.width / 2f)
                if (away !in 0.55f..1.1f) return@detectTapGestures
                val degrees = (atan2(from.y, from.x) * 180 / PI + 450) % 360
                choose(current[sliceAt(degrees.toFloat(), current.map { it.second })].first)
            }
        },
    ) {
        val room = 5.dp.toPx()
        val width = 22.dp.toPx()
        var start = -90f
        arcs.forEach { (color, share, lift) ->
            val sweep = share * 360f * drawn
            val gap = if (arcs.size > 1) GAP_DEGREES else 0f
            val line = width + lift * room * 2
            val inset = room + width / 2
            if (sweep > gap) {
                drawArc(
                    color,
                    start + gap / 2,
                    sweep - gap,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = Size(size.width - inset * 2, size.height - inset * 2),
                    style = Stroke(line, cap = StrokeCap.Butt),
                )
            }
            start += sweep
        }
    }
}

@Composable
private fun SliceLabel(
    group: CategoryGroup,
    picked: Boolean,
    onClick: () -> Unit,
) {
    val touch = remember { MutableInteractionSource() }
    val fill by animateColorAsState(if (picked) group.tint.copy(alpha = 0.2f) else Apple.colors.fill, Apple.settle(), label = "label")
    Row(
        Modifier
            .heightIn(min = 48.dp)
            .scale(pressScale(touch))
            .clip(CircleShape)
            .background(fill)
            .selectable(picked, touch, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(group.tint))
        Text(group.label, style = MaterialTheme.typography.bodyMedium)
    }
}
