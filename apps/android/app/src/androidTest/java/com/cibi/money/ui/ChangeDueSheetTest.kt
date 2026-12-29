package com.cibi.money.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cibi.money.data.Card
import com.cibi.money.data.Operation
import com.cibi.money.data.UpcomingPayment
import com.cibi.money.data.cardBilledAmount
import com.cibi.money.data.cardDueDate
import com.cibi.money.data.cardOwed
import com.cibi.money.data.firstStatementDate
import com.cibi.money.data.lastStatementDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class ChangeDueSheetTest {
    @get:Rule val compose = createComposeRule()
    private val today = LocalDate.now()

    // Billed yesterday, so neither the bill day nor the length of the month matters.
    private val card = Card("card", "owner", "Slice", 709_000, "2026-01-01", today.minusDays(1).dayOfMonth, 5)
    private val statement = lastStatementDate(card, today)
    private val bill =
        UpcomingPayment(card.name, cardDueDate(card, today), 709_000, "Card bill", card = card, statement = statement)
    private var saved: List<Operation>? = null

    private fun show(
        payment: UpcomingPayment,
        operations: List<Operation> = emptyList(),
    ) = compose.setContent {
        AppleTheme { ChangeDueSheet(payment, operations, onDismiss = {}, onSave = { saved = it(operations, today) }) }
    }

    private fun billedNow() = cardBilledAmount(card, requireNotNull(saved), today)

    @Test fun oneTapMarksTheBillPaid() {
        show(bill)
        compose.onNodeWithText("is already paid", substring = true).performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(0L, billedNow())
    }

    @Test fun oneTapMovesTheAmountToTheNextBill() {
        show(bill)
        compose.onNodeWithText("Move to the bill due", substring = true).performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(0L, billedNow())
        assertEquals(709_000L, cardOwed(card, requireNotNull(saved)))
    }

    @Test fun typingTheRightAmountSavesIt() {
        show(bill)
        compose.onNodeWithText("Save").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Amount in rupees").performTextReplacement("6500")
        compose.onNodeWithText("Save").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(650_000L, billedNow())
    }

    @Test fun theNextBillCannotBeMarkedPaid() {
        val next = firstStatementDate(card, statement.plusDays(1))
        show(bill.copy(statement = next, dueOn = cardDueDate(card, next)))
        compose.onNodeWithText("Left to pay on the bill due", substring = true, ignoreCase = true).assertIsDisplayed()
        compose.onNodeWithText("is already paid", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Move to the bill due", substring = true).assertDoesNotExist()
    }
}
