package com.cibi.money.data

import java.time.Instant
import java.time.LocalDate
import java.util.UUID

/** What the bank says an EMI really costs, and how many bills it still has after the latest one. */
data class EmiActual(
    val operationId: String,
    val installmentMinor: Long,
    val monthsLeft: Int,
)

/** What the bank says about a card. Whatever was not checked is null, or missing from [emis]. */
data class CardActual(
    val owedMinor: Long? = null,
    val billedMinor: Long? = null,
    val emis: List<EmiActual> = emptyList(),
)

/** A correction of what is owed on a card or loan. It moves no account and is not spending. */
fun Operation.isOwedCorrection() = kind in adjustmentKinds && (cardId != null || debtId != null)

internal val adjustmentKinds = setOf("adjustment_in", "adjustment_out")

/** Today can still add to the bill made today, so the bill and the total can't be told apart. */
fun isBillDay(
    card: Card,
    today: LocalDate,
) = lastStatementDate(card, today) == today

/**
 * The entries to save so the card matches [actual]: changed EMI purchases, then corrections.
 * A correction dated on the bill day changes that bill; a later one only changes the next.
 *
 * With only the total given, more goes on the next bill and less comes off this bill first, as
 * a refund does. With only the bill given, the total changes by the same amount.
 */
fun reconcileCard(
    card: Card,
    operations: List<Operation>,
    actual: CardActual,
    today: LocalDate,
    note: String = "",
): List<Operation> {
    val billDay = lastStatementDate(card, today)
    actual.billedMinor?.let { bill ->
        require(bill >= 0) { "The bill can't be below zero." }
        require(actual.owedMinor == null || !isBillDay(card, today)) { "Enter only one amount on the bill day." }
        require(actual.owedMinor == null || actual.owedMinor >= bill) { "The total owed can't be less than the bill." }
    }
    val corrections = sortedMapOf<LocalDate, Long>()

    fun correct(
        date: LocalDate,
        amountMinor: Long,
    ) = corrections.merge(date, amountMinor, Math::addExact)

    fun entries() =
        corrections.filterValues { it != 0L }.map { (date, amount) ->
            owedCorrection(card.ownerId, amount, date, note).copy(cardId = card.id)
        }

    // Bills already paid stay as they were; the unpaid one takes the corrected EMI amount.
    val settledUpTo =
        if (cardBilledAmount(card, operations, today) > 0) lastStatementDate(card, billDay.minusDays(1)) else billDay
    val changed =
        cardEmis(card, operations, today).mapNotNull { emi ->
            val wanted = actual.emis.firstOrNull { it.operationId == emi.operation.id } ?: return@mapNotNull null
            correctedEmi(emi, wanted)?.also {
                correct(settledUpTo, billedPart(card, emi.operation, settledUpTo) - billedPart(card, it, settledUpTo))
            }
        }
    val changedIds = changed.map { it.id }.toSet()
    val kept = operations.filter { it.id !in changedIds } + changed
    val withEmis = kept + entries()

    val billed = cardBilledAmount(card, withEmis, today)
    var billChange = 0L
    // An overpaid bill shows as zero but is less, so the change starts from what it really is.
    actual.billedMinor?.takeIf { it != billed }?.let { billChange = it - cardBilledRaw(card, withEmis, today) }
    actual.owedMinor?.let { owed ->
        val change = Math.subtractExact(owed, cardOwed(card, withEmis)) - billChange
        if (actual.billedMinor == null && change < 0) billChange = -minOf(-change, billed)
        correct(today, change - if (actual.billedMinor == null) billChange else 0)
    }
    correct(billDay, billChange)
    return changed + entries()
}

/** The purchase with the bank's monthly amount and length, or null when it already matches. */
private fun correctedEmi(
    emi: CardEmi,
    actual: EmiActual,
): Operation? {
    val purchase = emi.operation
    val months = emi.billedMonths + actual.monthsLeft
    if (months == purchase.emiMonths && actual.installmentMinor == emiInstallment(purchase.amountMinor, purchase.emiMonths)) return null
    require(actual.installmentMinor > 0) { "Enter the monthly EMI." }
    require(actual.monthsLeft >= 0 && months in 2..MAX_EMI_MONTHS) { "An EMI runs for 2 to $MAX_EMI_MONTHS months in all." }
    return purchase.copy(amountMinor = Math.multiplyExact(actual.installmentMinor, months.toLong()), emiMonths = months)
}

/** The entry that makes a loan match what is really owed on it, or null when it already does. */
fun reconcileDebt(
    debt: Debt,
    operations: List<Operation>,
    owedMinor: Long,
    today: LocalDate,
    note: String = "",
): Operation? {
    require(debt.kind != "lent" && owedMinor >= 0)
    val change = Math.subtractExact(owedMinor, outstanding(debt, operations))
    return if (change == 0L) null else owedCorrection(debt.ownerId, change, today, note).copy(debtId = debt.id)
}

/** Owing more leaves you worse off, as money out does, so it is an adjustment out. */
private fun owedCorrection(
    ownerId: String,
    changeMinor: Long,
    date: LocalDate,
    note: String,
) = Operation(
    id = UUID.randomUUID().toString(),
    ownerId = ownerId,
    kind = if (changeMinor > 0) "adjustment_out" else "adjustment_in",
    amountMinor = Math.abs(changeMinor),
    fromAccountId = null,
    toAccountId = null,
    categoryId = null,
    paymentMethod = null,
    note = note.trim().ifBlank { "Balance adjustment" },
    entryDate = date.toString(),
    createdAt = Instant.now().toString(),
)
