package org.btcmap.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** The submission details screen: field projection, status and ticket link. */
class ManageSubmissionDetailsScreenTest {

    private val labels = ManageSubmissionsLabels(
        empty = "No open submissions",
        failed = "Couldn't load the submissions",
        retry = "Retry",
        date = { "date:$it" },
        viewTicket = "View ticket",
        edit = "Edit",
        filterTitle = "Filters",
        filterDate = "Date",
        filterArea = "Area",
        filterOrigin = "Origin",
        filterStatus = "Status",
        filterOff = "Off",
        filterOneDay = "1 day",
        filterSevenDays = "7 days",
        filterThirtyDays = "30 days",
        filterClear = "Clear",
        filterDone = "Done",
        areaSearch = "Search areas",
        areaNoMatches = "No matching areas",
        add = "Add",
        removeArea = { "Remove $it" },
        earth = "Earth",
        statusOpen = "Open",
        statusClosed = "Closed",
        statusPendingRevocation = "Pending revocation",
        statusRevoked = "Revoked",
        editOsmId = "Edit OSM ID",
        viewOnOsm = "View on OSM",
        save = "Save",
        cancel = "Cancel",
        errorTitle = "Error",
        ok = "OK",
    )

    private val submission = ManageSubmissionUi(
        id = 18108,
        origin = "square",
        name = "Vibrissae LLC",
        category = "beauty_and_barber_shops",
        lat = 40.0429202,
        lon = -76.3631632,
        createdAt = "2026-08-25T02:25:35.917Z",
        ticketUrl = "https://gitea.btcmap.org/teambtcmap/btcmap-data/issues/24272",
        status = ManageSubmissionStatus.PendingRevocation,
        externalId = "LV1",
        extraFields = mapOf("address" to "101 Rohrerstown Rd"),
        updatedAt = "2026-08-25T02:35:01.334Z",
        submittedBy = 7L,
        revocationProcessed = true,
        osmId = "node:333",
    )

    @Test
    fun detailFields_listTheSubmission() {
        val fields = manageSubmissionDetailFields(submission, labels).associate { it.label to it.value }

        assertEquals("18108", fields["id"])
        assertEquals("LV1", fields["external_id"])
        assertEquals("Vibrissae LLC", fields["name"])
        assertEquals("square", fields["origin"])
        assertEquals("beauty_and_barber_shops", fields["category"])
        assertEquals("40.0429202", fields["lat"])
        assertEquals("-76.3631632", fields["lon"])
        assertEquals("date:2026-08-25T02:25:35.917Z", fields["created_at"])
        assertEquals("date:2026-08-25T02:35:01.334Z", fields["updated_at"])
        assertEquals("7", fields["submitted_by"])
        assertEquals("true", fields["revocation_processed"])
        assertEquals("node:333", fields["osm_id"])
        assertEquals(
            "https://gitea.btcmap.org/teambtcmap/btcmap-data/issues/24272",
            fields["ticket_url"],
        )
        assertEquals("101 Rohrerstown Rd", fields["extra_fields.address"])
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun rendersDetailsAndOpensTheTicket() {
        var opened: String? = null
        runComposeUiTest {
            setContent {
                AppTheme {
                    ManageSubmissionDetailsScreen(
                        submission = submission,
                        labels = labels,
                        onOpenTicket = { opened = it },
                    )
                }
            }
            assertEquals(2, onAllNodesWithText("Vibrissae LLC").fetchSemanticsNodes().size)
            onNodeWithText("Pending revocation").assertExists()
            onNode(hasScrollAction()).performScrollToNode(hasText("ticket_url"))
            onNodeWithText("ticket_url").assertExists()
            onNode(hasScrollAction()).performScrollToNode(hasText(submission.ticketUrl!!))
            onNodeWithText(submission.ticketUrl!!).performClick()
        }
        assertEquals(submission.ticketUrl, opened)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun adminCanEditRevocationProcessedAndOsmId() {
        var current = submission.copy(revocationProcessed = false, osmId = null)
        var toggled: Boolean? = null
        var savedOsmId: String? = null
        var osmUpdated = false
        runComposeUiTest {
            setContent {
                AppTheme {
                    ManageSubmissionDetailsScreen(
                        submission = current,
                        labels = labels,
                        canEdit = true,
                        updateRevocationProcessed = { _, value ->
                            toggled = value
                            current = current.copy(revocationProcessed = value)
                            current
                        },
                        updateOsmId = { _, value ->
                            osmUpdated = true
                            savedOsmId = value
                            current = current.copy(osmId = value)
                            current
                        },
                    )
                }
            }
            onNode(hasScrollAction())
                .performScrollToNode(hasTestTag(MANAGE_SUBMISSION_DETAILS_REVOCATION_SWITCH_TAG))
            onNodeWithTag(MANAGE_SUBMISSION_DETAILS_REVOCATION_SWITCH_TAG).performClick()
            waitUntil(timeoutMillis = 5_000) { toggled == true }
            onNode(hasScrollAction())
                .performScrollToNode(hasTestTag(MANAGE_SUBMISSION_DETAILS_OSM_EDIT_TAG))
            onNodeWithTag(MANAGE_SUBMISSION_DETAILS_OSM_EDIT_TAG).performClick()
            onNodeWithTag(MANAGE_SUBMISSION_DETAILS_OSM_FIELD_TAG)
                .performTextReplacement("way:42")
            onNodeWithTag(MANAGE_SUBMISSION_DETAILS_OSM_SAVE_TAG).performClick()
            waitUntil(timeoutMillis = 5_000) { osmUpdated }
            onNodeWithText("way:42").assertExists()
        }
        assertEquals(true, toggled)
        assertEquals("way:42", savedOsmId)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun viewOsmId_opensThePlaceOnOpenStreetMap() {
        var opened: String? = null
        runComposeUiTest {
            setContent {
                AppTheme {
                    ManageSubmissionDetailsScreen(
                        submission = submission,
                        labels = labels,
                        onOpenTicket = { opened = it },
                    )
                }
            }
            onNode(hasScrollAction()).performScrollToNode(hasText("osm_id"))
            onNodeWithTag(MANAGE_SUBMISSION_DETAILS_OSM_VIEW_TAG).performClick()
        }
        assertEquals("https://www.openstreetmap.org/node/333", opened)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun missingOsmId_hidesTheViewModelAction() {
        runComposeUiTest {
            setContent {
                AppTheme {
                    ManageSubmissionDetailsScreen(
                        submission = submission.copy(osmId = null),
                        labels = labels,
                    )
                }
            }
            onNode(hasScrollAction()).performScrollToNode(hasText("osm_id"))
            onNodeWithTag(MANAGE_SUBMISSION_DETAILS_OSM_VIEW_TAG).assertDoesNotExist()
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun nonAdminDoesNotSeeEditControls() {
        runComposeUiTest {
            setContent {
                AppTheme {
                    ManageSubmissionDetailsScreen(
                        submission = submission,
                        labels = labels,
                        canEdit = false,
                    )
                }
            }
            onNode(hasScrollAction()).performScrollToNode(hasText("revocation_processed"))
            onNodeWithTag(MANAGE_SUBMISSION_DETAILS_REVOCATION_SWITCH_TAG).assertDoesNotExist()
            onNode(hasScrollAction()).performScrollToNode(hasText("osm_id"))
            onNodeWithTag(MANAGE_SUBMISSION_DETAILS_OSM_EDIT_TAG).assertDoesNotExist()
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun rendersCommentsAndPostsANewOne() {
        var added: Pair<Long, String>? = null
        val existing = PlaceSubmissionCommentUi(
            id = 1L,
            userId = 8L,
            authorName = "Reviewer",
            text = "I verified this address on the map.",
            createdAt = "2026-08-25T02:30:00.000Z",
        )
        runComposeUiTest {
            setContent {
                AppTheme {
                    ManageSubmissionDetailsScreen(
                        submission = submission,
                        labels = labels,
                        currentUserId = 7L,
                        loadComments = { listOf(existing) },
                        addComment = { submissionId, text ->
                            added = submissionId to text
                            PlaceSubmissionCommentUi(
                                id = 2L,
                                userId = 7L,
                                authorName = "Submitter",
                                text = text,
                                createdAt = "2026-08-25T02:40:00.000Z",
                            )
                        },
                    )
                }
            }
            onNode(hasScrollAction())
                .performScrollToNode(hasTestTag(PLACE_SUBMISSION_COMMENTS_TAG))
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("I verified this address on the map.")
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            onNode(hasScrollAction())
                .performScrollToNode(hasTestTag(PLACE_SUBMISSION_COMMENT_FIELD_TAG))
            onNodeWithTag(PLACE_SUBMISSION_COMMENT_FIELD_TAG)
                .performTextReplacement("New comment")
            onNodeWithTag(PLACE_SUBMISSION_COMMENT_ADD_TAG).performClick()
            waitUntil(timeoutMillis = 5_000) { added != null }
            onNode(hasScrollAction()).performScrollToNode(hasText("New comment"))
            onNodeWithText("New comment").assertExists()
        }
        assertEquals(18108L to "New comment", added)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun authorCanEditAndDeleteOwnComment() {
        var current = PlaceSubmissionCommentUi(
            id = 1L,
            userId = 7L,
            authorName = "Submitter",
            text = "Old text",
            createdAt = "2026-08-25T02:30:00.000Z",
        )
        var updated: String? = null
        var deleted = false
        runComposeUiTest {
            setContent {
                AppTheme {
                    ManageSubmissionDetailsScreen(
                        submission = submission,
                        labels = labels,
                        currentUserId = 7L,
                        loadComments = { listOf(current) },
                        updateComment = { _, _, text ->
                            updated = text
                            current = current.copy(text = text)
                            current
                        },
                        deleteComment = { _, _ -> deleted = true },
                    )
                }
            }
            onNode(hasScrollAction())
                .performScrollToNode(hasTestTag(PLACE_SUBMISSION_COMMENTS_TAG))
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithTag(PLACE_SUBMISSION_COMMENT_EDIT_TAG_PREFIX + 1L)
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            onNode(hasScrollAction())
                .performScrollToNode(hasTestTag(PLACE_SUBMISSION_COMMENT_EDIT_TAG_PREFIX + 1L))
            onNodeWithTag(PLACE_SUBMISSION_COMMENT_EDIT_TAG_PREFIX + 1L).performClick()
            onNodeWithTag(PLACE_SUBMISSION_COMMENT_EDIT_FIELD_TAG)
                .performTextReplacement("New text")
            onNodeWithTag(PLACE_SUBMISSION_COMMENT_EDIT_SAVE_TAG).performClick()
            waitUntil(timeoutMillis = 5_000) { updated == "New text" }
            onNode(hasScrollAction())
                .performScrollToNode(hasTestTag(PLACE_SUBMISSION_COMMENT_DELETE_TAG_PREFIX + 1L))
            onNodeWithTag(PLACE_SUBMISSION_COMMENT_DELETE_TAG_PREFIX + 1L).performClick()
            onNodeWithTag(PLACE_SUBMISSION_COMMENT_DELETE_CONFIRM_TAG).performClick()
            waitUntil(timeoutMillis = 5_000) { deleted }
            onNodeWithTag(PLACE_SUBMISSION_COMMENT_ROW_TAG_PREFIX + 1L).assertDoesNotExist()
        }
        assertEquals("New text", updated)
        assertEquals(true, deleted)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun moderatorSeesDeleteButNotEditForOthersComments() {
        val own = PlaceSubmissionCommentUi(
            id = 1L,
            userId = 7L,
            authorName = "Submitter",
            text = "Mine",
            createdAt = "2026-08-25T02:30:00.000Z",
        )
        val other = PlaceSubmissionCommentUi(
            id = 2L,
            userId = 8L,
            authorName = "Reviewer",
            text = "Theirs",
            createdAt = "2026-08-25T02:31:00.000Z",
        )
        runComposeUiTest {
            setContent {
                AppTheme {
                    ManageSubmissionDetailsScreen(
                        submission = submission,
                        labels = labels,
                        currentUserId = 7L,
                        canModerateComments = true,
                        loadComments = { listOf(own, other) },
                        updateComment = { _, _, _ -> own },
                        deleteComment = { _, _ -> },
                    )
                }
            }
            onNode(hasScrollAction())
                .performScrollToNode(hasTestTag(PLACE_SUBMISSION_COMMENTS_TAG))
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithTag(PLACE_SUBMISSION_COMMENT_ROW_TAG_PREFIX + 2L)
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            onNode(hasScrollAction())
                .performScrollToNode(hasTestTag(PLACE_SUBMISSION_COMMENT_DELETE_TAG_PREFIX + 2L))
            onNodeWithTag(PLACE_SUBMISSION_COMMENT_DELETE_TAG_PREFIX + 2L).assertExists()
            onNodeWithTag(PLACE_SUBMISSION_COMMENT_EDIT_TAG_PREFIX + 2L).assertDoesNotExist()
            onNode(hasScrollAction())
                .performScrollToNode(hasTestTag(PLACE_SUBMISSION_COMMENT_EDIT_TAG_PREFIX + 1L))
            onNodeWithTag(PLACE_SUBMISSION_COMMENT_EDIT_TAG_PREFIX + 1L).assertExists()
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun commentsLoadFailureCanBeRetried() {
        var attempts = 0
        runComposeUiTest {
            setContent {
                AppTheme {
                    ManageSubmissionDetailsScreen(
                        submission = submission,
                        labels = labels,
                        loadComments = {
                            attempts++
                            if (attempts == 1) throw RuntimeException("boom")
                            listOf(
                                PlaceSubmissionCommentUi(
                                    id = 1L,
                                    userId = 8L,
                                    authorName = "Reviewer",
                                    text = "Loaded after retry",
                                    createdAt = "2026-08-25T02:30:00.000Z",
                                ),
                            )
                        },
                    )
                }
            }
            onNode(hasScrollAction())
                .performScrollToNode(hasTestTag(PLACE_SUBMISSION_COMMENTS_TAG))
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithTag(PLACE_SUBMISSION_COMMENT_RETRY_TAG)
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            onNodeWithTag(PLACE_SUBMISSION_COMMENT_RETRY_TAG).performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Loaded after retry").fetchSemanticsNodes().isNotEmpty()
            }
        }
        assertEquals(2, attempts)
    }
}
