package com.example.gpstracker.data.api

import com.example.gpstracker.data.model.AiAnomaliesResponse
import com.example.gpstracker.data.model.AiBaselineResponse
import com.example.gpstracker.data.model.AlertItem
import com.example.gpstracker.data.model.AlertSaveResponse
import com.example.gpstracker.data.model.AuthResponse
import com.example.gpstracker.data.model.GeofenceItem
import com.example.gpstracker.data.model.GeofenceSaveResponse
import com.example.gpstracker.data.model.LoginRequest
import com.example.gpstracker.data.model.RegisterRequest
import com.example.gpstracker.data.model.RegisterResponse
import com.example.gpstracker.data.model.SimpleResponse
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Interface Retrofit giao tiếp với Backend Node.js Express
 */
interface BackendApi {
    @POST("api/phone")
    suspend fun saveSmsNumber(@Body body: Map<String, String>): retrofit2.Response<Unit>


    // ================= AUTH =================
    @POST("api/auth/register")
    suspend fun register(
        @Body request: RegisterRequest
    ): RegisterResponse

    @POST("api/auth/login")
    suspend fun login(
        @Body request: LoginRequest
    ): AuthResponse

    @POST("api/auth/logout")
    suspend fun logout(): SimpleResponse

    // ================= GEOFENCE =================
    @GET("api/geofence/{deviceId}")
    suspend fun getGeofences(
        @Path("deviceId") deviceId: String
    ): List<GeofenceItem>

    @POST("api/geofence/save")
    suspend fun saveGeofence(
        @Body body: Map<String, @JvmSuppressWildcards Any>
    ): GeofenceSaveResponse

    @PUT("api/geofence/{id}")
    suspend fun updateGeofence(
        @Path("id") id: String,
        @Body body: Map<String, @JvmSuppressWildcards Any>
    ): GeofenceSaveResponse

    @DELETE("api/geofence/{id}")
    suspend fun deleteGeofence(
        @Path("id") id: String
    ): SimpleResponse

    // ================= ALERTS =================
    @GET("api/alert/{deviceId}")
    suspend fun getAlerts(
        @Path("deviceId") deviceId: String
    ): List<AlertItem>

    @POST("api/alert")
    suspend fun createAlert(
        @Body alert: AlertItem
    ): AlertSaveResponse

    @PUT("api/alert/read/{id}")
    suspend fun markAlertRead(
        @Path("id") id: String
    ): SimpleResponse

    @DELETE("api/alert/clear/{deviceId}")
    suspend fun clearAlerts(
        @Path("deviceId") deviceId: String
    ): SimpleResponse

    @DELETE("api/alert/{id}")
    suspend fun deleteAlert(
        @Path("id") id: String
    ): SimpleResponse

    // ================= AI ANOMALY DETECTION =================
    @GET("api/ai/baseline")
    suspend fun getAiBaseline(): AiBaselineResponse

    @GET("api/ai/anomalies/{deviceId}")
    suspend fun getAiAnomalies(
        @Path("deviceId") deviceId: String,
        @Query("status") status: String? = null
    ): AiAnomaliesResponse

    @POST("api/ai/analyze-latest/{deviceId}")
    suspend fun triggerAiAnalysis(
        @Path("deviceId") deviceId: String,
        @Body body: Map<String, @JvmSuppressWildcards Any> = emptyMap()
    ): AiAnomaliesResponse
}
