package com.cibi.money.data

import java.time.Instant
import java.time.LocalDate
import java.util.UUID

/** A correction of what is owed on a card or loan. It moves no account and is not spending. */
fun Operation.isOwedCorrection() = kind in adjustmentKinds && (cardId != null || debtId != null)

internal val adjustmentKinds = setOf("adjustment_in", "adjustment_out")

/** Today can still add to the bill made today, so nothing can go on the next one yet. */
fun isBillDay(
    card: Card,
    today: LocalDate,
) = lastStatementDate(card, today) == today

/** Whether this is on the bill already made, or a loan: something that may already be paid. */
fun UpcomingPayment.isDueNow(today: LocalDate) = card == null || statement == lastStatementDate(card, today)

/** The day the bill after the latest one is made. */
fun nextStatementDate(
    card: Card,
    today: LocalDate,
) = firstStatementDate(card, lastStatementDate(card, today).plusDays(1))

/** When this would be due on the next bill, or null when it can't be moved there. */
fun UpcomingPayment.nextBillDue(today: LocalDate): LocalDate? {
    if (card == null || emiId != null || amountMinor <= 0 || !isDueNow(today) || isBillDay(card, today)) return null
    return cardDueDate(card, nextStatementDate(card, today))
}

/** The entries to save so that [amountMinor] is left of [payment] in place of the amount it shows. */
fun changeDue(
    payment: UpcomingPayment,
    operations: List<Operation>,
    amountMinor: Long,
    today: LocalDate,
): List<Operation> {
    require(amountMinor >= 0) { "The amount can't be below zero." }
    val change = Math.subtractExact(amountMinor, payment.amountMinor)
    if (payment.card != null) return changeBill(payment.card, operations, requireNotNull(payment.statement), change, today)
    val debt = requireNotNull(payment.debt).takeIf { it.kind != "lent" }
    return listOfNotNull(correction(operations, today, change, debt = requireNotNull(debt)))
}

/** The entries to save when the whole bill or loan behind [payment] was already paid. */
fun clearDue(
    payment: UpcomingPayment,
    operations: List<Operation>,
    today: LocalDate,
): List<Operation> {
    val card = payment.card ?: return changeDue(payment, operations, 0, today)
    return changeBill(card, operations, requireNotNull(payment.statement), -cardBilledAmount(card, operations, today), today)
}

/** The entries to save so that [payment] is on the next bill instead; the total owed stays the same. */
fun moveToNextBill(
    payment: UpcomingPayment,
    operations: List<Operation>,
    today: LocalDate,
): List<Operation> {
    requireNotNull(payment.nextBillDue(today)) { "This can't be moved to the next bill." }
    val card = requireNotNull(payment.card)
    val off = changeBill(card, operations, lastStatementDate(card, today), -payment.amountMinor, today)
    val left = operations.filter { old -> off.none { it.id == old.id } } + off
    return off + changeBill(card, left, nextStatementDate(card, today), payment.amountMinor, today)
}

/** A correction dated on the bill day changes that bill; one made today only changes the next. */
private fun changeBill(
    card: Card,
    operations: List<Operation>,
    statement: LocalDate,
    changeMinor: Long,
    today: LocalDate,
): List<Operation> {
    if (changeMinor == 0L) return emptyList()
    val current = lastStatementDate(card, today)
    require(statement == current || statement == nextStatementDate(card, today)) { "This bill can't be changed yet." }
    require(statement == current || !isBillDay(card, today)) { "Change the next bill from tomorrow." }
    val asOf = if (statement == current) today else statement
    // An overpaid bill shows as zero but is less, so the change starts from what it really is.
    val wanted = Math.addExact(cardBilledAmount(card, operations, asOf), changeMinor)
    val change = wanted - cardBilledRaw(card, operations, asOf)
    return listOfNotNull(correction(operations, if (statement == current) current else today, change, card = card))
}

/**
 * The entries to save so an EMI costs [installmentMinor] a month for [months] months in all.
 * Bills already paid stay as they were; the unpaid one takes the new amount.
 */
fun changeEmi(
    card: Card,
    operations: List<Operation>,
    emiId: String,
    installmentMinor: Long,
    months: Int,
    today: LocalDate,
): List<Operation> {
    val emi = cardEmis(card, operations, today).first { it.operation.id == emiId }
    val purchase = emi.operation
    if (months == purchase.emiMonths && installmentMinor == emiInstallment(purchase.amountMinor, months)) return emptyList()
    require(installmentMinor > 0) { "Enter the monthly EMI." }
    require(months in 2..MAX_EMI_MONTHS) { "An EMI runs for 2 to $MAX_EMI_MONTHS months." }
    require(months >= emi.billedMonths) { "${emi.billedMonths} months are already billed." }
    val changed = purchase.copy(amountMinor = Math.multiplyExact(installmentMinor, months.toLong()), emiMonths = months)
    val billDay = lastStatementDate(card, today)
    val settledUpTo =
        if (cardBilledAmount(card, operations, today) > 0) lastStatementDate(card, billDay.minusDays(1)) else billDay
    val difference = billedPart(card, purchase, settledUpTo) - billedPart(card, changed, settledUpTo)
    return listOfNotNull(changed, correction(operations, settledUpTo, difference, card = card))
}

/**
 * One entry holds all the corrections of a card or loan on a [date], so changing an amount
 * again updates it, and changing it back removes it. Null when there is nothing to save.
 */
private fun correction(
    operations: List<Operation>,
    date: LocalDate,
    changeMinor: Long,
    card: Card? = null,
    debt: Debt? = null,
): Operation? {
    if (changeMinor == 0L) return null
    val existing =
        operations.firstOrNull {
            !it.deleted &&
                it.isOwedCorrection() &&
                it.cardId == card?.id &&
                it.debtId == debt?.id &&
                it.entryDate == date.toString()
        }
    // Owing more leaves you worse off, as money out does, so it is an adjustment out.
    val before = existing?.let { if (it.kind == "adjustment_out") it.amountMinor else -it.amountMinor } ?: 0L
    val total = Math.addExact(before, changeMinor)
    if (existing != null && total == 0L) return existing.copy(deleted = true)
    val kind = if (total > 0) "adjustment_out" else "adjustment_in"
    if (existing != null) return existing.copy(kind = kind, amountMinor = Math.abs(total))
    return Operation(
        id = UUID.randomUUID().toString(),
        ownerId = requireNotNull(card?.ownerId ?: debt?.ownerId),
        kind = kind,
        amountMinor = Math.abs(total),
        fromAccountId = null,
        toAccountId = null,
        categoryId = null,
        paymentMethod = null,
        note = "Balance adjustment",
        entryDate = date.toString(),
        createdAt = Instant.now().toString(),
        debtId = debt?.id,
        cardId = card?.id,
    )
}
