package com.hfad.atomgit.data.remote.api

import com.hfad.atomgit.data.remote.RemoteTestFixture
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.SocketPolicy
import org.junit.Assert.assertEquals
import org.junit.Test

class CurrentUserApiTest {
    @Test
    fun currentUserRetriesConnectionAbort() = runTest {
        val fixture = RemoteTestFixture()
        try {
            fixture.tokenProvider.setToken("test-pat")
            fixture.server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST))
            fixture.server.enqueue(
                MockResponse().setResponseCode(200).setBody("""{"id":"acct-1","login":"alice"}"""),
            )

            val user = RetrofitCurrentUserApi(fixture.v5Service()).currentUser()

            assertEquals("alice", user.login)
            assertEquals(2, fixture.server.requestCount)
            repeat(2) { assertEquals("/api/v5/user", fixture.server.takeRequest().path) }
        } finally {
            fixture.close()
        }
    }
}
