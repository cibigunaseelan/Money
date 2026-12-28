@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import com.cibi.money.data.Card
import com.cibi.money.data.CardActual
import com.cibi.money.data.CardEmi
import com.cibi.money.data.Category
import com.cibi.money.data.Debt
import com.cibi.money.data.EmiActual
import com.cibi.money.data.Operation
import com.cibi.money.data.cardBilledAmount
import com.cibi.money.data.cardEmis
import com.cibi.money.data.cardOwed
import com.cibi.money.data.emiInstallment
import com.cibi.money.data.formatAmountMinor
import com.cibi.money.data.isBillDay
import com.cibi.money.data.outstanding
import com.cibi.money.data.parseAmountMinor
import com.cibi.money.data.parseSignedAmountMinor
import com.cibi.money.data.reconcileCard
import java.time.LocalDate

/** Checks a card against the bank: the bill, everything owed, and each EMI. */
@Composable
fun ReconcileCardSheet(
    card: Card,
    categories: List<Category>,
    operations: List<Operation>,
    onDismiss: () -> Unit,
    onSave: (CardActual, String) -> Unit,
) {
    val today = LocalDate.now()
    val emis = cardEmis(card, operations, today)
    val billDay = isBillDay(card, today)
    var bill by remember(card.id) { mutableStateOf("") }
    var owed by remember(card.id) { mutableStateOf("") }
    var reason by remember(card.id) { mutableStateOf("") }
    // Only what was typed, by purchase; an untouched EMI is left as it is.
    val monthly = remember(card.id) { mutableStateMapOf<String, String>() }
    val left = remember(card.id) { mutableStateMapOf<String, String>() }

    val billMinor = parseSignedAmountMinor(bill)
    val owedMinor = parseSignedAmountMinor(owed)
    val typedEmis = emis.filter { it.operation.id in monthly || it.operation.id in left }
    val emiActuals =
        typedEmis.mapNotNull { emi ->
            val id = emi.operation.id
            val amount = parseAmountMinor(monthly[id] ?: emi.monthlyInput())
            val months = (left[id] ?: emi.leftInput()).toIntOrNull()
            if (amount == null || months == null) null else EmiActual(id, amount, months)
        }
    val readable =
        (bill.isBlank() || billMinor != null) &&
            (owed.isBlank() || owedMinor != null) &&
            emiActuals.size == typedEmis.size
    val actual = CardActual(owedMinor, billMinor, emiActuals)
    val result = runCatching { reconcileCard(card, operations, actual, today) }
    val plan =
        result
            .getOrNull()
            .orEmpty()
            .takeIf { readable }
            .orEmpty()

    EditSheet(
        title = "Reconcile ${card.name}",
        saveEnabled = plan.isNotEmpty() && reason.length <= 500,
        onDismiss = onDismiss,
        onSave = {
            onSave(actual, reason)
            onDismiss()
        },
    ) {
        InsetGroup {
            ValueRow("Recorded bill", formatAmountMinor(cardBilledAmount(card, operations, today)))
            CellDivider()
            ValueRow("Recorded total owed", formatAmountMinor(cardOwed(card, operations)))
        }
        if (billDay) {
            SectionFooter("Your bill is made today, so any difference goes on it.")
        } else {
            SheetField(bill, { bill = it }, "Left to pay on this bill (₹)", KeyboardType.Decimal)
        }
        SheetField(owed, { owed = it }, "Total owed, EMIs included (₹)", KeyboardType.Decimal)
        emis.forEach { emi ->
            val id = emi.operation.id
            val name =
                emi.operation.note.ifBlank { null }
                    ?: categories.firstOrNull { it.id == emi.operation.categoryId }?.name
                    ?: "Purchase"
            SectionHeader("$name EMI", trailing = "${emi.billedMonths} of ${emi.operation.emiMonths} billed")
            SheetField(monthly[id] ?: emi.monthlyInput(), { monthly[id] = it }, "Monthly EMI (₹)", KeyboardType.Decimal)
            SheetField(left[id] ?: emi.leftInput(), { left[id] = it }, "Months not billed yet", KeyboardType.Number)
        }
        SheetField(reason, { reason = it }, "Reason (optional)", singleLine = false)
        if (plan.isNotEmpty()) {
            val changed = plan.map { it.id }.toSet()
            val after = operations.filter { it.id !in changed } + plan
            InsetGroup {
                ValueRow("Bill after saving", formatAmountMinor(cardBilledAmount(card, after, today)))
                CellDivider()
                ValueRow("Total owed after saving", formatAmountMinor(cardOwed(card, after)))
            }
        }
        result.exceptionOrNull()?.takeIf { readable }?.let {
            SectionFooter(it.message ?: "Check the amounts.", color = Apple.colors.red)
        }
        SectionFooter(
            "Leave blank what you haven't checked. The difference is saved as a correction, not as spending. " +
                "If you missed a payment, purchase or fee, add that instead.",
        )
        if (emis.isNotEmpty()) {
            SectionFooter("Changing an EMI also changes the amount of its purchase in your spending. Bills already paid stay the same.")
        }
    }
}

private fun CardEmi.monthlyInput() = amountInput(emiInstallment(operation.amountMinor, operation.emiMonths))

private fun CardEmi.leftInput() = (operation.emiMonths - billedMonths).toString()

/** Checks a loan against what the lender says is still owed. */
@Composable
fun ReconcileDebtSheet(
    debt: Debt,
    operations: List<Operation>,
    onDismiss: () -> Unit,
    onSave: (Long, String) -> Unit,
) {
    val current = outstanding(debt, operations)
    var actual by remember(debt.id) { mutableStateOf("") }
    var reason by remember(debt.id) { mutableStateOf("") }
    val actualMinor = parseSignedAmountMinor(actual)
    EditSheet(
        title = "Reconcile ${debt.name}",
        saveEnabled = actualMinor != null && actualMinor >= 0 && actualMinor != current && reason.length <= 500,
        onDismiss = onDismiss,
        onSave = {
            onSave(requireNotNull(actualMinor), reason)
            onDismiss()
        },
    ) {
        InsetGroup { ValueRow("Recorded amount owed", formatAmountMinor(current)) }
        SheetField(actual, { actual = it }, "Actual amount owed (₹)", KeyboardType.Decimal)
        SheetField(reason, { reason = it }, "Reason (optional)", singleLine = false)
        SectionFooter("The difference is saved as a correction, not as spending. If you missed a payment or interest, add that instead.")
    }
}
