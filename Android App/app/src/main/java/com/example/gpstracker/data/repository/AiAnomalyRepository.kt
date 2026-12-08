package com.example.gpstracker.data.repository

import android.util.Log
import com.example.gpstracker.data.api.BackendApi
import com.example.gpstracker.data.api.BackendRetrofitClient
import com.example.gpstracker.data.model.AiAnomaliesResponse
import com.example.gpstracker.data.model.AiBaselineProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class AiAnomalyRepository(
    private val api: () -> BackendApi = { BackendRetrofitClient.backendApi }
) {
    suspend fun getAiAnomalies(
        deviceId: String = "3348114",
        status: String? = null
    ): Result<AiAnomaliesResponse> =
        withContext(Dispatchers.IO) {
            try {
                val queryStatus = if (status == "ALL" || status.isNullOrBlank()) null else status
                val res = api().getAiAnomalies(deviceId, queryStatus)
                Result.success(res)
            } catch (e: Exception) {
                Log.e("AiAnomalyRepository", "Lỗi lấy danh sách AI anomalies: ${e.message}")
                Result.failure(e)
            }
        }

    suspend fun getAiBaseline(): Result<AiBaselineProfile> =
        withContext(Dispatchers.IO) {
            try {
                val res = api().getAiBaseline()
                if (res.success && res.baseline != null) {
                    Result.success(res.baseline)
                } else {
                    Result.success(AiBaselineProfile())
                }
            } catch (e: Exception) {
                Log.w("AiAnomalyRepository", "Dùng baseline mặc định do offline: ${e.message}")
                Result.success(AiBaselineProfile())
            }
        }

    suspend fun triggerAiAnalysis(deviceId: String = "3348114"): Result<AiAnomaliesResponse> =
        withContext(Dispatchers.IO) {
            try {
                val res = api().triggerAiAnalysis(deviceId, mapOf("channelId" to deviceId))
                Result.success(res)
            } catch (e: Exception) {
                Log.e("AiAnomalyRepository", "Lỗi kích hoạt phân tích AI: ${e.message}")
                Result.failure(e)
            }
        }
}
