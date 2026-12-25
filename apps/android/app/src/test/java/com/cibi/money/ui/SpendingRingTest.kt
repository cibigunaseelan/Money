package com.cibi.money.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class SpendingRingTest {
    @Test fun aTapFindsTheSliceDrawnThere() {
        val shares = listOf(0.5f, 0.25f, 0.25f)
        assertEquals(listOf(0, 0, 1, 2, 2), listOf(0f, 179f, 181f, 271f, 359.9f).map { sliceAt(it, shares) })
    }

    @Test fun roundingNeverMissesTheRing() = assertEquals(2, sliceAt(359.99f, listOf(0.333f, 0.333f, 0.333f)))
}
