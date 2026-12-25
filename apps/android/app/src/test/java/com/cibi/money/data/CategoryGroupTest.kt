package com.cibi.money.data

import org.junit.Assert.assertEquals
import org.junit.Test

class CategoryGroupTest {
    @Test fun startingCategoriesFindTheirFamily() {
        val expected =
            mapOf(
                "Food" to CategoryGroup.FOOD,
                "Groceries" to CategoryGroup.FOOD,
                "Transport" to CategoryGroup.TRAVEL,
                "Bills" to CategoryGroup.HOME,
                "Shopping" to CategoryGroup.SHOPPING,
                "Health" to CategoryGroup.HEALTH,
                "Education" to CategoryGroup.PEOPLE,
                "Entertainment" to CategoryGroup.FUN,
                "Salary" to CategoryGroup.MONEY,
                "Other" to CategoryGroup.OTHER,
            )
        assertEquals(expected, expected.keys.associateWith(::categoryGroup))
    }

    @Test fun shortWordsMatchWhole() {
        assertEquals(CategoryGroup.TRAVEL, categoryGroup("Car"))
        assertEquals(CategoryGroup.HEALTH, categoryGroup("Skin care"))
        assertEquals(CategoryGroup.MONEY, categoryGroup("Card fees"))
        assertEquals(CategoryGroup.OTHER, categoryGroup("Teamwork"))
    }

    @Test fun caseSymbolsAndUnknownNamesAreFine() {
        assertEquals(CategoryGroup.TRAVEL, categoryGroup("  PETROL/diesel "))
        assertEquals(CategoryGroup.HOME, categoryGroup("🏠 Rent"))
        assertEquals(CategoryGroup.OTHER, categoryGroup("சாப்பாடு"))
        assertEquals(CategoryGroup.OTHER, categoryGroup(""))
    }

    @Test fun groupsAddUpToTheSameTotal() {
        val spent = listOf("a" to 500L, "b" to 300L, null to 50L, "c" to 400L)
        val names = mapOf("a" to "Rent", "b" to "Food", "c" to "Snacks")
        val groups = spendingByGroup(spent) { names[it] ?: "Money not coming back" }
        assertEquals(CategoryGroup.FOOD to 700L, groups.first())
        assertEquals(1250L, groups.sumOf { it.second })
    }
}
