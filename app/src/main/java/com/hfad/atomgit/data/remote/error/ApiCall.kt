package com.hfad.atomgit.data.remote.error

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ProtocolException
import java.net.SocketTimeoutException
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLPeerUnverifiedException
import kotlin.time.Duration.Companion.milliseconds

private const val ReadRetryDelayMillis = 300L

/** 2xx 但响应体为空 */
class EmptyResponseBodyException : IOException("Empty response body")

/** 执行读请求，网络失败后自动重试一次，最终异常转为 [ApiResult] */
suspend fun <T> apiCall(block: suspend () -> T): ApiResult<T> = try {
    ApiResult.Success(retryReadOnce(block))
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    ApiResult.Failure(e.toApiError())
}

/** 读取遇到可恢复的网络异常时短暂等待后重试，保留取消、认证和协议错误 */
internal suspend fun <T> retryReadOnce(block: suspend () -> T): T = try {
    block()
} catch (e: IOException) {
    if (e.toApiError() != ApiError.Network ||
        e is ProtocolException || e is SSLHandshakeException || e is SSLPeerUnverifiedException ||
        (e is InterruptedIOException && e !is SocketTimeoutException)
    ) {
        throw e
    }
    delay(ReadRetryDelayMillis.milliseconds)
    block()
}

/** 执行写请求，异常转为 [ApiResult]。 */
suspend fun <T> apiWriteCall(block: suspend () -> T): ApiResult<T> = try {
    ApiResult.Success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    ApiResult.Failure(e.toWriteApiError())
}

/** 取出成功响应体 */
fun <T> Response<T>.requireBody(): T {
    if (!isSuccessful) throw HttpException(this)
    return body() ?: throw EmptyResponseBodyException()
}
