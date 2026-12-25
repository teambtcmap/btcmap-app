package org.btcmap.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import org.btcmap.api.Api
import org.btcmap.api.PlaceSubmissionComment
import org.btcmap.api.preferredPublicUserName
import org.btcmap.util.rethrowIfCancellation

/** The maximum length of a place submission comment, matching the API. */
const val PLACE_SUBMISSION_COMMENT_MAX_LENGTH = 2000

/** Test tag for the whole submission comments section. */
const val PLACE_SUBMISSION_COMMENTS_TAG = "place-submission-comments"

/** Test tag for the new-comment text field. */
const val PLACE_SUBMISSION_COMMENT_FIELD_TAG = "place-submission-comment-field"

/** Test tag for the new-comment send button. */
const val PLACE_SUBMISSION_COMMENT_ADD_TAG = "place-submission-comment-add"

/** Test tag prefix for a rendered comment row, keyed by the comment id. */
const val PLACE_SUBMISSION_COMMENT_ROW_TAG_PREFIX = "place-submission-comment-row-"

/** Test tag prefix for a comment's edit action, keyed by the comment id. */
const val PLACE_SUBMISSION_COMMENT_EDIT_TAG_PREFIX = "place-submission-comment-edit-"

/** Test tag prefix for a comment's delete action, keyed by the comment id. */
const val PLACE_SUBMISSION_COMMENT_DELETE_TAG_PREFIX = "place-submission-comment-delete-"

/** Test tag for the edit comment text field. */
const val PLACE_SUBMISSION_COMMENT_EDIT_FIELD_TAG = "place-submission-comment-edit-field"

/** Test tag for the edit comment dialog's save button. */
const val PLACE_SUBMISSION_COMMENT_EDIT_SAVE_TAG = "place-submission-comment-edit-save"

/** Test tag for the delete comment confirmation button. */
const val PLACE_SUBMISSION_COMMENT_DELETE_CONFIRM_TAG = "place-submission-comment-delete-confirm"

/** Test tag for the retry action after comments fail to load. */
const val PLACE_SUBMISSION_COMMENT_RETRY_TAG = "place-submission-comment-retry"

/** One place submission comment as the details screen renders it. */
data class PlaceSubmissionCommentUi(
    val id: Long,
    val userId: Long,
    val authorName: String? = null,
    val authorAvatarUrl: String? = null,
    val text: String,
    val createdAt: String,
    val updatedAt: String? = null,
)

/** Resolves a comment's public author name and avatar URL for display. */
suspend fun PlaceSubmissionComment.toPlaceSubmissionCommentUi(api: Api): PlaceSubmissionCommentUi =
    PlaceSubmissionCommentUi(
        id = id,
        userId = userId,
        authorName = api.preferredPublicUserName(userId),
        authorAvatarUrl = api.commentAuthorAvatarUrl(userId),
        text = text,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

/** Resolves the public author details of every comment concurrently. */
suspend fun List<PlaceSubmissionComment>.toPlaceSubmissionCommentUis(
    api: Api,
): List<PlaceSubmissionCommentUi> = coroutineScope {
    map { comment -> async { comment.toPlaceSubmissionCommentUi(api) } }.awaitAll()
}

/**
 * The comment thread beneath a place submission's details: existing comments
 * oldest first, a composer for signed-in users, and edit/delete actions for a
 * comment's author (moderators may also delete others' comments).
 */
@Composable
internal fun PlaceSubmissionCommentsSection(
    submissionId: Long,
    labels: ManageSubmissionsLabels,
    currentUserId: Long?,
    canModerate: Boolean,
    load: suspend (Long) -> List<PlaceSubmissionCommentUi>,
    add: (suspend (Long, String) -> PlaceSubmissionCommentUi)?,
    update: (suspend (Long, Long, String) -> PlaceSubmissionCommentUi)?,
    delete: (suspend (Long, Long) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    var loading by remember(submissionId) { mutableStateOf(true) }
    var loadFailed by remember(submissionId) { mutableStateOf(false) }
    var reloadKey by remember(submissionId) { mutableStateOf(0) }
    val comments = remember(submissionId) { mutableStateListOf<PlaceSubmissionCommentUi>() }
    var draft by remember(submissionId) { mutableStateOf("") }
    var posting by remember(submissionId) { mutableStateOf(false) }
    var editing by remember(submissionId) { mutableStateOf<PlaceSubmissionCommentUi?>(null) }
    var editingText by remember(submissionId) { mutableStateOf("") }
    var savingEdit by remember(submissionId) { mutableStateOf(false) }
    var deleting by remember(submissionId) { mutableStateOf<PlaceSubmissionCommentUi?>(null) }
    var deletingBusy by remember(submissionId) { mutableStateOf(false) }
    var deleteFailed by remember(submissionId) { mutableStateOf(false) }
    var error by remember(submissionId) { mutableStateOf<Throwable?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(submissionId, reloadKey) {
        loading = true
        loadFailed = false
        try {
            val fetched = load(submissionId)
            comments.clear()
            comments.addAll(fetched)
        } catch (t: Throwable) {
            t.rethrowIfCancellation()
            loadFailed = true
        } finally {
            loading = false
        }
    }

    fun postComment() {
        val action = add ?: return
        val text = draft.trim()
        if (posting || text.isEmpty()) return
        scope.launch {
            posting = true
            try {
                val created = action(submissionId, text)
                comments.add(created)
                draft = ""
            } catch (t: Throwable) {
                t.rethrowIfCancellation()
                error = t
            } finally {
                posting = false
            }
        }
    }

    fun saveEdit() {
        val action = update ?: return
        val comment = editing ?: return
        val text = editingText.trim()
        if (savingEdit || text.isEmpty()) return
        scope.launch {
            savingEdit = true
            try {
                val updated = action(submissionId, comment.id, text)
                val index = comments.indexOfFirst { it.id == comment.id }
                if (index >= 0) comments[index] = updated
                editing = null
            } catch (t: Throwable) {
                t.rethrowIfCancellation()
                error = t
            } finally {
                savingEdit = false
            }
        }
    }

    fun confirmDelete() {
        val action = delete ?: return
        val comment = deleting ?: return
        if (deletingBusy) return
        scope.launch {
            deletingBusy = true
            deleteFailed = false
            try {
                action(submissionId, comment.id)
                comments.removeAll { it.id == comment.id }
                deleting = null
            } catch (t: Throwable) {
                t.rethrowIfCancellation()
                deleteFailed = true
            } finally {
                deletingBusy = false
            }
        }
    }

    Column(modifier = modifier.fillMaxWidth().testTag(PLACE_SUBMISSION_COMMENTS_TAG)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        ) {
            Text(
                text = labels.commentsTitle,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
        }

        when {
            loading -> Box(
                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }

            loadFailed -> Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = labels.commentsFailed,
                    color = MaterialTheme.colorScheme.error,
                )
                TextButton(
                    onClick = { reloadKey++ },
                    modifier = Modifier.testTag(PLACE_SUBMISSION_COMMENT_RETRY_TAG),
                ) {
                    Text(labels.retry)
                }
            }

            comments.isEmpty() -> Text(
                text = labels.commentsEmpty,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp),
            )

            else -> Column(modifier = Modifier.fillMaxWidth()) {
                comments.forEach { comment ->
                    SubmissionCommentRow(
                        comment = comment,
                        labels = labels,
                        canEdit = update != null && currentUserId != null &&
                            comment.userId == currentUserId,
                        canDelete = delete != null &&
                            ((currentUserId != null && comment.userId == currentUserId) ||
                                canModerate),
                        onEdit = {
                            editing = comment
                            editingText = comment.text
                        },
                        onDelete = {
                            deleteFailed = false
                            deleting = comment
                        },
                    )
                }
            }
        }

        if (add != null) {
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it.take(PLACE_SUBMISSION_COMMENT_MAX_LENGTH) },
                enabled = !posting,
                label = { Text(labels.commentFieldLabel) },
                placeholder = { Text(labels.commentPlaceholder) },
                supportingText = {
                    Text("${draft.length}/$PLACE_SUBMISSION_COMMENT_MAX_LENGTH")
                },
                minLines = 2,
                maxLines = 6,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(PLACE_SUBMISSION_COMMENT_FIELD_TAG),
            )
            Row(
                horizontalArrangement = Arrangement.End,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            ) {
                Button(
                    onClick = { postComment() },
                    enabled = !posting && draft.isNotBlank(),
                    modifier = Modifier.testTag(PLACE_SUBMISSION_COMMENT_ADD_TAG),
                ) {
                    if (posting) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Text(labels.commentAdd)
                }
            }
        }
    }

    editing?.let { comment ->
        AlertDialog(
            onDismissRequest = { if (!savingEdit) editing = null },
            title = { Text(labels.commentEdit) },
            text = {
                OutlinedTextField(
                    value = editingText,
                    onValueChange = {
                        editingText = it.take(PLACE_SUBMISSION_COMMENT_MAX_LENGTH)
                    },
                    enabled = !savingEdit,
                    label = { Text(labels.commentFieldLabel) },
                    supportingText = {
                        Text("${editingText.length}/$PLACE_SUBMISSION_COMMENT_MAX_LENGTH")
                    },
                    minLines = 2,
                    maxLines = 6,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(PLACE_SUBMISSION_COMMENT_EDIT_FIELD_TAG),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { saveEdit() },
                    enabled = !savingEdit && editingText.isNotBlank(),
                    modifier = Modifier.testTag(PLACE_SUBMISSION_COMMENT_EDIT_SAVE_TAG),
                ) {
                    Text(labels.commentSave)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { editing = null },
                    enabled = !savingEdit,
                ) {
                    Text(labels.commentCancel)
                }
            },
        )
    }

    deleting?.let { comment ->
        AlertDialog(
            onDismissRequest = { if (!deletingBusy) deleting = null },
            title = { Text(labels.commentDeleteTitle) },
            text = {
                Column {
                    Text(labels.commentDeleteMessage)
                    if (deleteFailed) {
                        Text(
                            text = labels.commentDeleteFailed,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { confirmDelete() },
                    enabled = !deletingBusy,
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                    modifier = Modifier.testTag(PLACE_SUBMISSION_COMMENT_DELETE_CONFIRM_TAG),
                ) {
                    Text(labels.commentDelete)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { deleting = null },
                    enabled = !deletingBusy,
                ) {
                    Text(labels.commentCancel)
                }
            },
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
private fun SubmissionCommentRow(
    comment: PlaceSubmissionCommentUi,
    labels: ManageSubmissionsLabels,
    canEdit: Boolean,
    canDelete: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val author = comment.authorName?.takeIf { it.isNotBlank() }
    val displayName = author ?: "#${comment.userId}"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .testTag(PLACE_SUBMISSION_COMMENT_ROW_TAG_PREFIX + comment.id),
    ) {
        UserAvatar(
            name = displayName,
            imageUrl = comment.authorAvatarUrl,
            textStyle = MaterialTheme.typography.labelMedium,
            size = 32.dp,
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = displayName,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = labels.date(comment.createdAt),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            SelectionContainer {
                Text(
                    text = comment.text,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            if (canEdit || canDelete) {
                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (canEdit) {
                        TextButton(
                            onClick = onEdit,
                            modifier = Modifier.testTag(
                                PLACE_SUBMISSION_COMMENT_EDIT_TAG_PREFIX + comment.id,
                            ),
                        ) {
                            Text(labels.commentEdit)
                        }
                    }
                    if (canDelete) {
                        TextButton(
                            onClick = onDelete,
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.error,
                            ),
                            modifier = Modifier.testTag(
                                PLACE_SUBMISSION_COMMENT_DELETE_TAG_PREFIX + comment.id,
                            ),
                        ) {
                            Text(labels.commentDelete)
                        }
                    }
                }
            }
        }
    }
}
