package com.hfad.atomgit.data.remote.error

import com.hfad.atomgit.data.remote.auth.MissingTokenException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerializationException
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.EOFException
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ProtocolException
import java.net.SocketException
import java.net.SocketTimeoutException
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLPeerUnverifiedException

class ApiReadRetryTest {
    @Test
    fun successfulReadRunsOnce() = runTest {
        var calls = 0
        val result = apiCall {
            calls++
            "loaded"
        }
        assertEquals(ApiResult.Success("loaded"), result)
        assertEquals(1, calls)
    }

    @Test
    fun transientNetworkFailuresRetryOnceAndReturnSuccessfulResponse() = runTest {
        val errors = listOf(
            SocketException("Software caused connection abort"),
            SocketTimeoutException("timeout"),
            EOFException("connection closed"),
        )
        for (error in errors) {
            var calls = 0
            val result = apiCall {
                calls++
                if (calls == 1) throw error
                "loaded"
            }
            assertEquals(ApiResult.Success("loaded"), result)
            assertEquals(2, calls)
        }
    }

    @Test
    fun repeatedNetworkFailureStopsAfterSecondAttempt() = runTest {
        var calls = 0
        val result = apiCall<Unit> {
            calls++
            throw IOException("offline")
        }
        assertEquals(ApiResult.Failure(ApiError.Network), result)
        assertEquals(2, calls)
    }

    @Test
    fun failureOnSecondAttemptIsReportedAsItsOwnError() = runTest {
        var calls = 0
        val result = apiCall<Unit> {
            calls++
            if (calls == 1) throw SocketException("reset")
            throw SerializationException("bad response")
        }
        assertEquals(ApiResult.Failure(ApiError.Parse), result)
        assertEquals(2, calls)
    }

    @Test
    fun httpErrorsAreReportedWithoutAutomaticRetry() = runTest {
        for (status in listOf(401, 403, 404, 429, 500, 503)) {
            var calls = 0
            val error = HttpException(Response.error<Unit>(status, "{}".toResponseBody()))
            val result = apiCall<Unit> {
                calls++
                throw error
            }
            assertEquals(ApiResult.Failure(error.toApiError()), result)
            assertEquals(1, calls)
        }
    }

    @Test
    fun parsingAuthenticationAndPermanentConnectionErrorsAreNotRetried() = runTest {
        val errors = listOf(
            SerializationException("bad json"),
            EmptyResponseBodyException(),
            MissingTokenException(),
            ProtocolException("bad protocol"),
            SSLHandshakeException("invalid certificate"),
            SSLPeerUnverifiedException("unverified peer"),
            InterruptedIOException("interrupted"),
        )
        for (error in errors) {
            var calls = 0
            val result = apiCall<Unit> {
                calls++
                throw error
            }
            assertEquals(ApiResult.Failure(error.toApiError()), result)
            assertEquals(1, calls)
        }
    }

    @Test
    fun cancellationPropagatesWithoutRetry() = runTest {
        var calls = 0
        val job = launch {
            apiCall<Unit> {
                calls++
                throw CancellationException("cancelled")
            }
        }
        job.join()
        assertTrue(job.isCancelled)
        assertEquals(1, calls)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun cancellationDuringRetryDelayPreventsAnotherRequest() = runTest {
        var calls = 0
        val job = launch {
            apiCall<Unit> {
                calls++
                throw SocketException("reset")
            }
        }
        runCurrent()
        assertEquals(1, calls)
        job.cancelAndJoin()
        assertEquals(1, calls)
    }

    @Test
    fun writeFailureIsUncertainAfterSingleAttempt() = runTest {
        var calls = 0
        val result = apiWriteCall<Unit> {
            calls++
            throw SocketException("reset")
        }
        assertEquals(ApiResult.Failure(ApiError.WriteUncertain), result)
        assertEquals(1, calls)
    }
}
