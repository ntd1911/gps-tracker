package com.example.gpstracker.data.api

import com.example.gpstracker.config.AppConfig
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

/**
 * Retrofit Client riêng kết nối tới Backend Node.js Express.
 * Độc lập hoàn toàn với RetrofitClient của ThingSpeak để bảo đảm tính ổn định.
 */
object BackendRetrofitClient {

    private var tokenProvider: (() -> String?)? = null
    private var baseUrlProvider: (() -> String)? = null
    private var currentBaseUrl: String = AppConfig.BACKEND_BASE_URL
    private var currentBackendApi: BackendApi? = null

    fun setTokenProvider(provider: () -> String?) {
        tokenProvider = provider
    }

    fun setBaseUrlProvider(provider: () -> String) {
        baseUrlProvider = provider
    }

    fun updateBaseUrl(newUrl: String) {
        if (currentBaseUrl != newUrl) {
            currentBaseUrl = newUrl
            currentBackendApi = null
        }
    }

    private val authInterceptor = Interceptor { chain ->
        val original = chain.request()
        val builder = original.newBuilder()

        val token = tokenProvider?.invoke()
        if (!token.isNullOrBlank()) {
            builder.header("Authorization", "Bearer $token")
        }

        chain.proceed(builder.build())
    }

    private val okHttpClient by lazy {
        OkHttpClient.Builder()
            .addInterceptor(authInterceptor)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    val backendApi: BackendApi
        get() {
            val url = baseUrlProvider?.invoke() ?: currentBaseUrl
            if (currentBackendApi == null || currentBaseUrl != url) {
                currentBaseUrl = url
                currentBackendApi = Retrofit.Builder()
                    .baseUrl(currentBaseUrl)
                    .client(okHttpClient)
                    .addConverterFactory(GsonConverterFactory.create())
                    .build()
                    .create(BackendApi::class.java)
            }
            return currentBackendApi!!
        }
}
