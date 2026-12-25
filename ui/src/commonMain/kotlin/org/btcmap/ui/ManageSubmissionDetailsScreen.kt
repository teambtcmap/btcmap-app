package org.btcmap.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.btcmap.place.toOsmUrl
import org.btcmap.util.rethrowIfCancellation
import org.btcmap.util.toUrlOrNull

/** Test tag for the submission details screen's map preview. */
const val MANAGE_SUBMISSION_DETAILS_MAP_TAG = "manage-submission-details-map"

/** Test tag for the revocation-processed switch. */
const val MANAGE_SUBMISSION_DETAILS_REVOCATION_SWITCH_TAG =
    "manage-submission-details-revocation-processed"

/** Test tag for the edit action on the osm_id field. */
const val MANAGE_SUBMISSION_DETAILS_OSM_EDIT_TAG = "manage-submission-details-osm-edit"

/** Test tag for the view-on-OSM action on the osm_id field. */
const val MANAGE_SUBMISSION_DETAILS_OSM_VIEW_TAG = "manage-submission-details-osm-view"

/** Test tag for the osm_id text field in its edit dialog. */
const val MANAGE_SUBMISSION_DETAILS_OSM_FIELD_TAG = "manage-submission-details-osm-field"

/** Test tag for the osm_id edit dialog's save button. */
const val MANAGE_SUBMISSION_DETAILS_OSM_SAVE_TAG = "manage-submission-details-osm-save"

/** The placeholder shown for a field the submission has no value for. */
private const val MANAGE_SUBMISSION_NOT_SET = "—"

/** The height of the preview map in the single-column layout. */
private val MANAGE_SUBMISSION_DETAILS_MAP_HEIGHT = 220.dp

/** The window width at or above which the map and fields split into two panes. */
private val MANAGE_SUBMISSION_DETAILS_WIDE_WIDTH = 900.dp

/** The widest the body grows on a large window. */
private val MANAGE_SUBMISSION_DETAILS_MAX_WIDTH = 1200.dp

/** The compact sidebar's width on a wide window. */
private val MANAGE_SUBMISSION_DETAILS_SIDEBAR_WIDTH = 320.dp

/** The role a detail field plays in the row. */
internal enum class ManageSubmissionDetailFieldKind { Plain, RevocationProcessed, OsmId }

/** One row in the submission details screen. */
internal data class ManageSubmissionDetailField(
    val label: String,
    val value: String,
    /** When set, the value opens this URL through the host. */
    val url: String? = null,
    val kind: ManageSubmissionDetailFieldKind = ManageSubmissionDetailFieldKind.Plain,
)

/**
 * The submission details screen: one submission's map, colour-coded status and
 * every field the API returned, so a moderator can inspect it before opening
 * its review ticket. On a wide window the map fills the left pane beside a
 * scrolling details pane; on narrow windows the map sits above the fields.
 *
 * When [canEdit] is true (admins and roots), the revocation-processed field has
 * a switch and the osm_id field has an edit action. [updateRevocationProcessed]
 * and [updateOsmId] perform the server updates and return the updated record,
 * which the screen then shows. The host shows the submission's name in its own
 * top bar.
 */
@Composable
fun ManageSubmissionDetailsScreen(
    submission: ManageSubmissionUi,
    labels: ManageSubmissionsLabels,
    modifier: Modifier = Modifier,
    map: (@Composable (Modifier) -> Unit)? = null,
    onOpenTicket: (String) -> Unit = {},
    canEdit: Boolean = false,
    updateRevocationProcessed: (suspend (Long, Boolean) -> ManageSubmissionUi)? = null,
    updateOsmId: (suspend (Long, String?) -> ManageSubmissionUi)? = null,
    currentUserId: Long? = null,
    canModerateComments: Boolean = false,
    loadComments: suspend (submissionId: Long) -> List<PlaceSubmissionCommentUi> = { emptyList() },
    addComment: (suspend (submissionId: Long, text: String) -> PlaceSubmissionCommentUi)? = null,
    updateComment: (suspend (submissionId: Long, commentId: Long, text: String) -> PlaceSubmissionCommentUi)? = null,
    deleteComment: (suspend (submissionId: Long, commentId: Long) -> Unit)? = null,
) {
    var current by remember(submission.id) { mutableStateOf(submission) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Throwable?>(null) }
    var editingOsmId by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val fields = remember(current, labels) { manageSubmissionDetailFields(current, labels) }

    fun toggleRevocationProcessed(checked: Boolean) {
        val update = updateRevocationProcessed ?: return
        if (saving) return
        scope.launch {
            saving = true
            try {
                current = update(current.id, checked)
            } catch (t: Throwable) {
                t.rethrowIfCancellation()
                error = t
            } finally {
                saving = false
            }
        }
    }

    fun saveOsmId(raw: String) {
        val update = updateOsmId ?: return
        if (saving) return
        scope.launch {
            saving = true
            try {
                current = update(current.id, raw.trim().ifEmpty { null })
                editingOsmId = false
            } catch (t: Throwable) {
                t.rethrowIfCancellation()
                error = t
            } finally {
                saving = false
            }
        }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        BoxWithConstraints(
            modifier = Modifier
                .widthIn(max = MANAGE_SUBMISSION_DETAILS_MAX_WIDTH)
                .fillMaxWidth()
                .fillMaxHeight(),
        ) {
            val wide = maxWidth >= MANAGE_SUBMISSION_DETAILS_WIDE_WIDTH && map != null
            if (wide) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    // A compact sidebar keeps the map useful without letting it
                    // crowd out the fields, which get the rest of the width.
                    Column(
                        modifier = Modifier
                            .width(MANAGE_SUBMISSION_DETAILS_SIDEBAR_WIDTH)
                            .fillMaxHeight(),
                    ) {
                        SubmissionMapPreview(
                            map = map,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(MANAGE_SUBMISSION_DETAILS_MAP_HEIGHT),
                        )
                        Spacer(Modifier.height(16.dp))
                        SubmissionDetailsHeader(
                            submission = current,
                            labels = labels,
                        )
                    }
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        contentPadding = PaddingValues(bottom = 16.dp),
                    ) {
                        items(fields, key = { it.label }) { field ->
                            ManageSubmissionDetailRow(
                                field = field,
                                labels = labels,
                                submission = current,
                                canEdit = canEdit,
                                saving = saving,
                                onOpenTicket = onOpenTicket,
                                onToggleRevocation = { toggleRevocationProcessed(it) },
                                onEditOsmId = { editingOsmId = true },
                            )
                        }
                        item(key = "comments") {
                            PlaceSubmissionCommentsSection(
                                submissionId = current.id,
                                labels = labels,
                                currentUserId = currentUserId,
                                canModerate = canModerateComments,
                                load = loadComments,
                                add = addComment,
                                update = updateComment,
                                delete = deleteComment,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 16.dp),
                ) {
                    map?.let { preview ->
                        item(key = "map") {
                            SubmissionMapPreview(
                                map = preview,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 4.dp)
                                    .height(MANAGE_SUBMISSION_DETAILS_MAP_HEIGHT),
                            )
                        }
                    }
                    item(key = "header") {
                        SubmissionDetailsHeader(
                            submission = current,
                            labels = labels,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        )
                    }
                    items(fields, key = { it.label }) { field ->
                        ManageSubmissionDetailRow(
                            field = field,
                            labels = labels,
                            submission = current,
                            canEdit = canEdit,
                            saving = saving,
                            onOpenTicket = onOpenTicket,
                            onToggleRevocation = { toggleRevocationProcessed(it) },
                            onEditOsmId = { editingOsmId = true },
                        )
                    }
                    item(key = "comments") {
                        PlaceSubmissionCommentsSection(
                            submissionId = current.id,
                            labels = labels,
                            currentUserId = currentUserId,
                            canModerate = canModerateComments,
                            load = loadComments,
                            add = addComment,
                            update = updateComment,
                            delete = deleteComment,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        )
                    }
                }
            }
        }
    }

    if (editingOsmId) {
        OsmIdEditDialog(
            initial = current.osmId.orEmpty(),
            labels = labels,
            saving = saving,
            onSave = { saveOsmId(it) },
            onDismiss = { if (!saving) editingOsmId = false },
        )
    }

    error?.let { failure ->
        AlertDialog(
            onDismissRequest = { error = null },
            title = { Text(labels.errorTitle) },
            text = { Text(failure.message ?: failure.toString()) },
            confirmButton = {
                TextButton(onClick = { error = null }) { Text(labels.ok) }
            },
        )
    }
}

@Composable
private fun SubmissionMapPreview(
    map: @Composable (Modifier) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .testTag(MANAGE_SUBMISSION_DETAILS_MAP_TAG),
    ) {
        map(Modifier.fillMaxSize())
    }
}

@Composable
private fun SubmissionDetailsHeader(
    submission: ManageSubmissionUi,
    labels: ManageSubmissionsLabels,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ManageSubmissionStatusPill(status = submission.status, labels = labels)
                Spacer(Modifier.weight(1f))
                Text(
                    text = "#${submission.id}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = submission.name,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 12.dp),
            )
            val meta = manageSubmissionMetaText(submission, labels)
            if (meta.isNotEmpty()) {
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun ManageSubmissionDetailRow(
    field: ManageSubmissionDetailField,
    labels: ManageSubmissionsLabels,
    submission: ManageSubmissionUi,
    canEdit: Boolean,
    saving: Boolean,
    onOpenTicket: (String) -> Unit,
    onToggleRevocation: (Boolean) -> Unit,
    onEditOsmId: () -> Unit,
) {
    val url = field.url?.takeIf { it.toUrlOrNull() != null }
    val trailing: (@Composable () -> Unit)? = when (field.kind) {
        ManageSubmissionDetailFieldKind.RevocationProcessed ->
            if (canEdit) {
                {
                    Switch(
                        checked = submission.revocationProcessed,
                        onCheckedChange = onToggleRevocation,
                        enabled = !saving,
                        modifier = Modifier.testTag(
                            MANAGE_SUBMISSION_DETAILS_REVOCATION_SWITCH_TAG,
                        ),
                    )
                }
            } else {
                null
            }

        ManageSubmissionDetailFieldKind.OsmId -> {
            val osmUrl = submission.osmId?.toOsmUrl()
            if (osmUrl != null || canEdit) {
                {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (osmUrl != null) {
                            IconButton(
                                onClick = { onOpenTicket(osmUrl) },
                                modifier = Modifier.testTag(
                                    MANAGE_SUBMISSION_DETAILS_OSM_VIEW_TAG,
                                ),
                            ) {
                                MaterialSymbol(
                                    glyph = "public",
                                    contentDescription = labels.viewOnOsm,
                                )
                            }
                        }
                        if (canEdit) {
                            IconButton(
                                onClick = onEditOsmId,
                                enabled = !saving,
                                modifier = Modifier.testTag(
                                    MANAGE_SUBMISSION_DETAILS_OSM_EDIT_TAG,
                                ),
                            ) {
                                MaterialSymbol(glyph = "edit", contentDescription = labels.editOsmId)
                            }
                        }
                    }
                }
            } else {
                null
            }
        }

        ManageSubmissionDetailFieldKind.Plain -> null
    }

    ListItem(
        overlineContent = { Text(field.label) },
        headlineContent = {
            if (url != null) {
                Text(
                    text = field.value,
                    color = MaterialTheme.colorScheme.primary,
                    textDecoration = TextDecoration.Underline,
                    modifier = Modifier.clickable { onOpenTicket(url) },
                )
            } else {
                Text(field.value)
            }
        },
        trailingContent = trailing,
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = if (url == null && trailing == null) {
            Modifier.semantics(mergeDescendants = true) {}
        } else {
            Modifier
        },
    )
}

@Composable
private fun OsmIdEditDialog(
    initial: String,
    labels: ManageSubmissionsLabels,
    saving: Boolean,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var value by remember(initial) { mutableStateOf(initial) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(labels.editOsmId) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                label = { Text("osm_id") },
                placeholder = { Text("node:333") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(MANAGE_SUBMISSION_DETAILS_OSM_FIELD_TAG),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(value) },
                enabled = !saving,
                modifier = Modifier.testTag(MANAGE_SUBMISSION_DETAILS_OSM_SAVE_TAG),
            ) {
                Text(labels.save)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !saving) {
                Text(labels.cancel)
            }
        },
    )
}

/** Every field of [submission], in the order the details screen shows them. */
internal fun manageSubmissionDetailFields(
    submission: ManageSubmissionUi,
    labels: ManageSubmissionsLabels,
): List<ManageSubmissionDetailField> = buildList {
    add(ManageSubmissionDetailField("id", submission.id.toString()))
    add(
        ManageSubmissionDetailField(
            "external_id",
            submission.externalId.ifBlank { MANAGE_SUBMISSION_NOT_SET },
        ),
    )
    add(ManageSubmissionDetailField("name", submission.name))
    add(ManageSubmissionDetailField("origin", submission.origin))
    add(ManageSubmissionDetailField("category", submission.category))
    add(ManageSubmissionDetailField("lat", submission.lat.toString()))
    add(ManageSubmissionDetailField("lon", submission.lon.toString()))
    add(ManageSubmissionDetailField("created_at", labels.date(submission.createdAt)))
    submission.updatedAt?.let {
        add(ManageSubmissionDetailField("updated_at", labels.date(it)))
    }
    submission.closedAt?.let {
        add(ManageSubmissionDetailField("closed_at", labels.date(it)))
    }
    add(
        ManageSubmissionDetailField(
            "submitted_by",
            submission.submittedBy?.toString() ?: MANAGE_SUBMISSION_NOT_SET,
        ),
    )
    add(
        ManageSubmissionDetailField(
            label = "revocation_processed",
            value = submission.revocationProcessed.toString(),
            kind = ManageSubmissionDetailFieldKind.RevocationProcessed,
        ),
    )
    add(
        ManageSubmissionDetailField(
            label = "osm_id",
            value = submission.osmId ?: MANAGE_SUBMISSION_NOT_SET,
            kind = ManageSubmissionDetailFieldKind.OsmId,
        ),
    )
    submission.ticketUrl?.let {
        add(ManageSubmissionDetailField("ticket_url", it, url = it))
    }
    submission.extraFields.entries.sortedBy { it.key }.forEach { (key, value) ->
        add(ManageSubmissionDetailField("extra_fields.$key", value.ifBlank { MANAGE_SUBMISSION_NOT_SET }))
    }
}
