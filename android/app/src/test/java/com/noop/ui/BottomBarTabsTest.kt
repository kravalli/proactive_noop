package com.noop.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BottomBarTabsTest {
    @Test
    fun primaryTabsMatchTheInitialReleaseOrder() {
        assertEquals(
            listOf(Destination.Today, Destination.HealthHome, Destination.Workouts, Destination.Trends),
            primaryTabs.map { it.dest },
        )
        assertTrue(primaryTabs.all { it.labelRes != 0 })
    }
}
