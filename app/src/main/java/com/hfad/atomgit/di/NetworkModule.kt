package com.hfad.atomgit.di

import android.util.Log
import com.hfad.atomgit.BuildConfig
import com.hfad.atomgit.data.remote.AtomGitHosts
import com.hfad.atomgit.data.remote.api.AtomGitV5Service
import com.hfad.atomgit.data.remote.api.AtomGitV8Service
import com.hfad.atomgit.data.remote.auth.AuthInterceptor
import com.hfad.atomgit.data.remote.error.ReadConnectionRecoveryListener
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Connection
import okhttp3.ConnectionPool
import okhttp3.EventListener
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @ApiHost
    fun provideApiHost(): String = AtomGitHosts.API

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }

    @Provides
    @Singleton
    fun provideLoggingInterceptor(): HttpLoggingInterceptor {
        val interceptor = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) {
                HttpLoggingInterceptor.Level.BODY
            } else {
                HttpLoggingInterceptor.Level.NONE
            }
        }
        interceptor.redactHeader("Authorization")
        interceptor.redactHeader("Cookie")
        interceptor.redactHeader("Set-Cookie")
        return interceptor
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(
        authInterceptor: AuthInterceptor,
        loggingInterceptor: HttpLoggingInterceptor,
    ): OkHttpClient {
        val connectionPool = ConnectionPool()
        return OkHttpClient.Builder()
            .connectionPool(connectionPool)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            // 统一读取入口负责单次重试，写请求由调用方确认结果
            .retryOnConnectionFailure(false)
            .eventListenerFactory { call ->
                if (BuildConfig.DEBUG) connectionDiagnostics(call, connectionPool)
                else ReadConnectionRecoveryListener(connectionPool)
            }
            .addNetworkInterceptor(authInterceptor)
            .addInterceptor(loggingInterceptor)
            .build()
    }

    @Provides
    @Singleton
    @V5
    fun provideV5Retrofit(
        okHttpClient: OkHttpClient,
        json: Json,
    ): Retrofit = Retrofit.Builder()
        .baseUrl(AtomGitHosts.V5_BASE_URL)
        .client(okHttpClient)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()

    @Provides
    @Singleton
    @V8
    fun provideV8Retrofit(
        okHttpClient: OkHttpClient,
        json: Json,
    ): Retrofit = Retrofit.Builder()
        .baseUrl(AtomGitHosts.V8_BASE_URL)
        .client(okHttpClient)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()

    @Provides
    @Singleton
    fun provideAtomGitV5Service(@V5 retrofit: Retrofit): AtomGitV5Service =
        retrofit.create(AtomGitV5Service::class.java)

    @Provides
    @Singleton
    fun provideAtomGitV8Service(@V8 retrofit: Retrofit): AtomGitV8Service =
        retrofit.create(AtomGitV8Service::class.java)
}

private fun connectionDiagnostics(call: Call, connectionPool: ConnectionPool): EventListener {
    val id = System.identityHashCode(call).toString(16)
    return object : ReadConnectionRecoveryListener(connectionPool) {
        override fun connectStart(call: Call, inetSocketAddress: InetSocketAddress, proxy: Proxy) {
            Log.d("AtomGitNetwork", "$id connect ${inetSocketAddress.address?.hostAddress}:${inetSocketAddress.port} proxy=${proxy.type()}")
        }

        override fun secureConnectStart(call: Call) {
            Log.d("AtomGitNetwork", "$id TLS start")
        }

        override fun connectionAcquired(call: Call, connection: Connection) {
            Log.d("AtomGitNetwork", "$id acquired ${connection.protocol()} ${connection.socket().remoteSocketAddress}")
        }

        override fun connectFailed(call: Call, inetSocketAddress: InetSocketAddress, proxy: Proxy, protocol: Protocol?, ioe: IOException) {
            Log.w("AtomGitNetwork", "$id connect failed ${inetSocketAddress.address?.hostAddress}", ioe)
        }

        override fun callFailed(call: Call, ioe: IOException) {
            super.callFailed(call, ioe)
            Log.w("AtomGitNetwork", "$id call failed", ioe)
        }
    }
}
