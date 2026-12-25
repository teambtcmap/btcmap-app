package org.btcmap.api

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert
import org.junit.Test

class PlaceSubmissionApiTest : ApiTestBase() {
    @Test
    fun submitPlace_postsCoordinatesAndExtraFields() = runTest {
        enqueueJson("""{"id":18108,"origin":"user"}""")

        val response = api().submitPlace(
            lat = 18.2649,
            lon = 98.5013,
            category = "cafe",
            name = "Satoshi Cafe",
            address = "1 Main St",
            website = "https://example.com",
            description = "Great coffee",
        )

        val request = takeRequest()
        Assert.assertEquals("POST", request.method)
        Assert.assertEquals("/v4/place-submissions", request.url.encodedPath)
        Assert.assertEquals(
            """{"lat":18.2649,"lon":98.5013,"category":"cafe","name":"Satoshi Cafe","extra_fields":{"origin":"$userAgent","address":"1 Main St","website":"https://example.com","description":"Great coffee"}}""",
            request.jsonBody(),
        )
        Assert.assertEquals(18108L, response.id)
    }

    @Test
    fun submitPlace_sendsOriginWhenExtraFieldsBlank() = runTest {
        enqueueJson("""{"id":18109,"origin":"user"}""")

        api().submitPlace(
            lat = 1.0,
            lon = 2.0,
            category = "cafe",
            name = "Satoshi Cafe",
            address = "  ",
            website = null,
            description = null,
        )

        val request = takeRequest()
        Assert.assertEquals(
            """{"lat":1.0,"lon":2.0,"category":"cafe","name":"Satoshi Cafe","extra_fields":{"origin":"$userAgent"}}""",
            request.jsonBody(),
        )
    }

    @Test
    fun getOpenPlaceSubmissions_parsesTheOpenListAndSendsFilterParameters() = runTest {
        enqueueJson(
            """
            [
                {
                    "id": 18108,
                    "origin": "square",
                    "external_id": "LV1",
                    "lat": 40.0429202,
                    "lon": -76.3631632,
                    "category": "beauty_and_barber_shops",
                    "name": "Vibrissae LLC",
                    "extra_fields": {},
                    "ticket_url": "https://gitea.btcmap.org/teambtcmap/btcmap-data/issues/24272",
                    "revoked": false,
                    "submitted_by": 7,
                    "created_at": "2026-08-25T02:25:35.917Z",
                    "updated_at": "2026-08-25T02:35:01.334Z"
                }
            ]
            """.trimIndent()
        )

        val submissions = api().getOpenPlaceSubmissions(
            source = "square",
            days = 7,
            areaIds = listOf(2L, 1L),
        )

        val request = takeRequest()
        Assert.assertEquals("GET", request.method)
        Assert.assertEquals("/v4/place-submissions", request.url.encodedPath)
        Assert.assertEquals("square", request.url.queryParameter("source"))
        Assert.assertEquals("7", request.url.queryParameter("days"))
        Assert.assertEquals("1,2", request.url.queryParameter("areas"))
        Assert.assertEquals("false", request.url.queryParameter("revoked"))
        Assert.assertEquals(1, submissions.size)
        Assert.assertEquals("Vibrissae LLC", submissions[0].name)
        Assert.assertEquals("square", submissions[0].origin)
        Assert.assertEquals("LV1", submissions[0].externalId)
        Assert.assertEquals(
            "https://gitea.btcmap.org/teambtcmap/btcmap-data/issues/24272",
            submissions[0].ticketUrl,
        )
    }

    @Test
    fun getOpenPlaceSubmissions_omitsOffFiltersAndDropsClosedOrDeletedRows() = runTest {
        enqueueJson(
            """
            [
                {
                    "id": 1,
                    "origin": "user",
                    "external_id": "a",
                    "lat": 1.0,
                    "lon": 2.0,
                    "category": "cafe",
                    "name": "Open",
                    "extra_fields": {},
                    "revoked": false,
                    "created_at": "2026-08-25T02:25:35.917Z",
                    "updated_at": "2026-08-25T02:35:01.334Z"
                },
                {
                    "id": 2,
                    "origin": "user",
                    "external_id": "b",
                    "lat": 1.0,
                    "lon": 2.0,
                    "category": "cafe",
                    "name": "Closed",
                    "extra_fields": {},
                    "revoked": false,
                    "created_at": "2026-08-25T02:25:35.917Z",
                    "updated_at": "2026-08-25T02:35:01.334Z",
                    "closed_at": "2026-08-26T02:25:35.917Z"
                },
                {
                    "id": 3,
                    "origin": "user",
                    "external_id": "c",
                    "lat": 1.0,
                    "lon": 2.0,
                    "category": "cafe",
                    "name": "Deleted",
                    "extra_fields": {},
                    "revoked": false,
                    "created_at": "2026-08-25T02:25:35.917Z",
                    "updated_at": "2026-08-25T02:35:01.334Z",
                    "deleted_at": "2026-08-26T02:25:35.917Z"
                }
            ]
            """.trimIndent()
        )

        val submissions = api().getOpenPlaceSubmissions()

        val request = takeRequest()
        Assert.assertEquals("/v4/place-submissions", request.url.encodedPath)
        Assert.assertNull(request.url.queryParameter("source"))
        Assert.assertNull(request.url.queryParameter("days"))
        Assert.assertNull(request.url.queryParameter("areas"))
        Assert.assertEquals("false", request.url.queryParameter("revoked"))
        Assert.assertEquals(listOf(1L), submissions.map { it.id })
    }

    @Test
    fun getPlaceSubmissions_omitsRevokedFilterAndParsesRevocationState() = runTest {
        enqueueJson(
            """
            [
                {
                    "id": 1,
                    "origin": "user",
                    "external_id": "a",
                    "lat": 1.0,
                    "lon": 2.0,
                    "category": "cafe",
                    "name": "Open",
                    "extra_fields": {},
                    "revoked": false,
                    "revocation_processed": false,
                    "created_at": "2026-08-25T02:25:35.917Z",
                    "updated_at": "2026-08-25T02:25:35.917Z"
                },
                {
                    "id": 2,
                    "origin": "user",
                    "external_id": "b",
                    "lat": 1.0,
                    "lon": 2.0,
                    "category": "cafe",
                    "name": "Pending revocation",
                    "extra_fields": {},
                    "revoked": true,
                    "revocation_processed": false,
                    "created_at": "2026-08-25T02:25:35.917Z",
                    "updated_at": "2026-08-25T02:25:35.917Z"
                },
                {
                    "id": 3,
                    "origin": "user",
                    "external_id": "c",
                    "lat": 1.0,
                    "lon": 2.0,
                    "category": "cafe",
                    "name": "Closed",
                    "extra_fields": {},
                    "revoked": false,
                    "revocation_processed": false,
                    "created_at": "2026-08-25T02:25:35.917Z",
                    "updated_at": "2026-08-25T02:25:35.917Z",
                    "closed_at": "2026-08-26T02:25:35.917Z"
                }
            ]
            """.trimIndent()
        )

        val submissions = api().getPlaceSubmissions(
            source = "user",
            days = 30,
            areaIds = listOf(1L),
        )

        val request = takeRequest()
        Assert.assertEquals("/v4/place-submissions", request.url.encodedPath)
        Assert.assertEquals("user", request.url.queryParameter("source"))
        Assert.assertEquals("30", request.url.queryParameter("days"))
        Assert.assertEquals("1", request.url.queryParameter("areas"))
        Assert.assertNull(request.url.queryParameter("revoked"))
        Assert.assertEquals(listOf(1L, 2L, 3L), submissions.map { it.id })
        Assert.assertTrue(submissions[1].revoked)
        Assert.assertFalse(submissions[1].revocationProcessed)
        Assert.assertEquals("2026-08-26T02:25:35.917Z", submissions[2].closedAt)
    }

    @Test
    fun updatePlaceSubmission_patchesRevocationProcessedAndOsmId() = runTest {
        enqueueJson(
            """
            {
                "id": 18108,
                "origin": "square",
                "external_id": "LV1",
                "lat": 1.0,
                "lon": 2.0,
                "category": "cafe",
                "name": "Cafe",
                "extra_fields": {},
                "revoked": true,
                "revocation_processed": true,
                "osm_id": "node:333",
                "created_at": "2026-08-25T02:25:35.917Z",
                "updated_at": "2026-08-25T02:35:01.334Z"
            }
            """.trimIndent()
        )

        val updated = api().updatePlaceSubmission(
            id = 18108,
            revocationProcessed = true,
            osmId = "node:333",
        )

        val request = takeRequest()
        Assert.assertEquals("PATCH", request.method)
        Assert.assertEquals("/v4/place-submissions/18108", request.url.encodedPath)
        Assert.assertEquals(
            """{"revocation_processed":true,"osm_id":"node:333"}""",
            request.jsonBody(),
        )
        Assert.assertTrue(updated.revocationProcessed)
        Assert.assertEquals("node:333", updated.osmId)
    }

    @Test
    fun updatePlaceSubmission_clearsOsmIdWithExplicitNull() = runTest {
        enqueueJson(
            """
            {
                "id": 18108,
                "origin": "square",
                "external_id": "LV1",
                "lat": 1.0,
                "lon": 2.0,
                "category": "cafe",
                "name": "Cafe",
                "extra_fields": {},
                "revoked": false,
                "revocation_processed": false,
                "created_at": "2026-08-25T02:25:35.917Z",
                "updated_at": "2026-08-25T02:35:01.334Z"
            }
            """.trimIndent()
        )

        val updated = api().updatePlaceSubmission(id = 18108, clearOsmId = true)

        val request = takeRequest()
        Assert.assertEquals("PATCH", request.method)
        Assert.assertEquals("/v4/place-submissions/18108", request.url.encodedPath)
        Assert.assertEquals("""{"osm_id":null}""", request.jsonBody())
        Assert.assertNull(updated.osmId)
    }

    @Test
    fun getMyPlaceSubmissions_parsesAllStatesAndOptionalFields() = runTest {
        enqueueJson(
            """
            [
                {
                    "id": 18108,
                    "origin": "user",
                    "external_id": "abc",
                    "lat": 18.2649,
                    "lon": 98.5013,
                    "category": "cafe",
                    "name": "Satoshi Cafe",
                    "extra_fields": {"address": "1 Main St"},
                    "ticket_url": "https://gitea.btcmap.org/teambtcmap/btcmap-data/issues/24272",
                    "revoked": false,
                    "revocation_processed": true,
                    "osm_id": "node:333",
                    "submitted_by": 7,
                    "created_at": "2026-08-25T02:25:35.917Z",
                    "updated_at": "2026-08-25T02:35:01.334Z"
                },
                {
                    "id": 18107,
                    "origin": "user",
                    "external_id": "def",
                    "lat": 1.0,
                    "lon": 2.0,
                    "category": "restaurant",
                    "name": "Closed Place",
                    "extra_fields": {},
                    "revoked": true,
                    "created_at": "2026-08-20T02:25:35.917Z",
                    "updated_at": "2026-08-21T02:25:35.917Z",
                    "closed_at": "2026-08-21T02:25:35.917Z",
                    "deleted_at": "2026-08-22T02:25:35.917Z"
                }
            ]
            """.trimIndent()
        )

        val submissions = api().getMyPlaceSubmissions()

        val request = takeRequest()
        Assert.assertEquals("GET", request.method)
        Assert.assertEquals("/v4/users/me/place-submissions", request.url.encodedPath)
        Assert.assertEquals(2, submissions.size)

        val open = submissions[0]
        Assert.assertEquals(18108L, open.id)
        Assert.assertEquals("user", open.origin)
        Assert.assertEquals("abc", open.externalId)
        Assert.assertEquals(18.2649, open.lat, 0.0)
        Assert.assertEquals(98.5013, open.lon, 0.0)
        Assert.assertEquals("cafe", open.category)
        Assert.assertEquals("Satoshi Cafe", open.name)
        Assert.assertEquals("1 Main St", open.extraFields["address"]?.jsonPrimitive?.content)
        Assert.assertEquals(
            "https://gitea.btcmap.org/teambtcmap/btcmap-data/issues/24272",
            open.ticketUrl,
        )
        Assert.assertFalse(open.revoked)
        Assert.assertTrue(open.revocationProcessed)
        Assert.assertEquals("node:333", open.osmId)
        Assert.assertEquals(7L, open.submittedBy)
        Assert.assertNull(open.closedAt)
        Assert.assertNull(open.deletedAt)

        val revoked = submissions[1]
        Assert.assertTrue(revoked.revoked)
        Assert.assertFalse(revoked.revocationProcessed)
        Assert.assertEquals("2026-08-21T02:25:35.917Z", revoked.closedAt)
        Assert.assertEquals("2026-08-22T02:25:35.917Z", revoked.deletedAt)
        Assert.assertNull(revoked.submittedBy)
        Assert.assertNull(revoked.ticketUrl)
    }

    @Test
    fun getPlaceSubmissionComments_parsesTheListOldestFirst() = runTest {
        enqueueJson(
            """
            [
                {
                    "id": 1,
                    "place_submission_id": 18108,
                    "user_id": 7,
                    "text": "I verified this address on the map.",
                    "created_at": "2026-08-25T02:30:00.000Z",
                    "updated_at": "2026-08-25T02:30:00.000Z"
                },
                {
                    "id": 2,
                    "place_submission_id": 18108,
                    "user_id": 8,
                    "text": "Deleted comment",
                    "created_at": "2026-08-25T02:31:00.000Z",
                    "updated_at": "2026-08-25T02:31:00.000Z",
                    "deleted_at": "2026-08-25T02:32:00.000Z"
                }
            ]
            """.trimIndent(),
        )

        val comments = api().getPlaceSubmissionComments(18108)

        val request = takeRequest()
        Assert.assertEquals("GET", request.method)
        Assert.assertEquals("/v4/place-submissions/18108/comments", request.url.encodedPath)
        Assert.assertEquals(2, comments.size)
        Assert.assertEquals(1L, comments[0].id)
        Assert.assertEquals(18108L, comments[0].placeSubmissionId)
        Assert.assertEquals(7L, comments[0].userId)
        Assert.assertEquals("I verified this address on the map.", comments[0].text)
        Assert.assertNull(comments[0].deletedAt)
        Assert.assertEquals("2026-08-25T02:32:00.000Z", comments[1].deletedAt)
    }

    @Test
    fun addPlaceSubmissionComment_postsTheCommentBody() = runTest {
        enqueueJson(
            """
            {
                "id": 1,
                "place_submission_id": 18108,
                "user_id": 7,
                "text": "Looks good to me",
                "created_at": "2026-08-25T02:30:00.000Z",
                "updated_at": "2026-08-25T02:30:00.000Z"
            }
            """.trimIndent(),
        )

        val comment = api().addPlaceSubmissionComment(18108, "Looks good to me")

        val request = takeRequest()
        Assert.assertEquals("POST", request.method)
        Assert.assertEquals("/v4/place-submissions/18108/comments", request.url.encodedPath)
        Assert.assertEquals("""{"comment":"Looks good to me"}""", request.jsonBody())
        Assert.assertEquals("Looks good to me", comment.text)
        Assert.assertEquals(7L, comment.userId)
    }

    @Test
    fun updatePlaceSubmissionComment_patchesTheExistingComment() = runTest {
        enqueueJson(
            """
            {
                "id": 1,
                "place_submission_id": 18108,
                "user_id": 7,
                "text": "Updated comment",
                "created_at": "2026-08-25T02:30:00.000Z",
                "updated_at": "2026-08-25T02:35:00.000Z"
            }
            """.trimIndent(),
        )

        val comment = api().updatePlaceSubmissionComment(18108, 1, "Updated comment")

        val request = takeRequest()
        Assert.assertEquals("PATCH", request.method)
        Assert.assertEquals("/v4/place-submissions/18108/comments/1", request.url.encodedPath)
        Assert.assertEquals("""{"comment":"Updated comment"}""", request.jsonBody())
        Assert.assertEquals("Updated comment", comment.text)
    }

    @Test
    fun deletePlaceSubmissionComment_deletesAndReturnsTheComment() = runTest {
        enqueueJson(
            """
            {
                "id": 1,
                "place_submission_id": 18108,
                "user_id": 7,
                "text": "Bye",
                "created_at": "2026-08-25T02:30:00.000Z",
                "updated_at": "2026-08-25T02:35:00.000Z",
                "deleted_at": "2026-08-25T02:36:00.000Z"
            }
            """.trimIndent(),
        )

        val comment = api().deletePlaceSubmissionComment(18108, 1)

        val request = takeRequest()
        Assert.assertEquals("DELETE", request.method)
        Assert.assertEquals("/v4/place-submissions/18108/comments/1", request.url.encodedPath)
        Assert.assertEquals("2026-08-25T02:36:00.000Z", comment.deletedAt)
    }
}
