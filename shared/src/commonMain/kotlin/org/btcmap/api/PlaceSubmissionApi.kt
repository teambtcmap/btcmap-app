package org.btcmap.api

import io.ktor.http.HttpMethod
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.btcmap.util.toJsonArray
import org.btcmap.util.toJsonObject

data class SubmitPlaceResponse(
    val id: Long,
)

/**
 * A place submitted for review. Unlike a synced place it carries no OSM id:
 * reviewers merge it later, so its state is read from [revoked], [closedAt]
 * and [deletedAt]. [ticketUrl] links to the review issue when one exists.
 */
data class PlaceSubmission(
    val id: Long,
    val origin: String,
    val externalId: String,
    val lat: Double,
    val lon: Double,
    val category: String,
    val name: String,
    val extraFields: JsonObject,
    val ticketUrl: String?,
    val revoked: Boolean,
    val revocationProcessed: Boolean,
    val submittedBy: Long?,
    val createdAt: String,
    val updatedAt: String,
    val closedAt: String?,
    val deletedAt: String?,
    val osmId: String? = null,
)

/**
 * Lists place submissions across all review states, newest updated first. The
 * public endpoint filters server-side: [source] narrows the list to one origin
 * such as `user`, [days] keeps submissions created within that many days,
 * [areaIds] keeps submissions inside any of the areas, and [revoked] filters by
 * revocation state.
 */
suspend fun Api.getPlaceSubmissions(
    source: String? = null,
    days: Int? = null,
    areaIds: Collection<Long> = emptyList(),
    revoked: Boolean? = null,
): List<PlaceSubmission> {
    val url = buildUrl("v4", "place-submissions") {
        source?.takeIf { it.isNotBlank() }?.let { parameters.append("source", it) }
        days?.let { parameters.append("days", it.toString()) }
        revoked?.let { parameters.append("revoked", it.toString()) }
        if (areaIds.isNotEmpty()) {
            parameters.append("areas", areaIds.sorted().joinToString(","))
        }
    }

    return call(HttpMethod.Get, url) { body ->
        body.toJsonArray().map { it.toPlaceSubmission() }
    }
}

/**
 * Lists open, non-revoked place submissions, newest updated first, across all
 * origins. Revoked rows are excluded by the endpoint; closed and soft-deleted
 * rows are dropped here because the endpoint has no open-state filter.
 */
suspend fun Api.getOpenPlaceSubmissions(
    source: String? = null,
    days: Int? = null,
    areaIds: Collection<Long> = emptyList(),
): List<PlaceSubmission> = getPlaceSubmissions(
    source = source,
    days = days,
    areaIds = areaIds,
    revoked = false,
).filter { it.closedAt == null && it.deletedAt == null }

/**
 * Lists every non-deleted place submission created by the authenticated user,
 * newest first, across all review states. Requires the stored session token.
 */
suspend fun Api.getMyPlaceSubmissions(): List<PlaceSubmission> {
    val url = buildUrl("v4", "users", "me", "place-submissions")

    return call(HttpMethod.Get, url) { body ->
        body.toJsonArray().map { it.toPlaceSubmission() }
    }
}

private fun JsonObject.toPlaceSubmission(): PlaceSubmission = PlaceSubmission(
    id = long("id"),
    origin = string("origin"),
    externalId = string("external_id"),
    lat = double("lat"),
    lon = double("lon"),
    category = string("category"),
    name = string("name"),
    extraFields = objectOrNull("extra_fields") ?: JsonObject(emptyMap()),
    ticketUrl = nonBlankStringOrNull("ticket_url"),
    revoked = boolean("revoked"),
    revocationProcessed = booleanOrNull("revocation_processed") ?: false,
    submittedBy = longOrNull("submitted_by"),
    createdAt = string("created_at"),
    updatedAt = string("updated_at"),
    closedAt = nonBlankStringOrNull("closed_at"),
    deletedAt = nonBlankStringOrNull("deleted_at"),
    osmId = nonBlankStringOrNull("osm_id"),
)

/**
 * Partially updates a place submission (`PATCH /v4/place-submissions/{id}`).
 * Only the fields passed are sent: [revocationProcessed] sets the revocation
 * flag, while [osmId] sets a linked OSM element and [clearOsmId] sends an
 * explicit null to clear it. Restricted to admins and roots; returns the
 * updated submission.
 */
suspend fun Api.updatePlaceSubmission(
    id: Long,
    revocationProcessed: Boolean? = null,
    osmId: String? = null,
    clearOsmId: Boolean = false,
): PlaceSubmission {
    val url = buildUrl("v4", "place-submissions", "$id")

    val req = buildJsonObject {
        revocationProcessed?.let { put("revocation_processed", it) }
        when {
            clearOsmId -> put("osm_id", JsonNull)
            osmId != null -> put("osm_id", osmId)
        }
    }

    return call(HttpMethod.Patch, url, body = req) { body ->
        body.toJsonObject().toPlaceSubmission()
    }
}

suspend fun Api.submitPlace(
    lat: Double,
    lon: Double,
    category: String,
    name: String,
    address: String?,
    website: String?,
    description: String?,
): SubmitPlaceResponse {
    val url = buildUrl("v4", "place-submissions")

    val req = buildJsonObject {
        put("lat", lat)
        put("lon", lon)
        put("category", category)
        put("name", name)
        val extra = buildJsonObject {
            put("origin", userAgent)
            address?.takeIf { it.isNotBlank() }?.let { put("address", it) }
            website?.takeIf { it.isNotBlank() }?.let { put("website", it) }
            description?.takeIf { it.isNotBlank() }?.let { put("description", it) }
        }
        put("extra_fields", extra)
    }

    return call(HttpMethod.Post, url, body = req) { body ->
        SubmitPlaceResponse(id = body.toJsonObject().long("id"))
    }
}
