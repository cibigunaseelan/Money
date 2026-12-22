package com.cibi.money.ui

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cibi.money.data.Account
import com.cibi.money.data.MoneyDatabase
import com.cibi.money.data.MoneyRepository
import com.cibi.money.data.formatAmountMinor
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.storage.Storage
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val HUB_SUBTITLE = "Accounts, plans, records and settings."

@RunWith(AndroidJUnit4::class)
class MotionTest {
    @get:Rule val compose = createComposeRule()

    private fun showHome() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val database = Room.inMemoryDatabaseBuilder(context, MoneyDatabase::class.java).build()
        runBlocking { database.money().save(Account("bank", "owner", "Bank", "bank", 10_000, "2026-12-02")) }
        val client =
            createSupabaseClient("https://example.supabase.co", "test") {
                install(Auth)
                install(Postgrest)
                install(Storage)
            }
        val repository = MoneyRepository(context, database, client)
        compose.setContent { AppleTheme { PhaseOneHome("owner", repository, false, null, false, {}, {}, {}) } }
        compose.onNodeWithText("More").performClick()
        compose.onNodeWithText(HUB_SUBTITLE).assertIsDisplayed()
    }

    @Test fun morePagePushesInAndPopsBack() {
        showHome()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Accounts").performClick()
        compose.mainClock.advanceTimeBy(100)
        // Part way through, the list is still leaving under the arriving page.
        compose.onNodeWithText(HUB_SUBTITLE).assertExists()
        compose.onNodeWithContentDescription("Back").assertExists()
        compose.mainClock.autoAdvance = true
        compose.onNodeWithText(HUB_SUBTITLE).assertDoesNotExist()

        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText(HUB_SUBTITLE).assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").assertDoesNotExist()
    }

    @Test fun goingBackBeforeThePageArrivesReturnsToTheList() {
        showHome()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Accounts").performClick()
        compose.mainClock.advanceTimeBy(80)
        compose.onNodeWithContentDescription("Back").performClick()
        compose.mainClock.autoAdvance = true
        compose.onNodeWithText(HUB_SUBTITLE).assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").assertDoesNotExist()
    }

    @Test fun amountIsReadOnceWithItsFinalValue() {
        var amount by mutableStateOf(10_000L)
        compose.setContent { AppleTheme { AnimatedAmount(amount, Unit, MaterialTheme.typography.bodyLarge) } }
        compose.mainClock.autoAdvance = false
        amount = 7_500L
        compose.mainClock.advanceTimeBy(100)
        compose.onNodeWithText(formatAmountMinor(7_500L)).assertExists()
        compose.onNodeWithText(formatAmountMinor(10_000L)).assertDoesNotExist()
    }
}

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class ReducedMotionTest {
    private val animationsOff =
        object : MotionDurationScale {
            override val scaleFactor = 0f
        }

    @get:Rule val compose = createComposeRule(effectContext = animationsOff)

    @Test fun hiddenRowsAppearAtOnce() {
        var open by mutableStateOf(false)
        compose.setContent { AppleTheme { Reveal(open) { NoteRow("Details") } } }
        compose.mainClock.autoAdvance = false
        open = true
        repeat(3) { compose.mainClock.advanceTimeByFrame() }
        compose.onNodeWithText("Details").assertIsDisplayed()
        open = false
        repeat(3) { compose.mainClock.advanceTimeByFrame() }
        compose.onNodeWithText("Details").assertDoesNotExist()
    }
}
