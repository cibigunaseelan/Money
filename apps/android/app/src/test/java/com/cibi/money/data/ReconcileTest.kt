package com.cibi.money.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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

    /** The bill and the total owed once the card is reconciled. */
    private fun after(
        operations: List<Operation>,
        actual: CardActual,
        on: LocalDate = today,
        of: Card = card,
    ): Pair<Long, Long> {
        val all = saved(operations, actual, on, of)
        return cardBilledAmount(of, all, on) to cardOwed(of, all)
    }

    private fun saved(
        operations: List<Operation>,
        actual: CardActual,
        on: LocalDate = today,
        of: Card = card,
    ): List<Operation> {
        val plan = reconcileCard(of, operations, actual, on)
        return operations.filter { old -> plan.none { it.id == old.id } } + plan
    }

    @Test
    fun theBillAloneMovesTheTotalWithIt() {
        assertEquals(5_600L to 7_600L, after(spending, CardActual(billedMinor = 5_600)))
        assertEquals(0L to 2_000L, after(spending, CardActual(billedMinor = 0)))
    }

    @Test
    fun theTotalAloneAddsToTheNextBillOrComesOffThisOneFirst() {
        assertEquals(5_000L to 8_000L, after(spending, CardActual(owedMinor = 8_000)))
        assertEquals(4_000L to 6_000L, after(spending, CardActual(owedMinor = 6_000)))
        assertEquals(0L to 1_000L, after(spending, CardActual(owedMinor = 1_000)))
        assertEquals(0L to -500L, after(spending, CardActual(owedMinor = -500)))
    }

    @Test
    fun bothAmountsAreMatchedExactly() {
        assertEquals(4_000L to 9_000L, after(spending, CardActual(9_000, 4_000)))
        assertEquals(6_000L to 6_500L, after(spending, CardActual(6_500, 6_000)))
        assertEquals(5_000L to 5_500L, after(spending, CardActual(5_500, 5_000)))
        assertThrows(IllegalArgumentException::class.java) { reconcileCard(card, spending, CardActual(3_000, 4_000), today) }
    }

    @Test
    fun matchingAmountsSaveNothingAndCorrectionsAreNotSpending() {
        assertTrue(reconcileCard(card, spending, CardActual(7_000, 5_000), today).isEmpty())
        assertEquals(7_000L, totalSpent(spendingOperations(listOf(card), saved(spending, CardActual(9_000, 6_000)))))
    }

    @Test
    fun anOverpaidBillCanBeRaised() {
        val overpaid = spending + entry("card_payment", 6_000, "2026-12-27")
        assertEquals(300L to 2_300L, after(overpaid, CardActual(2_300, 300)))
        assertTrue(reconcileCard(card, overpaid, CardActual(billedMinor = 0), today).isEmpty())
    }

    @Test
    fun aCorrectionAfterTheBillGoesOnTheNextOne() {
        val all = saved(spending, CardActual(owedMinor = 8_000))
        val payments = upcomingPayments(listOf(card), emptyList(), all, today)
        assertEquals(listOf(5_000L, 3_000L), payments.map { it.amountMinor })
    }

    @Test
    fun theBillDayTakesTheWholeDifference() {
        val billDay = LocalDate.parse("2026-12-25")
        val bill = spending.take(1)
        assertEquals(5_500L to 5_500L, after(bill, CardActual(owedMinor = 5_500), billDay))
        assertEquals(4_500L to 4_500L, after(bill, CardActual(owedMinor = 4_500), billDay))
        assertThrows(IllegalArgumentException::class.java) { reconcileCard(card, bill, CardActual(6_000, 5_000), billDay) }
    }

    @Test
    fun aCardAddedAfterItsBillCanBeReconciled() {
        val added = card.copy(openingOwedMinor = 5_000, openedOn = "2026-12-27")
        assertEquals(4_000L to 4_000L, after(emptyList(), CardActual(billedMinor = 4_000), of = added))
    }

    @Test
    fun oldDebtCorrectedAwayIsNotCountedWhenLaterBillsArePaid() {
        val old = card.copy(openingOwedMinor = 2_000)
        val all =
            saved(emptyList(), CardActual(owedMinor = 0), of = old) +
                entry("card_purchase", 1_000, "2026-12-28") + entry("card_payment", 1_000, "2026-12-28")
        assertEquals(1_000L, totalSpent(spendingOperations(listOf(old), all.map { it.copy(createdAt = it.createdAt.takeLast(20)) })))
    }

    // Two of six parts are billed: 25 Nov and 25 Dec.
    private val emi = entry("card_purchase", 6_000, "2026-11-10", emiMonths = 6)

    @Test
    fun aCorrectedEmiChangesTheUnpaidBillAndTheRestButNotPaidBills() {
        val entries = listOf(emi, entry("card_payment", 1_000, "2026-12-01"))
        val all = saved(entries, CardActual(emis = listOf(EmiActual(emi.id, 1_100, 3))))
        assertEquals(1_100L, cardBilledAmount(card, all, today))
        assertEquals(4_400L, cardOwed(card, all))
        assertEquals(
            listOf("EMI 2 of 5", "EMI 3 of 5", "EMI 4 of 5", "EMI 5 of 5").map { it to 1_100L },
            upcomingPayments(listOf(card), emptyList(), all, today).filterNot { it.paid }.map { it.detail to it.amountMinor },
        )
    }

    @Test
    fun aCorrectedEmiLeavesABillAlreadyPaidAlone() {
        val entries = listOf(emi, entry("card_payment", 1_000, "2026-12-01"), entry("card_payment", 1_000, "2026-12-27"))
        assertEquals(0L to 4_400L, after(entries, CardActual(emis = listOf(EmiActual(emi.id, 1_100, 4)))))
        assertEquals(0L to 3_600L, after(entries, CardActual(emis = listOf(EmiActual(emi.id, 900, 4)))))
        // Closed early: nothing more to come.
        assertEquals(0L to 0L, after(entries, CardActual(emis = listOf(EmiActual(emi.id, 1_000, 0)))))
    }

    @Test
    fun anEmiAndTheTotalsCanBeCorrectedTogether() {
        val entries = listOf(emi, entry("card_payment", 1_000, "2026-12-01"))
        assertEquals(1_200L to 5_000L, after(entries, CardActual(5_000, 1_200, listOf(EmiActual(emi.id, 1_100, 3)))))
        assertTrue(reconcileCard(card, entries, CardActual(emis = listOf(EmiActual(emi.id, 1_000, 4))), today).isEmpty())
        assertThrows(IllegalArgumentException::class.java) {
            reconcileCard(card, entries, CardActual(emis = listOf(EmiActual(emi.id, 1_000, 60))), today)
        }
    }

    @Test
    fun aLoanMatchesWhatIsReallyOwed() {
        val loan = Debt("loan", "owner", "loan", "Snapmint", 10_000, "2026-12-01", "2027-01-03")
        val interest = entry("debt_interest_charge", 500, "2026-12-02").copy(cardId = null, debtId = loan.id)
        listOf(12_000L, 10_200L, 4_000L, 0L).forEach { owed ->
            val fix = requireNotNull(reconcileDebt(loan, listOf(interest), owed, today))
            assertEquals(owed, outstanding(loan, listOf(interest, fix)))
            assertEquals(0L, totalIncome(listOf(fix)) + totalSpent(listOf(fix)))
        }
        assertNull(reconcileDebt(loan, listOf(interest), 10_500, today))
    }
}
