package com.cibi.money.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ReconcileTest {
    // Billed on the 25th: the last bill was 25 Dec, the one before 25 Nov.
    private val today = LocalDate.parse("2026-12-28")
    private val card = Card("card", "owner", "Card", 0, "2026-10-01", 25, 5)

    private fun entry(
        kind: String,
        amount: Long,
        date: String,
        emiMonths: Int = 0,
    ) = Operation(
        "$kind-$date",
        "owner",
        kind,
        amount,
        null,
        null,
        null,
        null,
        "",
        date,
        "${date}T00:00:00Z",
        cardId = card.id,
        emiMonths = emiMonths,
    )

    private val spending = listOf(entry("card_purchase", 5_000, "2026-12-10"), entry("card_purchase", 2_000, "2026-12-26"))

    /** The entries once [changes] are saved. */
    private fun List<Operation>.with(changes: List<Operation>) = filter { old -> changes.none { it.id == old.id } } + changes

    private fun due(
        operations: List<Operation>,
        dueOn: String,
        detail: String = "Card bill",
        of: Card = card,
        on: LocalDate = today,
    ): UpcomingPayment {
        val rows = upcomingPayments(listOf(of), emptyList(), operations, on).filterNot { it.paid }
        return (rows + billsWithoutSpending(of, rows, on)).first { it.dueOn.toString() == dueOn && it.detail == detail }
    }

    private fun unpaid(
        operations: List<Operation>,
        of: Card = card,
    ) = upcomingPayments(listOf(of), emptyList(), operations, today)
        .filterNot { it.paid }
        .map { Triple(it.dueOn.toString(), it.detail, it.amountMinor) }

    @Test
    fun eachBillIsChangedByItself() {
        val now = spending.with(changeDue(due(spending, "2027-01-05"), spending, 5_600, today))
        assertEquals(listOf(5_600L, 2_000L), unpaid(now).map { it.third })
        val next = spending.with(changeDue(due(spending, "2027-02-05"), spending, 1_500, today))
        assertEquals(listOf(5_000L, 1_500L), unpaid(next).map { it.third })
        assertTrue(changeDue(due(spending, "2027-01-05"), spending, 5_000, today).isEmpty())
        assertEquals(7_000L, totalSpent(spendingOperations(listOf(card), now)))
    }

    @Test
    fun aBillAlreadyPaidLeavesOnlyTheNextOne() {
        val all = spending.with(clearDue(due(spending, "2027-01-05"), spending, today))
        assertEquals(listOf(Triple("2027-02-05", "Card bill", 2_000L)), unpaid(all))
        assertEquals(2_000L, cardOwed(card, all))
    }

    @Test
    fun clearingABillThatACorrectionReopenedRemovesTheCorrection() {
        // Paid in full, then raised by mistake with an amount that was for the next bill.
        val emi = entry("card_purchase", 173_976, "2026-11-26", emiMonths = 2)
        val paid = spending + emi + entry("card_payment", 91_988, "2026-12-28")
        val mistake = paid.with(changeDue(due(paid, "2027-01-05"), paid, 709_000, today))
        assertEquals(709_000L, cardBilledAmount(card, mistake, today))

        val fix = clearDue(due(mistake, "2027-01-05", "Other card spending"), mistake, today)
        assertEquals(listOf(true), fix.map { it.deleted })
        val expected = listOf(Triple("2027-02-05", "EMI 2 of 2", 86_988L), Triple("2027-02-05", "Other card spending", 2_000L))
        assertEquals(expected, unpaid(mistake.with(fix)))
    }

    @Test
    fun movingABillPutsItOnTheNextOneAndKeepsTheTotal() {
        val bill = due(spending, "2027-01-05")
        assertEquals("2027-02-05", bill.nextBillDue(today).toString())
        val all = spending.with(moveToNextBill(bill, spending, today))
        assertEquals(listOf(Triple("2027-02-05", "Card bill", 7_000L)), unpaid(all))
        assertEquals(cardOwed(card, spending), cardOwed(card, all))
        assertEquals(7_000L, totalSpent(spendingOperations(listOf(card), all)))
    }

    @Test
    fun movingAMistakenCorrectionTakesItOffTheOldBill() {
        // The bill is paid, then a correction reopens it and another empties the next bill.
        val paid = spending + entry("card_payment", 5_000, "2026-12-28")
        val mistake = paid + entry("adjustment_out", 7_090, "2026-12-25") + entry("adjustment_in", 2_000, "2026-12-28")
        val moved = moveToNextBill(due(mistake, "2027-01-05"), mistake, today)
        assertEquals(listOf(true, false), moved.map { it.deleted })
        assertEquals(listOf(Triple("2027-02-05", "Card bill", 7_090L)), unpaid(mistake.with(moved)))
    }

    @Test
    fun onlySpendingOnTheCurrentBillCanBeMoved() {
        val entries = spending + entry("card_purchase", 6_000, "2026-11-10", emiMonths = 6)
        assertEquals(null, due(entries, "2027-01-05", "EMI 2 of 6").nextBillDue(today))
        assertEquals(null, due(spending, "2027-02-05").nextBillDue(today))
        val billDay = LocalDate.parse("2026-12-25")
        assertEquals(null, due(spending.take(1), "2027-01-05", on = billDay).nextBillDue(billDay))
    }

    @Test
    fun changingAnAmountAgainUpdatesTheSameCorrection() {
        val once = spending.with(changeDue(due(spending, "2027-02-05"), spending, 1_500, today))
        val again = changeDue(due(once, "2027-02-05"), once, 2_300, today)
        assertEquals(listOf("adjustment_out" to 300L), again.map { it.kind to it.amountMinor })
        assertEquals(3, once.with(again).size)
    }

    @Test
    fun anOverpaidBillCanBeRaised() {
        val overpaid = spending + entry("card_payment", 6_000, "2026-12-27")
        val all = overpaid.with(changeDue(due(overpaid, "2027-01-05"), overpaid, 300, today))
        assertEquals(300L, cardBilledAmount(card, all, today))
    }

    @Test
    fun onTheBillDayOnlyThatBillCanBeChanged() {
        val billDay = LocalDate.parse("2026-12-25")
        val bill = spending.take(1)
        val all = bill.with(changeDue(due(bill, "2027-01-05", on = billDay), bill, 5_500, billDay))
        assertEquals(5_500L, cardBilledAmount(card, all, billDay))
        assertTrue(billsWithoutSpending(card, emptyList(), billDay).none { it.dueOn.toString() == "2027-02-05" })
    }

    @Test
    fun aCardAddedAfterItsBillCanBeChanged() {
        val added = card.copy(openingOwedMinor = 5_000, openedOn = "2026-12-27")
        val all = changeDue(due(emptyList(), "2027-01-05", of = added), emptyList(), 4_000, today)
        assertEquals(4_000L to 4_000L, cardBilledAmount(added, all, today) to cardOwed(added, all))
    }

    @Test
    fun oldDebtCorrectedAwayIsNotCountedWhenLaterBillsArePaid() {
        val old = card.copy(openingOwedMinor = 2_000)
        val all =
            clearDue(due(emptyList(), "2027-01-05", of = old), emptyList(), today) +
                entry("card_purchase", 1_000, "2026-12-28") + entry("card_payment", 1_000, "2026-12-28")
        assertEquals(1_000L, totalSpent(spendingOperations(listOf(old), all)))
    }

    // Two of six parts are billed: 25 Nov and 25 Dec.
    private val emi = entry("card_purchase", 6_000, "2026-11-10", emiMonths = 6)

    @Test
    fun aChangedEmiChangesTheUnpaidBillAndTheRestButNotPaidBills() {
        val entries = listOf(emi, entry("card_payment", 1_000, "2026-12-01"))
        assertEquals(emi.id, due(entries, "2027-01-05", "EMI 2 of 6").emiId)
        val all = entries.with(changeEmi(card, entries, emi.id, 1_100, 5, today))
        assertEquals(1_100L to 4_400L, cardBilledAmount(card, all, today) to cardOwed(card, all))
        assertEquals(
            listOf("EMI 2 of 5", "EMI 3 of 5", "EMI 4 of 5", "EMI 5 of 5").map { it to 1_100L },
            unpaid(all).map { it.second to it.third },
        )
    }

    @Test
    fun aChangedEmiLeavesABillAlreadyPaidAlone() {
        val entries = listOf(emi, entry("card_payment", 1_000, "2026-12-01"), entry("card_payment", 1_000, "2026-12-27"))
        listOf(Triple(1_100L, 6, 4_400L), Triple(900L, 6, 3_600L), Triple(1_000L, 2, 0L)).forEach { (monthly, months, owed) ->
            val all = entries.with(changeEmi(card, entries, emi.id, monthly, months, today))
            assertEquals(0L to owed, cardBilledAmount(card, all, today) to cardOwed(card, all))
        }
        assertTrue(changeEmi(card, entries, emi.id, 1_000, 6, today).isEmpty())
        listOf(1, 61).forEach { months ->
            assertThrows(IllegalArgumentException::class.java) { changeEmi(card, entries, emi.id, 1_000, months, today) }
        }
    }

    @Test
    fun aLoanMatchesWhatIsReallyOwed() {
        val loan = Debt("loan", "owner", "loan", "Snapmint", 10_000, "2026-12-01", "2027-01-03")
        val interest = listOf(entry("debt_interest_charge", 500, "2026-12-02").copy(cardId = null, debtId = loan.id))
        val payment = upcomingPayments(emptyList(), listOf(loan), interest, today).single()
        listOf(12_000L, 10_200L, 4_000L, 0L).forEach { owed ->
            val fix = changeDue(payment, interest, owed, today)
            assertEquals(owed, outstanding(loan, interest + fix))
            assertEquals(0L, totalIncome(fix) + totalSpent(fix))
        }
        assertEquals(0L, outstanding(loan, interest + clearDue(payment, interest, today)))
        assertTrue(changeDue(payment, interest, 10_500, today).isEmpty())
    }
}
