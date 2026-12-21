package com.condohub.android.features.concierge

import org.junit.Assert.assertEquals
import org.junit.Test

class ConciergeCategoryTest {
    @Test fun generalListsAllServicesAndSpecificCategoriesNarrowTheList() {
        assertEquals(ConciergeService.entries, ConciergeCategory.GENERAL.services())
        assertEquals(listOf(ConciergeService.REPORT), ConciergeCategory.MAINTENANCE.services())
        assertEquals(listOf(ConciergeService.CALL, ConciergeService.REPORT), ConciergeCategory.EMERGENCY.services())
        assertEquals(listOf(ConciergeService.CALL, ConciergeService.MESSAGE), ConciergeCategory.INFORMATION.services())
    }
}
