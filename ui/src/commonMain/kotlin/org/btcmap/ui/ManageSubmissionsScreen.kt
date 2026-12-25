package org.btcmap.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.serialization.json.JsonPrimitive
import org.btcmap.api.Api
import org.btcmap.api.PlaceSubmission
import org.btcmap.api.getPlaceSubmissions
import org.btcmap.db.table.area.AreaGeometry
import org.btcmap.util.rethrowIfCancellation

/** Test tag prefix for a row's edit action, keyed by the submission id. */
const val MANAGE_SUBMISSIONS_EDIT_TAG_PREFIX = "manage-submissions-edit-"

/** Old name kept for source compatibility with the previous expand action. */
const val MANAGE_SUBMISSIONS_EXPAND_TAG_PREFIX = MANAGE_SUBMISSIONS_EDIT_TAG_PREFIX

/** Test tag prefix for a row's ticket action, keyed by the submission id. */
const val MANAGE_SUBMISSIONS_TICKET_TAG_PREFIX = "manage-submissions-ticket-"

/** Test tag prefix for a whole card, keyed by the submission id. */
const val MANAGE_SUBMISSIONS_CARD_TAG_PREFIX = "manage-submissions-card-"

/** Test tag for the single filter action in the top action bar. */
const val MANAGE_SUBMISSIONS_FILTER_TAG = "manage-submissions-filter"

/** Test tag for the area picker's search field. */
const val MANAGE_SUBMISSIONS_AREA_SEARCH_TAG = "manage-submissions-area-search"

/** Test tag for the area filter's add button. */
const val MANAGE_SUBMISSIONS_AREA_ADD_TAG = "manage-submissions-area-add"

/** Test tag prefix for a selected area chip, keyed by the area id. */
const val MANAGE_SUBMISSIONS_AREA_CHIP_TAG_PREFIX = "manage-submissions-area-chip-"

/** Test tag prefix for an area picker option, keyed by the area id. */
const val MANAGE_SUBMISSIONS_AREA_OPTION_TAG_PREFIX = "manage-submissions-area-option-"

/** Test tag prefix for a date filter option, keyed by the option name. */
const val MANAGE_SUBMISSIONS_DATE_OPTION_TAG_PREFIX = "manage-submissions-date-option-"

/** Test tag prefix for an origin filter option, keyed by the origin name. */
const val MANAGE_SUBMISSIONS_ORIGIN_OPTION_TAG_PREFIX = "manage-submissions-origin-option-"

/** Test tag prefix for a status filter option, keyed by the option name. */
const val MANAGE_SUBMISSIONS_STATUS_OPTION_TAG_PREFIX = "manage-submissions-status-option-"

/** The origins offered by the origin filter. */
val MANAGE_SUBMISSION_ORIGINS = listOf("user", "square", "btcmap-website")

/**
 * The window width at or above which the list splits off a map pane, matching
 * the my-events and my-submissions screens.
 */
private val MANAGE_SUBMISSIONS_WIDE_LAYOUT_WIDTH = 840.dp

/** The width of the card rail beside the map on a wide window. */
private val MANAGE_SUBMISSIONS_LIST_PANE_WIDTH = 400.dp

/** The banner's width-to-height ratio, proportional on a tablet-sized card. */
private const val MANAGE_SUBMISSION_CARD_MAP_ASPECT = 2.5f

/** The date filter's options; [days] is the lookback window, or null when off. */
enum class ManageSubmissionDateFilter(val days: Int?) {
    Off(null),
    OneDay(1),
    SevenDays(7),
    ThirtyDays(30),
}

/** One area the area filter can narrow the list to, with its parsed geometry. */
data class ManageSubmissionAreaUi(
    val id: Long,
    val name: String,
    val geometry: AreaGeometry,
)

/** The manage-submissions filter selections; a 30-day window by default. */
data class ManageSubmissionFilters(
    val date: ManageSubmissionDateFilter = ManageSubmissionDateFilter.ThirtyDays,
    /** Empty means off; otherwise submissions must fall inside any selected area. */
    val areaIds: Set<Long> = emptySet(),
    /** Null means off; otherwise only this origin is shown. */
    val origin: String? = null,
    /** Null means off; otherwise only submissions with this status are shown. */
    val status: ManageSubmissionStatus? = null,
)

/**
 * The hoisted state shared by the top-bar filter actions and the list.
 * [onFiltersChange] is called whenever a filter changes, so the host can
 * persist the selection.
 */
class ManageSubmissionsFilterState(
    initial: ManageSubmissionFilters = ManageSubmissionFilters(),
    private val onFiltersChange: (ManageSubmissionFilters) -> Unit = {},
) {
    private var currentFilters by mutableStateOf(initial)

    var filters: ManageSubmissionFilters
        get() = currentFilters
        set(value) {
            if (currentFilters == value) return
            currentFilters = value
            onFiltersChange(value)
        }

    var areas by mutableStateOf<List<ManageSubmissionAreaUi>>(emptyList())
}

/**
 * Loads the selectable areas for the area filter and remembers the filter
 * state, starting from [initial] and reporting each change to [onFiltersChange].
 */
@Composable
fun rememberManageSubmissionsFilterState(
    initial: ManageSubmissionFilters = ManageSubmissionFilters(),
    onFiltersChange: (ManageSubmissionFilters) -> Unit = {},
    loadAreas: suspend () -> List<ManageSubmissionAreaUi> = { emptyList() },
): ManageSubmissionsFilterState {
    val state = remember { ManageSubmissionsFilterState(initial, onFiltersChange) }
    LaunchedEffect(Unit) {
        try {
            state.areas = loadAreas().sortedBy { it.name.lowercase() }
        } catch (t: Throwable) {
            t.rethrowIfCancellation()
        }
    }
    return state
}

/** A place submission's review state on the moderation screen. */
enum class ManageSubmissionStatus {
    Open,
    Closed,
    PendingRevocation,
    Revoked;

    companion object {
        /**
         * Derives the state from the submission's fields: a revoked import row
         * with no review ticket is simply revoked, a revocation not yet
         * processed wins over a closed row, and anything closed, deleted or
         * revoked is no longer open.
         */
        fun fromSubmission(
            closedAt: String? = null,
            revoked: Boolean = false,
            revocationProcessed: Boolean = false,
            deletedAt: String? = null,
            ticketUrl: String? = null,
        ): ManageSubmissionStatus = when {
            revoked && ticketUrl == null -> Revoked
            revoked && !revocationProcessed -> PendingRevocation
            closedAt != null || deletedAt != null || revoked -> Closed
            else -> Open
        }
    }
}

/** One place submission on the moderation screen. */
data class ManageSubmissionUi(
    val id: Long,
    /** The source origin, e.g. `user` or `square`. */
    val origin: String,
    val name: String,
    /** The API's OSM-style category token, e.g. `cafe`. */
    val category: String,
    val lat: Double,
    val lon: Double,
    /** The RFC 3339 timestamp the submission was created at, formatted by the host. */
    val createdAt: String,
    /** The review issue's URL, or null while no ticket has been created. */
    val ticketUrl: String? = null,
    val status: ManageSubmissionStatus = ManageSubmissionStatus.Open,
    val externalId: String = "",
    val extraFields: Map<String, String> = emptyMap(),
    val updatedAt: String? = null,
    val closedAt: String? = null,
    val submittedBy: Long? = null,
    val revocationProcessed: Boolean = false,
    val osmId: String? = null,
)

/** Maps an API submission into the moderation screen's display model. */
fun PlaceSubmission.toManageSubmissionUi(): ManageSubmissionUi = ManageSubmissionUi(
    id = id,
    origin = origin,
    name = name,
    category = category,
    lat = lat,
    lon = lon,
    createdAt = createdAt,
    ticketUrl = ticketUrl,
    status = ManageSubmissionStatus.fromSubmission(
        closedAt = closedAt,
        revoked = revoked,
        revocationProcessed = revocationProcessed,
        deletedAt = deletedAt,
        ticketUrl = ticketUrl,
    ),
    externalId = externalId,
    extraFields = extraFields.mapValues { (_, value) ->
        (value as? JsonPrimitive)?.content ?: value.toString()
    },
    updatedAt = updatedAt,
    closedAt = closedAt,
    submittedBy = submittedBy,
    revocationProcessed = revocationProcessed,
    osmId = osmId,
)

/** The server-side revoked filter for a status option, when one applies. */
internal fun ManageSubmissionStatus?.apiRevokedFilter(): Boolean? = when (this) {
    ManageSubmissionStatus.Open -> false
    ManageSubmissionStatus.PendingRevocation, ManageSubmissionStatus.Revoked -> true
    ManageSubmissionStatus.Closed, null -> null
}

/**
 * Loads the manage-submissions list for [filters]: source, date, area and the
 * statuses the API can narrow by revoked state go to the server, then the
 * remaining status distinction is applied to the returned rows.
 */
suspend fun Api.loadManageSubmissions(
    filters: ManageSubmissionFilters,
): List<ManageSubmissionUi> = getPlaceSubmissions(
    source = filters.origin,
    days = filters.date.days,
    areaIds = filters.areaIds,
    revoked = filters.status.apiRevokedFilter(),
).asSequence()
    .filter { it.deletedAt == null }
    .map { it.toManageSubmissionUi() }
    .filter { filters.status == null || it.status == filters.status }
    .toList()

/** The manage-submissions screen's strings, so the screen stays resource-free. */
data class ManageSubmissionsLabels(
    val empty: String,
    val failed: String,
    val retry: String,
    /** Formats a submission's creation timestamp for display. */
    val date: (String) -> String,
    /** The action that opens a submission's review ticket. */
    val viewTicket: String,
    /** The action that opens a submission's details screen. */
    val edit: String,
    val filterTitle: String,
    val filterDate: String,
    val filterArea: String,
    val filterOrigin: String,
    val filterStatus: String,
    val filterOff: String,
    val filterOneDay: String,
    val filterSevenDays: String,
    val filterThirtyDays: String,
    val filterClear: String,
    val filterDone: String,
    val areaSearch: String,
    val areaNoMatches: String,
    val add: String,
    /** The accessible label for removing a selected area chip. */
    val removeArea: (String) -> String,
    val earth: String,
    val statusOpen: String,
    val statusClosed: String,
    val statusPendingRevocation: String,
    val statusRevoked: String,
    val editOsmId: String = "Edit OSM ID",
    val viewOnOsm: String = "View on OSM",
    val save: String = "Save",
    val cancel: String = "Cancel",
    val errorTitle: String = "Error",
    val ok: String = "OK",
    val commentsTitle: String = "Comments",
    val commentsEmpty: String = "No comments yet",
    val commentsFailed: String = "Couldn't load the comments",
    val commentFieldLabel: String = "Comment",
    val commentPlaceholder: String = "Anything that helps reviewers understand the situation…",
    val commentAdd: String = "Add comment",
    val commentEdit: String = "Edit comment",
    val commentSave: String = "Save",
    val commentCancel: String = "Cancel",
    val commentDelete: String = "Delete",
    val commentDeleteTitle: String = "Delete this comment?",
    val commentDeleteMessage: String = "The comment will be hidden from everyone.",
    val commentDeleteFailed: String = "Couldn't delete the comment",
)

/**
 * The "manage submissions" screen: every open, non-revoked place submission
 * across all origins, newest updated first, each a card with its category,
 * source, date and an optional review-ticket link. It is reached from the
 * admin settings panel.
 *
 * The host renders three independent filters in its top action bar — a date
 * lookback (1, 7 or 30 days), any number of areas, and one origin, all off by
 * default — through [ManageSubmissionsFilterActions], sharing
 * [ManageSubmissionsFilterState] with this screen. [load] receives the active
 * filters so the host can ask the API for just the matching submissions, and
 * the returned list feeds both the cards and the map.
 *
 * Below [MANAGE_SUBMISSIONS_WIDE_LAYOUT_WIDTH] the cards sit in one column,
 * each with a map banner, and tapping a card opens its details; above it the
 * screen splits into a card rail beside [overviewMap], which plots the
 * submissions on one map and follows the card selection. The rail drops the
 * banners then, since the pane already shows where the places are. Picking a
 * card leaves only that submission's pin on the map, and a click on the map
 * drops the selection and restores the opening view.
 *
 * The list is loaded through [load], so the host owns the API call and the
 * screen stays testable. [map] renders the per-submission banner and
 * [overviewMap] the wide layout's map pane; the host supplies both so a test
 * can render the list without a GPU. The screen carries no title of its own:
 * the host shows "Manage submissions" in its own bar, and its back affordance
 * leaves this screen.
 */
@Composable
fun ManageSubmissionsScreen(
    labels: ManageSubmissionsLabels,
    load: suspend (ManageSubmissionFilters) -> List<ManageSubmissionUi>,
    modifier: Modifier = Modifier,
    filterState: ManageSubmissionsFilterState? = null,
    map: @Composable (submission: ManageSubmissionUi, modifier: Modifier) -> Unit = { _, _ -> },
    overviewMap: @Composable (
        submissions: List<ManageSubmissionUi>,
        fitSubmissions: List<ManageSubmissionUi>,
        selectedId: Long?,
        onSelect: (Long) -> Unit,
        onDeselect: () -> Unit,
        modifier: Modifier,
    ) -> Unit = { _, _, _, _, _, _ -> },
    onOpenSubmission: (ManageSubmissionUi) -> Unit = {},
) {
    val state = filterState ?: rememberManageSubmissionsFilterState()
    var loaded by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var reloadKey by remember { mutableStateOf(0) }
    var submissions by remember { mutableStateOf<List<ManageSubmissionUi>>(emptyList()) }
    var selectedId by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(reloadKey, state.filters) {
        failed = false
        loaded = false
        selectedId = null
        try {
            submissions = load(state.filters)
        } catch (t: Throwable) {
            t.rethrowIfCancellation()
            failed = true
        } finally {
            loaded = true
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        when {
            !loaded -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }

            failed -> ManageSubmissionsStateMessage(
                icon = "error",
                text = labels.failed,
                modifier = Modifier.fillMaxSize(),
                action = {
                    TextButton(onClick = { reloadKey++ }) { Text(labels.retry) }
                },
            )

            else -> BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    // Remembered outside the branches, so dragging a window across
                    // the breakpoint keeps the list's scroll position.
                    val listState = rememberLazyListState()
                    val selected = submissions.firstOrNull { it.id == selectedId }
                    val paneSubmissions = selected?.let { listOf(it) } ?: submissions

                    LaunchedEffect(selected?.id) {
                        val id = selected?.id ?: return@LaunchedEffect
                        val index = submissions.indexOfFirst { it.id == id }
                        if (index < 0) return@LaunchedEffect
                        if (listState.layoutInfo.visibleItemsInfo.none { it.index == index }) {
                            listState.animateScrollToItem(index)
                        }
                    }

                    if (maxWidth >= MANAGE_SUBMISSIONS_WIDE_LAYOUT_WIDTH) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            Column(
                                modifier = Modifier
                                    .width(MANAGE_SUBMISSIONS_LIST_PANE_WIDTH)
                                    .fillMaxHeight(),
                            ) {
                                if (submissions.isEmpty()) {
                                    ManageSubmissionsStateMessage(
                                        icon = "storefront",
                                        text = labels.empty,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    ManageSubmissionsList(
                                        submissions = submissions,
                                        labels = labels,
                                        listState = listState,
                                        showMaps = false,
                                        selectedId = selected?.id,
                                        onSelect = { selectedId = it },
                                        map = map,
                                        onOpenSubmission = onOpenSubmission,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                            VerticalDivider(modifier = Modifier.fillMaxHeight())
                            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                overviewMap(
                                    paneSubmissions,
                                    submissions,
                                    selected?.id,
                                    { selectedId = it },
                                    { selectedId = null },
                                    Modifier.fillMaxSize(),
                                )
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .widthIn(max = CONTENT_MAX_WIDTH)
                                .fillMaxWidth()
                                .fillMaxHeight(),
                        ) {
                            if (submissions.isEmpty()) {
                                ManageSubmissionsStateMessage(
                                    icon = "storefront",
                                    text = labels.empty,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                ManageSubmissionsList(
                                    submissions = submissions,
                                    labels = labels,
                                    listState = listState,
                                    showMaps = true,
                                    selectedId = null,
                                    onSelect = null,
                                    map = map,
                                    onOpenSubmission = onOpenSubmission,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

@Composable
fun ManageSubmissionsFilterActions(
    state: ManageSubmissionsFilterState,
    labels: ManageSubmissionsLabels,
    modifier: Modifier = Modifier,
) {
    var dialogOpen by remember { mutableStateOf(false) }
    val filters = state.filters
    val active = filters.date != ManageSubmissionDateFilter.Off ||
        filters.areaIds.isNotEmpty() ||
        filters.origin != null ||
        filters.status != null

    IconButton(
        onClick = { dialogOpen = true },
        modifier = modifier.testTag(MANAGE_SUBMISSIONS_FILTER_TAG),
    ) {
        MaterialSymbol(
            glyph = "filter_alt",
            contentDescription = labels.filterTitle,
            tint = if (active) {
                MaterialTheme.colorScheme.primary
            } else {
                LocalContentColor.current
            },
        )
    }

    if (dialogOpen) {
        ManageSubmissionsFilterDialog(
            state = state,
            labels = labels,
            onDismiss = { dialogOpen = false },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ManageSubmissionsFilterDialog(
    state: ManageSubmissionsFilterState,
    labels: ManageSubmissionsLabels,
    onDismiss: () -> Unit,
) {
    var areaPickerOpen by remember { mutableStateOf(false) }
    val filters = state.filters
    val selectedAreas = state.areas.filter { it.id in filters.areaIds }

    if (areaPickerOpen) {
        ManageSubmissionAreaSearchDialog(
            labels = labels,
            areas = state.areas,
            selectedIds = filters.areaIds,
            onSelectionChange = { state.filters = state.filters.copy(areaIds = it) },
            onDismiss = { areaPickerOpen = false },
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(labels.filterTitle) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                FilterSectionHeader(labels.filterDate)
                ManageSubmissionDateFilter.entries.forEach { option ->
                    FilterRadioRow(
                        label = dateFilterOptionLabel(labels, option),
                        selected = filters.date == option,
                        onClick = { state.filters = state.filters.copy(date = option) },
                        modifier = Modifier.testTag(
                            MANAGE_SUBMISSIONS_DATE_OPTION_TAG_PREFIX + option.name,
                        ),
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                FilterSectionHeader(labels.filterOrigin)
                FilterRadioRow(
                    label = labels.filterOff,
                    selected = filters.origin == null,
                    onClick = { state.filters = state.filters.copy(origin = null) },
                    modifier = Modifier.testTag(
                        MANAGE_SUBMISSIONS_ORIGIN_OPTION_TAG_PREFIX + "off",
                    ),
                )
                MANAGE_SUBMISSION_ORIGINS.forEach { origin ->
                    FilterRadioRow(
                        label = origin,
                        selected = filters.origin == origin,
                        onClick = { state.filters = state.filters.copy(origin = origin) },
                        modifier = Modifier.testTag(
                            MANAGE_SUBMISSIONS_ORIGIN_OPTION_TAG_PREFIX + origin,
                        ),
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                FilterSectionHeader(labels.filterStatus)
                FilterRadioRow(
                    label = labels.filterOff,
                    selected = filters.status == null,
                    onClick = { state.filters = state.filters.copy(status = null) },
                    modifier = Modifier.testTag(
                        MANAGE_SUBMISSIONS_STATUS_OPTION_TAG_PREFIX + "off",
                    ),
                )
                ManageSubmissionStatus.entries.forEach { status ->
                    FilterRadioRow(
                        label = manageSubmissionStatusLabel(status, labels),
                        selected = filters.status == status,
                        onClick = { state.filters = state.filters.copy(status = status) },
                        modifier = Modifier.testTag(
                            MANAGE_SUBMISSIONS_STATUS_OPTION_TAG_PREFIX + status.name,
                        ),
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                FilterSectionHeader(labels.filterArea)
                Spacer(Modifier.height(4.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(0.dp),
                ) {
                    selectedAreas.forEach { area ->
                        FilterChip(
                            selected = true,
                            onClick = {
                                state.filters = state.filters.copy(
                                    areaIds = filters.areaIds - area.id,
                                )
                            },
                            label = { Text(area.name) },
                            trailingIcon = {
                                MaterialSymbol(
                                    glyph = "close",
                                    contentDescription = labels.removeArea(area.name),
                                )
                            },
                            modifier = Modifier.testTag(
                                MANAGE_SUBMISSIONS_AREA_CHIP_TAG_PREFIX + area.id,
                            ),
                        )
                    }
                    AssistChip(
                        onClick = { areaPickerOpen = true },
                        label = { Text(labels.add) },
                        leadingIcon = {
                            MaterialSymbol(glyph = "add", contentDescription = null)
                        },
                        modifier = Modifier.testTag(MANAGE_SUBMISSIONS_AREA_ADD_TAG),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(labels.filterDone)
            }
        },
        dismissButton = {
            TextButton(
                onClick = { state.filters = ManageSubmissionFilters() },
            ) {
                Text(labels.filterClear)
            }
        },
    )
}

@Composable
private fun ManageSubmissionAreaSearchDialog(
    labels: ManageSubmissionsLabels,
    areas: List<ManageSubmissionAreaUi>,
    selectedIds: Set<Long>,
    onSelectionChange: (Set<Long>) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val matches = remember(areas, query) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            areas
        } else {
            areas.filter { it.name.contains(trimmed, ignoreCase = true) }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(labels.filterArea) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    leadingIcon = {
                        MaterialSymbol(glyph = "search", contentDescription = null)
                    },
                    placeholder = { Text(labels.areaSearch) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(MANAGE_SUBMISSIONS_AREA_SEARCH_TAG),
                )
                Spacer(Modifier.height(8.dp))
                if (matches.isEmpty()) {
                    Text(
                        text = labels.areaNoMatches,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp),
                    ) {
                        items(matches, key = { it.id }) { area ->
                            val checked = area.id in selectedIds
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .toggleable(
                                        value = checked,
                                        role = Role.Checkbox,
                                        onValueChange = { on ->
                                            onSelectionChange(
                                                if (on) selectedIds + area.id else selectedIds - area.id,
                                            )
                                        },
                                    )
                                    .testTag(
                                        MANAGE_SUBMISSIONS_AREA_OPTION_TAG_PREFIX + area.id,
                                    )
                                    .padding(vertical = 4.dp),
                            ) {
                                Checkbox(checked = checked, onCheckedChange = null)
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = area.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(labels.filterDone)
            }
        },
        dismissButton = {
            TextButton(onClick = { onSelectionChange(emptySet()) }) {
                Text(labels.filterClear)
            }
        },
    )
}

@Composable
private fun FilterSectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
    )
}

@Composable
private fun FilterRadioRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(vertical = 4.dp),
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(12.dp))
        Text(text = label, style = MaterialTheme.typography.bodyLarge)
    }
}

/**
 * The host's action-bar title: [title] alone while every filter is off, or with
 * the active filters summarised in parentheses, e.g.
 * "Manage submissions (1 day, square, France)".
 */
fun manageSubmissionsActionBarTitle(
    title: String,
    labels: ManageSubmissionsLabels,
    state: ManageSubmissionsFilterState,
): String {
    val filters = state.filters
    val parts = buildList {
        if (filters.date != ManageSubmissionDateFilter.Off) {
            add(dateFilterOptionLabel(labels, filters.date))
        }
        filters.status?.let { add(manageSubmissionStatusLabel(it, labels)) }
        filters.origin?.let { add(it) }
        if (filters.areaIds.isNotEmpty()) {
            state.areas
                .filter { it.id in filters.areaIds }
                .forEach { add(it.name) }
        }
    }
    return if (parts.isEmpty()) title else "$title (${parts.joinToString(", ")})"
}

private fun dateFilterOptionLabel(
    labels: ManageSubmissionsLabels,
    option: ManageSubmissionDateFilter,
): String = when (option) {
    ManageSubmissionDateFilter.Off -> labels.filterOff
    ManageSubmissionDateFilter.OneDay -> labels.filterOneDay
    ManageSubmissionDateFilter.SevenDays -> labels.filterSevenDays
    ManageSubmissionDateFilter.ThirtyDays -> labels.filterThirtyDays
}

/** The cards themselves, shared by the single-column and the rail layouts. */
@Composable
private fun ManageSubmissionsList(
    submissions: List<ManageSubmissionUi>,
    labels: ManageSubmissionsLabels,
    listState: LazyListState,
    showMaps: Boolean,
    selectedId: Long?,
    onSelect: ((Long) -> Unit)?,
    map: @Composable (submission: ManageSubmissionUi, modifier: Modifier) -> Unit,
    onOpenSubmission: (ManageSubmissionUi) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(
            start = 16.dp,
            top = 0.dp,
            end = 16.dp,
            bottom = 16.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier,
    ) {
        items(submissions, key = { it.id }) { submission ->
            ManageSubmissionCard(
                submission = submission,
                labels = labels,
                selected = submission.id == selectedId,
                showMap = showMaps,
                // On narrow windows the map is part of each card, so tapping
                // the card opens its details; on wide windows the map sits
                // beside the rail and a tap selects the card's pin instead.
                onClick = if (showMaps) {
                    { onOpenSubmission(submission) }
                } else {
                    onSelect?.let { select -> { select(submission.id) } }
                },
                map = map,
                onOpenSubmission = onOpenSubmission,
            )
        }
    }
}

@Composable
private fun ManageSubmissionCard(
    submission: ManageSubmissionUi,
    labels: ManageSubmissionsLabels,
    selected: Boolean,
    showMap: Boolean,
    /** Selects the card in the wide layout's map pane, or null on narrow windows. */
    onClick: (() -> Unit)?,
    map: @Composable (submission: ManageSubmissionUi, modifier: Modifier) -> Unit,
    onOpenSubmission: (ManageSubmissionUi) -> Unit,
) {
    SubmissionCardShell(
        selected = selected,
        onClick = onClick,
        modifier = Modifier.testTag(MANAGE_SUBMISSIONS_CARD_TAG_PREFIX + submission.id),
    ) {
        if (showMap) {
            // Full-width map banner; the card clips it to its rounded corners.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(MANAGE_SUBMISSION_CARD_MAP_ASPECT)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                map(submission, Modifier.fillMaxSize())
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, top = 12.dp, end = 4.dp, bottom = 4.dp),
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(end = 12.dp)) {
                Text(
                    text = submission.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = manageSubmissionMetaText(submission, labels)
                if (meta.isNotEmpty()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
            // Status chips and the edit action share their own row at the
            // bottom instead of competing with the name and meta for width.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            ) {
                ManageSubmissionStatusPill(status = submission.status, labels = labels)
                Spacer(Modifier.weight(1f))
                IconButton(
                    onClick = { onOpenSubmission(submission) },
                    modifier = Modifier.testTag(MANAGE_SUBMISSIONS_EDIT_TAG_PREFIX + submission.id),
                ) {
                    MaterialSymbol(
                        glyph = "edit",
                        contentDescription = labels.edit,
                    )
                }
            }
        }
    }
}

/** The review state as a colour-coded pill. */
@Composable
internal fun ManageSubmissionStatusPill(
    status: ManageSubmissionStatus,
    labels: ManageSubmissionsLabels,
    modifier: Modifier = Modifier,
) {
    val container = when (status) {
        ManageSubmissionStatus.Open -> Color(0xFFD7F5DD)
        ManageSubmissionStatus.Closed, ManageSubmissionStatus.Revoked -> Color(0xFFFFDAD6)
        ManageSubmissionStatus.PendingRevocation -> Color(0xFFFFE9A8)
    }
    val content = when (status) {
        ManageSubmissionStatus.Open -> Color(0xFF0F5223)
        ManageSubmissionStatus.Closed, ManageSubmissionStatus.Revoked -> Color(0xFF93000A)
        ManageSubmissionStatus.PendingRevocation -> Color(0xFF5B4300)
    }

    Surface(
        color = container,
        contentColor = content,
        shape = RoundedCornerShape(percent = 50),
        modifier = modifier,
    ) {
        Text(
            text = manageSubmissionStatusLabel(status, labels),
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

private fun manageSubmissionStatusLabel(
    status: ManageSubmissionStatus,
    labels: ManageSubmissionsLabels,
): String = when (status) {
    ManageSubmissionStatus.Open -> labels.statusOpen
    ManageSubmissionStatus.Closed -> labels.statusClosed
    ManageSubmissionStatus.PendingRevocation -> labels.statusPendingRevocation
    ManageSubmissionStatus.Revoked -> labels.statusRevoked
}

/** The category, source origin and submission date shown under a card's name. */
internal fun manageSubmissionMetaText(
    submission: ManageSubmissionUi,
    labels: ManageSubmissionsLabels,
): String = listOfNotNull(
    submission.category.replace('_', ' ').trim().takeIf { it.isNotEmpty() },
    submission.origin.takeIf { it.isNotBlank() },
    labels.date(submission.createdAt),
).joinToString(" · ")

/** One centred state: a symbol over a message and, for a failure, a retry action. */
@Composable
private fun ManageSubmissionsStateMessage(
    icon: String,
    text: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier.fillMaxSize().padding(24.dp),
    ) {
        MaterialSymbol(
            glyph = icon,
            contentDescription = null,
            size = 48.sp,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        action?.let {
            Spacer(modifier = Modifier.height(8.dp))
            it()
        }
    }
}
