package org.btcmap.ui

import org.btcmap.settings.Settings

private const val KEY_MANAGE_SUBMISSIONS_DATE = "manage_submissions_date"
private const val KEY_MANAGE_SUBMISSIONS_ORIGIN = "manage_submissions_origin"
private const val KEY_MANAGE_SUBMISSIONS_AREA_IDS = "manage_submissions_area_ids"
private const val KEY_MANAGE_SUBMISSIONS_STATUS = "manage_submissions_status"

/**
 * The manage-submissions filter selection, persisted so it survives leaving the
 * screen and restarting the app. A 30-day window is selected when nothing is
 * stored; malformed stored date values fall back to that default instead of
 * failing the screen.
 */
var Settings.manageSubmissionFilters: ManageSubmissionFilters
    get() = ManageSubmissionFilters(
        date = ManageSubmissionDateFilter.entries.firstOrNull {
            it.name == getString(KEY_MANAGE_SUBMISSIONS_DATE, null)
        } ?: ManageSubmissionDateFilter.ThirtyDays,
        areaIds = getString(KEY_MANAGE_SUBMISSIONS_AREA_IDS, null)
            ?.split(',')
            ?.mapNotNull { it.trim().toLongOrNull() }
            ?.toSet()
            ?: emptySet(),
        origin = getString(KEY_MANAGE_SUBMISSIONS_ORIGIN, null)?.takeIf { it.isNotBlank() },
        status = ManageSubmissionStatus.entries.firstOrNull {
            it.name == getString(KEY_MANAGE_SUBMISSIONS_STATUS, null)
        },
    )
    set(value) {
        putAll(
            mapOf(
                KEY_MANAGE_SUBMISSIONS_DATE to value.date.name,
                KEY_MANAGE_SUBMISSIONS_ORIGIN to value.origin,
                KEY_MANAGE_SUBMISSIONS_AREA_IDS to value.areaIds.sorted().joinToString(","),
                KEY_MANAGE_SUBMISSIONS_STATUS to value.status?.name,
            ),
        )
    }
