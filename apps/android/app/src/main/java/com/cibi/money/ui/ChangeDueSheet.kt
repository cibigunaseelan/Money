@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import com.cibi.money.data.Operation
import com.cibi.money.data.UpcomingPayment
import com.cibi.money.data.changeDue
import com.cibi.money.data.changeEmi
import com.cibi.money.data.clearDue
import com.cibi.money.data.emiInstallment
import com.cibi.money.data.isDueNow
import com.cibi.money.data.moveToNextBill
import com.cibi.money.data.nextBillDue
import com.cibi.money.data.parseAmountMinor
import com.cibi.money.data.parseSignedAmountMinor
import java.time.LocalDate

/** Works out the entries to save from the records as they are at that moment. */
typealias DueChange = (List<Operation>, LocalDate) -> List<Operation>

/** Changes one amount to pay: type the right one, or say it was already paid. */
@Composable
fun ChangeDueSheet(
    payment: UpcomingPayment,
    operations: List<Operation>,
    onDismiss: () -> Unit,
    onSave: (DueChange) -> Unit,
) {
    val today = LocalDate.now()
    val card = payment.card
    val due = readableDate(payment.dueOn.toString())
    val emi = remember(payment) { operations.firstOrNull { it.id == payment.emiId } }
    val shown = emi?.let { emiInstallment(it.amountMinor, it.emiMonths) } ?: payment.amountMinor
    var amount by remember(payment) { mutableStateOf(amountInput(shown)) }
    var months by remember(payment) { mutableStateOf(emi?.emiMonths?.toString().orEmpty()) }
    val typed = amount.removeSuffix(".")
    val change: DueChange? =
        if (card != null && emi != null) {
            val monthly = parseAmountMinor(typed)
            val inAll = months.toIntOrNull()
            if (monthly == null || inAll == null) null else { all, on -> changeEmi(card, all, emi.id, monthly, inAll, on) }
        } else {
            parseSignedAmountMinor(typed)?.let { minor -> { all, on -> changeDue(payment, all, minor, on) } }
        }
    val result = change?.let { runCatching { it(operations, today) } }
    val save = { chosen: DueChange ->
        onSave(chosen)
        onDismiss()
    }
    EditSheet(
        title = payment.name,
        saveEnabled = !result?.getOrNull().isNullOrEmpty(),
        saveLabel = "Save",
        onDismiss = onDismiss,
        onSave = { change?.let(save) },
    ) {
        SectionHeader(
            when {
                emi != null -> "Monthly EMI"
                card != null -> "Left to pay on the bill due $due"
                else -> "Left to pay"
            },
        )
        AmountField(amount, { amount = it })
        if (emi != null) SheetField(months, { months = it }, "Months in all", KeyboardType.Number)
        result?.exceptionOrNull()?.let { SectionFooter(it.message ?: "Check the amount.", color = Apple.colors.red) }
        if (payment.amountMinor > 0 && payment.isDueNow(today)) {
            TintedButton(
                onClick = { save { all, on -> clearDue(payment, all, on) } },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (card != null) "Whole bill due $due is already paid" else "Already paid") }
        }
        payment.nextBillDue(today)?.let { next ->
            TintedButton(
                onClick = { save { all, on -> moveToNextBill(payment, all, on) } },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Move to the bill due ${readableDate(next.toString())}") }
        }
        SectionFooter(
            when {
                emi != null -> "This also changes the amount of the purchase in your spending. Bills already paid stay the same."
                card != null && !payment.isDueNow(today) -> "New spending is still added to this bill. Your account balances don't change."
                else -> "Your account balances don't change. To take the money from an account, use Pay instead."
            },
        )
    }
}
