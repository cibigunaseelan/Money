@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cibi.money.data.PaymentMonth
import com.cibi.money.data.UpcomingPayment
import com.cibi.money.data.formatAmountMinor
import com.cibi.money.data.nextUnpaidMonth
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val fullMonth = DateTimeFormatter.ofPattern("MMMM")
private val shortMonth = DateTimeFormatter.ofPattern("MMM")

/** The total of the next month with something to pay. Tapping it shows each payment under its month. */
@Composable
internal fun UpcomingSection(
    months: List<PaymentMonth>,
    today: LocalDate,
    /** Changes while the records are still loading; see [AnimatedAmount]. */
    loadKey: Any,
    actions: HomeActions,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val next = months.asSequence().flatMap { it.payments.asSequence() }.firstOrNull { !it.paid }
    val nextMonth = months.nextUnpaidMonth()
    SectionHeader("EMIs and dues")
    InsetGroup {
        CellRow(onClick = { open = !open }) {
            Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
                Text(
                    nextMonth?.let { "To pay in ${it.month.format(fullMonth)}" } ?: "Nothing left to pay",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Apple.colors.secondaryLabel,
                )
                AnimatedAmount(nextMonth?.unpaidMinor ?: 0L, loadKey, MaterialTheme.typography.displaySmall)
                if (next != null) {
                    val overdue = next.dueOn.isBefore(today)
                    Text(
                        "${if (overdue) "Overdue since" else "Next due"} ${readableDate(next.dueOn.toString())}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (overdue) Apple.colors.red else Apple.colors.orange,
                    )
                }
            }
            Icon(
                if (open) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                contentDescription = if (open) "Hide details" else "Show details",
                tint = Apple.colors.tertiaryLabel,
            )
        }
    }
    Reveal(open) {
        Column {
            months.forEach { month ->
                SectionHeader(month.month.format(fullMonth), trailing = formatAmountMinor(month.unpaidMinor))
                InsetGroup {
                    month.payments.forEachIndexed { index, payment ->
                        if (index > 0) CellDivider(start = 72.dp)
                        // Paid rows keep their own tick when the list around them changes.
                        key(payment.card?.id ?: payment.debt?.id, payment.name, payment.detail, payment.dueOn) {
                            PaymentRow(
                                payment,
                                today,
                                onClick = { if (payment.paid) actions.onCards() else actions.onChangeDue(payment) },
                                onPay = { actions.onPayDue(payment) },
                            )
                        }
                    }
                }
            }
            if (next != null) SectionFooter("Tap an amount to change it.")
        }
    }
}

/** The due date as a calendar tile, the amount and what it is for, then Pay or a tick. */
@Composable
fun PaymentRow(
    payment: UpcomingPayment,
    today: LocalDate,
    onPay: () -> Unit,
    onClick: (() -> Unit)? = null,
) {
    val overdue = !payment.paid && payment.dueOn.isBefore(today)
    val accent =
        when {
            payment.paid -> Apple.colors.green
            overdue -> Apple.colors.red
            else -> MaterialTheme.colorScheme.primary
        }
    CellRow(onClick = onClick) {
        DateTile(payment.dueOn, accent)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(
                formatAmountMinor(payment.amountMinor),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (payment.paid) Apple.colors.secondaryLabel else MaterialTheme.colorScheme.onSurface,
            )
            Text(payment.name, style = MaterialTheme.typography.bodyMedium)
            Text(
                payment.detail +
                    if (payment.paid) {
                        " · Paid"
                    } else if (overdue) {
                        " · Overdue"
                    } else {
                        ""
                    },
                style = MaterialTheme.typography.bodySmall,
                color = if (overdue) Apple.colors.red else Apple.colors.secondaryLabel,
            )
        }
        AnimatedContent(
            targetState = payment.paid,
            transitionSpec = {
                (
                    scaleIn(
                        Apple.settle(),
                        initialScale = 0.6f,
                    ) + fadeIn(Apple.settle())
                ).togetherWith(fadeOut(Apple.settle()))
            },
            contentAlignment = Alignment.Center,
            label = "paid",
        ) { paid ->
            if (paid) {
                Icon(Icons.Filled.Check, contentDescription = "Paid", tint = Apple.colors.green)
            } else {
                TintedButton(onClick = onPay) { Text("Pay") }
            }
        }
    }
}

@Composable
private fun DateTile(
    date: LocalDate,
    accent: Color,
) {
    Column(
        Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(accent.copy(alpha = 0.12f)),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(3.dp))
        Text(date.dayOfMonth.toString(), style = MaterialTheme.typography.titleMedium, color = accent)
        Text(date.format(shortMonth), style = MaterialTheme.typography.labelSmall, color = accent)
    }
}
