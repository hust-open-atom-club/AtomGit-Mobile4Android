package com.hfad.atomgit.data.repository

import com.hfad.atomgit.data.model.FeedPullRef
import com.hfad.atomgit.data.model.FeedPullSummary
import com.hfad.atomgit.data.remote.RemoteTestFixture
import com.hfad.atomgit.data.remote.error.ApiError
import com.hfad.atomgit.data.remote.error.ApiResult
import com.hfad.atomgit.data.session.CurrentAccountSource
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class FeedRepositoryTest {

    private lateinit var fixture: RemoteTestFixture
    private lateinit var accountSource: CurrentAccountSource
    private lateinit var repository: FeedRepository

    @Before
    fun setUp() {
        fixture = RemoteTestFixture()
        fixture.tokenProvider.setToken("test-pat")
        accountSource = CurrentAccountSource()
        accountSource.set(id = "acct-1", login = "alice")
        repository = DefaultFeedRepository(
            api = fixture.v5Service(),
            accountSource = accountSource,
        )
    }

    @After
    fun tearDown() {
        fixture.close()
    }

    @Test
    fun pullSummaryUsesMergeTimeAndBranchRefsFromThePullEndpoint() = runTest {
        fixture.server.enqueue(MockResponse().setBody(
            """{"number":1,"state":"closed","merged_at":"2026-11-27T10:00:00Z","head":{"ref":"feature/feed"},"base":{"ref":"main"}}""",
        ))

        val summary = repository.getPullSummary(FeedPullRef("alice", "demo", 1))

        assertEquals(FeedPullSummary("merged", "feature/feed", "main"), summary)
        assertEquals("/api/v5/repos/alice/demo/pulls/1", fixture.server.takeRequest().path)
    }

    @Test
    fun approvedButOpenPullIsNotShownAsMerged() = runTest {
        fixture.server.enqueue(MockResponse().setBody(
            """{"number":1,"state":"open","merged_at":null,"assignees":[{"accept":true}],"head":{"ref":"feature/feed"},"base":{"ref":"main"}}""",
        ))
        assertEquals(
            FeedPullSummary("open", "feature/feed", "main"),
            repository.getPullSummary(FeedPullRef("alice", "demo", 1)),
        )
    }

    @Test
    fun missingPullFieldsDoNotCreateInventedStatusOrBranches() = runTest {
        fixture.server.enqueue(MockResponse().setBody("""{"number":1,"head":{"ref":" "}}"""))
        assertNull(repository.getPullSummary(FeedPullRef("alice", "demo", 1)))
    }

    @Test
    fun unavailablePullSummaryDoesNotPreventLoadingActivity() = runTest {
        fixture.server.enqueue(MockResponse().setResponseCode(403).setBody("{}"))
        assertNull(repository.getPullSummary(FeedPullRef("alice", "demo", 1)))
        fixture.server.enqueue(MockResponse().setBody("""{"events":{},"next":null}"""))
        assertTrue(repository.listMyEvents().valueOrFail().items.isEmpty())
    }

    @Test
    fun pullSummaryWithoutAccountDoesNotSendARequest() = runTest {
        accountSource.clear()
        assertNull(repository.getPullSummary(FeedPullRef("alice", "demo", 1)))
        assertEquals(0, fixture.server.requestCount)
    }

    @Test
    fun listMyEvents_withoutAccount_returnsUnauthorizedWithoutRequest() = runTest {
        accountSource.clear()

        val result = repository.listMyEvents(next = null)

        assertEquals(ApiResult.Failure(ApiError.Unauthorized), result)
        assertEquals(0, fixture.server.requestCount)
    }

    @Test
    fun listMyEvents_flattensDateGroupsNewestFirstAndReturnsNext() = runTest {
        fixture.server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "events": {
                        "2026-10-16": [
                          {
                            "action": 1,
                            "action_name": "opened",
                            "created_at": "2026-10-16T10:00:00.000Z",
                            "project_id": 1,
                            "project_name": "alice/old"
                          }
                        ],
                        "2026-10-17": [
                          {
                            "action": 2,
                            "action_name": "commented",
                            "created_at": "2026-10-17T11:00:00.000Z",
                            "project_id": 2,
                            "project_name": "alice/new",
                            "note": {
                              "id": 9,
                              "noteable_type": "Issue",
                              "noteable_iid": 2
                            },
                            "_links": {
                              "action_type": "https://atomgit.com/alice/new/issues/2"
                            }
                          }
                        ]
                      },
                      "next": "2026-10-16T09:00:00.000Z"
                    }
                    """.trimIndent(),
                ),
        )

        val page = repository.listMyEvents(next = null).valueOrFail()

        assertEquals(2, page.items.size)
        assertEquals("2026-10-17T11:00:00.000Z", page.items[0].createdAt)
        assertEquals("Issue", page.items[0].noteableType)
        assertEquals(2, page.items[0].noteableIid)
        assertEquals("https://atomgit.com/alice/new/issues/2", page.items[0].actionUrl)
        assertEquals("2026-10-16T10:00:00.000Z", page.items[1].createdAt)
        assertEquals("2026-10-16T09:00:00.000Z", page.next)
        assertTrue(page.items[0].dedupeKey.contains("9"))

        val recorded = fixture.server.takeRequest()
        assertEquals("/api/v5/users/alice/events", recorded.path)
    }

    @Test
    fun listMyEvents_passesNextCursor() = runTest {
        fixture.server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"events":{},"next":null}"""),
        )

        val page = repository.listMyEvents(next = "2026-10-16T09:00:00.000Z").valueOrFail()

        assertTrue(page.items.isEmpty())
        assertNull(page.next)
        val recorded = fixture.server.takeRequest()
        assertEquals(
            "/api/v5/users/alice/events?next=2026-10-16T09%3A00%3A00.000Z",
            recorded.path,
        )
    }

    @Test
    fun listMyEvents_serverErrorMapsToServer() = runTest {
        fixture.server.enqueue(
            MockResponse()
                .setResponseCode(500)
                .setBody("""{"message":"boom"}"""),
        )

        val result = repository.listMyEvents(next = null)

        assertEquals(ApiResult.Failure(ApiError.Server(500, "boom")), result)
    }

    @Test
    fun listRepoEvents_acceptsBooleanPaginationAndPreservesEventContent() = runTest {
        fixture.server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "events": [{
                    "action": 6,
                    "action_name": "commented on",
                    "author": {"id": 123, "username": "alice", "name": "Alice"},
                    "created_at": "2026-11-24T14:05:09.973Z",
                    "project_id": 7,
                    "project_name": "alice/demo",
                    "target_title": "事项标题",
                    "title": "备用标题",
                    "note": {"id": 9, "body": "评论正文", "noteable_type": "Issue", "noteable_iid": 5},
                    "_links": {
                      "project": "https://atomgit.com/alice/demo",
                      "action_type": "https://atomgit.com/alice/demo/issues/5#note_9"
                    }
                  }],
                  "has_next_page": false
                }
                """.trimIndent(),
            ),
        )

        val page = repository.listRepoEvents("alice", "demo", page = 1, perPage = 20).valueOrFail()

        assertFalse(page.hasNextPage)
        val event = page.items.single()
        assertEquals("Alice", event.authorName)
        assertEquals("评论正文", event.noteBody)
        assertEquals("事项标题", event.title)
        assertEquals(5, event.noteableIid)
        assertEquals("https://atomgit.com/alice/demo/issues/5#note_9", event.actionUrl)
    }

    @Test
    fun listRepoEvents_booleanTrueAllowsLoadingNextPage() = runTest {
        fixture.server.enqueue(
            MockResponse().setResponseCode(200).setBody("""{"events":[],"has_next_page":true}"""),
        )

        val page = repository.listRepoEvents("alice", "demo", page = 1, perPage = 20).valueOrFail()

        assertTrue(page.hasNextPage)
    }

    @Test
    fun listMyEvents_readsTargetTitleForIssueActivities() = runTest {
        fixture.server.enqueue(MockResponse().setBody(
            """{"events":{"2026-11-24":[{"action_name":"opened","target_title":"Issue 标题","target_type":"Issue","target_iid":5,"title":"备用标题"}]},"next":null}""",
        ))
        val event = repository.listMyEvents().valueOrFail().items.single()
        assertEquals("Issue 标题", event.title)
    }

    @Test
    fun listMyEvents_blankTargetTitlePreservesLegacyTitle() = runTest {
        fixture.server.enqueue(MockResponse().setBody(
            """{"events":{"2026-11-24":[{"target_title":" ","title":"原有标题"}]},"next":null}""",
        ))
        assertEquals("原有标题", repository.listMyEvents().valueOrFail().items.single().title)
    }

    @Test
    fun listRepoEvents_mapsHasNextPage() = runTest {
        fixture.server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "events": [
                        {
                          "action": 3,
                          "action_name": "push",
                          "created_at": "2026-10-17T12:00:00.000Z",
                          "project_id": 7,
                          "title": "pushed to main"
                        }
                      ],
                      "has_next_page": 1
                    }
                    """.trimIndent(),
                ),
        )

        val page = repository.listRepoEvents(
            owner = "alice",
            repo = "demo",
            page = 1,
            perPage = 20,
        ).valueOrFail()

        assertEquals(1, page.items.size)
        assertTrue(page.hasNextPage)
        assertEquals("push", page.items.single().actionName)
        assertEquals("pushed to main", page.items.single().title)

        fixture.server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"events":[],"has_next_page":0}"""),
        )
        val empty = repository.listRepoEvents("alice", "demo", page = 2, perPage = 20)
            .valueOrFail()
        assertTrue(empty.items.isEmpty())
        assertFalse(empty.hasNextPage)

        val first = fixture.server.takeRequest()
        assertEquals("/api/v5/repos/alice/demo/events?page=1&per_page=20", first.path)
    }
}

private fun <T> ApiResult<T>.valueOrFail(): T = when (this) {
    is ApiResult.Success -> value
    is ApiResult.Failure -> throw AssertionError("expected success but was $error")
}
