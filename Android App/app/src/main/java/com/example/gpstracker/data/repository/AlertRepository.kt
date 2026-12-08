package com.example.gpstracker.data.repository

import android.util.Log
import com.example.gpstracker.data.api.BackendRetrofitClient
import com.example.gpstracker.data.model.AlertItem
import com.example.gpstracker.data.model.GeofenceItem
import java.io.IOException

/**
 * Repository xử lý các API liên quan đến Vùng an toàn và Cảnh báo
 */
class AlertRepository {

    private val api get() = BackendRetrofitClient.backendApi

    suspend fun getGeofences(deviceId: String): Result<List<GeofenceItem>> {
        return try {
            val list = api.getGeofences(deviceId)
            Result.success(list)
        } catch (e: Exception) {
            Log.e("AlertRepository", "Lỗi lấy danh sách Geofence", e)
            Result.failure(e)
        }
    }

    suspend fun saveGeofence(
        deviceId: String,
        name: String,
        lat: Double,
        lng: Double,
        radius: Double,
        enabled: Boolean = true,
        id: String? = null
    ): Result<GeofenceItem> {
        return try {
            val body = mutableMapOf<String, Any>(
                "deviceId" to deviceId,
                "name" to name,
                "lat" to lat,
                "lng" to lng,
                "radius" to radius,
                "enabled" to enabled
            )
            if (id != null) body["id"] = id

            val res = api.saveGeofence(body)
            if (res.success && res.data != null) {
                Result.success(res.data)
            } else {
                Result.failure(Exception(res.message ?: "Lưu vùng an toàn thất bại"))
            }
        } catch (e: Exception) {
            Log.e("AlertRepository", "Lỗi lưu Geofence", e)
            Result.failure(e)
        }
    }

    suspend fun toggleGeofence(id: String, enabled: Boolean): Result<GeofenceItem> {
        return try {
            val body = mapOf<String, Any>("enabled" to enabled)
            val res = api.updateGeofence(id, body)
            if (res.success && res.data != null) {
                Result.success(res.data)
            } else {
                Result.failure(Exception(res.message ?: "Cập nhật thất bại"))
            }
        } catch (e: Exception) {
            Log.e("AlertRepository", "Lỗi cập nhật Geofence", e)
            Result.failure(e)
        }
    }

    suspend fun deleteGeofence(id: String): Result<Boolean> {
        return try {
            val res = api.deleteGeofence(id)
            if (res.success == true) {
                Result.success(true)
            } else {
                Result.failure(Exception(res.message ?: "Xóa vùng an toàn thất bại"))
            }
        } catch (e: Exception) {
            Log.e("AlertRepository", "Lỗi xóa Geofence", e)
            Result.failure(e)
        }
    }

    suspend fun getAlerts(deviceId: String): Result<List<AlertItem>> {
        return try {
            val list = api.getAlerts(deviceId)
            Result.success(list)
        } catch (e: Exception) {
            Log.e("AlertRepository", "Lỗi lấy danh sách Alerts", e)
            Result.failure(e)
        }
    }

    suspend fun createAlert(alert: AlertItem): Result<AlertItem> {
        return try {
            val res = api.createAlert(alert)
            if (res.success && res.data != null) {
                Result.success(res.data)
            } else {
                Result.failure(Exception(res.message ?: "Lưu cảnh báo thất bại"))
            }
        } catch (e: Exception) {
            Log.e("AlertRepository", "Lỗi gửi Alert lên server", e)
            Result.failure(e)
        }
    }

    suspend fun clearAlerts(deviceId: String): Result<Boolean> {
        return try {
            val res = api.clearAlerts(deviceId)
            if (res.success == true) {
                Result.success(true)
            } else {
                Result.failure(Exception(res.message ?: "Xóa lịch sử cảnh báo thất bại"))
            }
        } catch (e: Exception) {
            Log.e("AlertRepository", "Lỗi xóa Alerts", e)
            Result.failure(e)
        }
    }

    suspend fun acknowledge(id: String) = runCatching { api.markAlertRead(id).success == true }

    suspend fun deleteAlert(id: String): Result<Boolean> {
        return try {
            val res = api.deleteAlert(id)
            if (res.success == true) {
                Result.success(true)
            } else {
                Result.failure(Exception(res.message ?: "Xóa cảnh báo thất bại"))
            }
        } catch (e: Exception) {
            Log.e("AlertRepository", "Lỗi xóa Alert $id", e)
            Result.failure(e)
        }
    }
}
