package org.btcmap.ui

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals

/** The manage-submissions filters' stored state. */
class ManageSubmissionsFilterSettingsTest {

    @Test
    fun defaultsToThirtyDaysWithOtherFiltersOff() {
        val settings = testSettings(testDatabase())

        assertEquals(
            ManageSubmissionFilters(date = ManageSubmissionDateFilter.ThirtyDays),
            settings.manageSubmissionFilters,
        )
        assertEquals(ManageSubmissionDateFilter.ThirtyDays, ManageSubmissionFilters().date)
        assertEquals(null, ManageSubmissionFilters().origin)
        assertEquals(emptySet(), ManageSubmissionFilters().areaIds)
        assertEquals(null, ManageSubmissionFilters().status)
        assertEquals(null, settings.manageSubmissionFilters.status)
    }

    @Test
    fun persistsAllFiltersAcrossSettingsInstances() = runBlocking {
        val db = testDatabase()
        val settings = testSettings(db)
        val filters = ManageSubmissionFilters(
            date = ManageSubmissionDateFilter.ThirtyDays,
            areaIds = setOf(3L, 1L),
            origin = "square",
            status = ManageSubmissionStatus.PendingRevocation,
        )

        settings.manageSubmissionFilters = filters

        // The write is asynchronous, so wait for it to reach the database before
        // loading a second Settings over the same file.
        withTimeout(2_000) {
            while (db.preference.select("manage_submissions_date") != "ThirtyDays") delay(10)
        }
        val reloaded = testSettings(db)

        assertEquals(filters, reloaded.manageSubmissionFilters)
    }

    @Test
    fun clearsTheOriginWhenOff() = runBlocking {
        val db = testDatabase()
        val settings = testSettings(db)
        settings.manageSubmissionFilters = ManageSubmissionFilters(
            date = ManageSubmissionDateFilter.SevenDays,
            origin = "user",
            status = ManageSubmissionStatus.Open,
        )

        settings.manageSubmissionFilters = ManageSubmissionFilters(
            date = ManageSubmissionDateFilter.OneDay,
        )

        withTimeout(2_000) {
            while (
                db.preference.select("manage_submissions_date") != "OneDay" ||
                db.preference.select("manage_submissions_origin") != null ||
                db.preference.select("manage_submissions_status") != null
            ) {
                delay(10)
            }
        }
        val reloaded = testSettings(db)

        assertEquals(ManageSubmissionFilters(date = ManageSubmissionDateFilter.OneDay), reloaded.manageSubmissionFilters)
    }
}
