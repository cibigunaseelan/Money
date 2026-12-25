package com.cibi.money.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CategoryPickerTest {
    @get:Rule val compose = createComposeRule()
    private var chosen by mutableStateOf<String?>("Food")
    private var asked = 0

    private fun show(names: List<String>) =
        compose.setContent {
            AppleTheme { CategoryRow(names.map { Pick(it, it) }, chosen, { chosen = it }, onNew = { asked++ }) }
        }

    private val many = listOf("Food", "Fuel", "Rent", "Shopping", "Groceries", "Doctor", "Movies", "School", "Taxi", "Gym")

    @Test fun aLongListOpensAsGroupsAndPicksFromOne() {
        show(many)
        compose.onNodeWithText("Category").performClick()
        compose.onNodeWithText("Often used").assertIsDisplayed()
        compose.onNodeWithText("Taxi").assertDoesNotExist()
        compose.onNodeWithText("Travel").performScrollTo().performClick()
        compose.onNodeWithText("Taxi").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals("Taxi", chosen)
        compose.onNodeWithText("Often used").assertDoesNotExist()
    }

    @Test fun aShortListShowsEverythingAtOnce() {
        show(many.take(6))
        compose.onNodeWithText("Category").performClick()
        compose.onNodeWithText("Often used").assertDoesNotExist()
        compose.onAllNodesWithText("Doctor").onFirst().performClick()
        compose.waitForIdle()
        assertEquals("Doctor", chosen)
    }

    @Test fun newCategoryClosesTheSheet() {
        show(many)
        compose.onNodeWithText("Category").performClick()
        compose.onNodeWithText("New").performClick()
        compose.waitForIdle()
        assertEquals(1, asked)
        compose.onNodeWithText("Often used").assertDoesNotExist()
    }
}
