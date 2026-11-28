package com.hfad.atomgit.data.remote.error

import okhttp3.Call
import okhttp3.ConnectionPool
import okhttp3.EventListener
import java.io.IOException

internal open class ReadConnectionRecoveryListener(
    private val connectionPool: ConnectionPool,
) : EventListener() {
    override fun callFailed(call: Call, ioe: IOException) {
        if (call.request().method == "GET" && !call.isCanceled() && ioe.toApiError() == ApiError.Network) {
            // 清理空闲连接，让读取重试重新建连
            connectionPool.evictAll()
        }
    }
}
