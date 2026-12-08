package com.example.gpstracker.data.api

import com.example.gpstracker.data.model.ThingSpeakResponse
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

interface ThingSpeakApi {
    @GET("channels/{channelId}/feeds.json")
    suspend fun getLatestFeed(
        @Path("channelId") channelId: String,
        @Query("results") results: Int = 1
    ): ThingSpeakResponse

    @GET("channels/{channelId}/feeds.json")
    suspend fun getHistoryFeeds(
        @Path("channelId") channelId: String,
        @Query("results") results: Int = 8000,
        @Query("start") start: String? = null,
        @Query("end") end: String? = null
    ): ThingSpeakResponse
}
