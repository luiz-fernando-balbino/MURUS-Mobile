package com.luizfb.myapplication.network

import com.luizfb.myapplication.BuildConfig
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Cliente HTTP base compartilhado por todo o app.
 *
 * Um único [OkHttpClient] reaproveita pool de conexões, threads e cache TLS;
 * variações (timeouts diferentes) devem ser criadas com [OkHttpClient.newBuilder],
 * que compartilha esses recursos.
 */
object HttpClients {

    private val userAgent = "MURUS-Android/${BuildConfig.VERSION_NAME}"

    val base: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .addNetworkInterceptor { chain ->
                chain.proceed(
                    chain.request().newBuilder()
                        .header("User-Agent", userAgent)
                        .build()
                )
            }
            .build()
    }
}
