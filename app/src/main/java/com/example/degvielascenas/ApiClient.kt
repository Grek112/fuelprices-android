package com.example.degvielascenas

import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import okhttp3.OkHttpClient

object ApiClient {

    private const val BASE_URL = "http://127.0.0.1:8080/"

    @Volatile
    var authToken: String? = null

    private val httpClient = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val builder = chain.request().newBuilder()

            authToken?.let { token ->
                builder.header(
                    "Authorization",
                    "Bearer $token"
                )
            }

            chain.proceed(builder.build())
        }
        .build()

    private val retrofit: Retrofit by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(httpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
    }

    val stationApi: StationApi by lazy {
        retrofit.create(StationApi::class.java)
    }
    val authApi: AuthApi = retrofit.create(AuthApi::class.java)
}