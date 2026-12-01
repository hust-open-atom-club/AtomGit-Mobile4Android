package com.hfad.atomgit.data.remote.error

import kotlinx.coroutines.test.runTest
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.concurrent.TimeUnit

class ReadConnectionRecoveryListenerTest {
    @Test
    fun readFailureClearsOtherIdleConnectionsBeforeRetry() = runTest {
        withConnections { server, client, pool ->
            server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST))
            server.enqueue(MockResponse().setBody("loaded"))

            val result = apiCall {
                client.newCall(Request.Builder().url(server.url("/events")).build())
                    .execute().use { it.body!!.string() }
            }

            assertEquals(ApiResult.Success("loaded"), result)
            assertEquals(4, server.requestCount)
            repeat(3) { server.takeRequest(2, TimeUnit.SECONDS) }
            assertEquals(0, server.takeRequest(2, TimeUnit.SECONDS)!!.sequenceNumber)
            assertEquals(1, pool.idleConnectionCount())
        }
    }

    @Test
    fun writeFailureDoesNotRetryOrClearOtherIdleConnections() = runTest {
        withConnections { server, client, pool ->
            server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST))

            val result = apiWriteCall {
                val request = Request.Builder().url(server.url("/comments"))
                    .post("comment".toRequestBody()).build()
                client.newCall(request).execute().use { it.body!!.string() }
            }

            assertEquals(ApiResult.Failure(ApiError.WriteUncertain), result)
            assertEquals(3, server.requestCount)
            assertEquals(1, pool.idleConnectionCount())
        }
    }

    private suspend fun withConnections(
        block: suspend (MockWebServer, OkHttpClient, ConnectionPool) -> Unit,
    ) {
        MockWebServer().use { server ->
            val pool = ConnectionPool()
            val client = OkHttpClient.Builder()
                .connectionPool(pool)
                .retryOnConnectionFailure(false)
                .readTimeout(2, TimeUnit.SECONDS)
                .eventListenerFactory { ReadConnectionRecoveryListener(pool) }
                .build()
            try {
                repeat(2) { server.enqueue(MockResponse().setBody("warm")) }
                val request = Request.Builder().url(server.url("/warm")).build()
                client.newCall(request).execute().use { first ->
                    client.newCall(request).execute().use { second ->
                        assertEquals("warm", first.body!!.string())
                        assertEquals("warm", second.body!!.string())
                    }
                }
                assertEquals(2, pool.idleConnectionCount())
                block(server, client, pool)
            } finally {
                pool.evictAll()
                client.dispatcher.executorService.shutdownNow()
            }
        }
    }
}
