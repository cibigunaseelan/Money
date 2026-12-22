package com.cibi.money.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The gestures that commit something: they must not fire early, and must fire once. */
@RunWith(AndroidJUnit4::class)
class FluidTest {
    @get:Rule val compose = createComposeRule()
    private var done by mutableIntStateOf(0)

    private fun showHold() = compose.setContent { AppleTheme { HoldToDelete({ done++ }) } }

    private fun showSlide() =
        compose.setContent { AppleTheme { Column(Modifier.padding(24.dp)) { SlideToConfirm("Slide to pay", "Paid", { done++ }) } } }

    @Test fun aTapDoesNotDelete() {
        showHold()
        compose.onNodeWithText("Hold to delete").performTouchInput { click() }
        compose.waitForIdle()
        assertEquals(0, done)
    }

    @Test fun holdingDeletesOnce() {
        showHold()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Hold to delete").performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(700)
        assertEquals(0, done)
        compose.mainClock.advanceTimeBy(400)
        assertEquals(1, done)
        compose.mainClock.autoAdvance = true
        compose.onNodeWithText("Hold to delete").performTouchInput { up() }
        compose.waitForIdle()
        assertEquals(1, done)
    }

    @Test fun aScreenReaderDeletesInOneStep() {
        showHold()
        compose.onNodeWithText("Hold to delete").performSemanticsAction(SemanticsActions.OnClick)
        compose.runOnIdle { assertEquals(1, done) }
    }

    @Test fun aShortSlideGoesBack() {
        showSlide()
        compose.onNodeWithText("Slide to pay").performTouchInput {
            swipe(centerLeft.copy(x = 28.dp.toPx()), centerLeft.copy(x = width * 0.4f), durationMillis = 800)
        }
        compose.runOnIdle { assertEquals(0, done) }
    }

    @Test fun aFullSlideConfirmsOnce() {
        showSlide()
        compose.onNodeWithText("Slide to pay").performTouchInput {
            swipe(centerLeft.copy(x = 28.dp.toPx()), centerRight.copy(x = width - 10f), durationMillis = 400)
        }
        compose.runOnIdle { assertEquals(1, done) }
        compose.onNodeWithText("Paid").assertIsDisplayed()
    }

    @Test fun aClosedSheetLeavesAndOpensFresh() {
        var open by mutableStateOf(true)
        compose.setContent { AppleTheme { WhileOpen(open) { AppSheet({ open = false }) { Text("Inside") } } } }
        compose.onNodeWithText("Inside").assertIsDisplayed()
        open = false
        compose.waitForIdle()
        compose.onNodeWithText("Inside").assertDoesNotExist()
        open = true
        compose.waitForIdle()
        compose.onNodeWithText("Inside").assertIsDisplayed()
    }
}
