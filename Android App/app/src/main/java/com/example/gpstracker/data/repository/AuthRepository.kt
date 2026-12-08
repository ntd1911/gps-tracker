package com.example.gpstracker.data.repository

import android.util.Log
import com.example.gpstracker.data.api.BackendApi
import com.example.gpstracker.data.api.BackendRetrofitClient
import com.example.gpstracker.data.model.AuthResponse
import com.example.gpstracker.data.model.LoginRequest
import com.example.gpstracker.data.model.RegisterRequest
import com.example.gpstracker.data.model.RegisterResponse
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class AuthRepository(
    private val api: BackendApi = BackendRetrofitClient.backendApi
) {
    private val gson = Gson()

    suspend fun register(username: String, password: String): Result<RegisterResponse> =
        withContext(Dispatchers.IO) {
            try {
                Log.d("AuthRepository", "Bắt đầu đăng ký tài khoản: $username")
                val response = api.register(RegisterRequest(username = username, password = password))
                Log.d("AuthRepository", "Đăng ký thành công: ${response.message}")
                Result.success(response)
            } catch (e: HttpException) {
                val errorMessage = parseErrorMessage(e) ?: "Đăng ký không thành công (Mã lỗi: ${e.code()})"
                Log.e("AuthRepository", "Lỗi HTTP khi đăng ký: $errorMessage", e)
                Result.failure(Exception(errorMessage))
            } catch (e: UnknownHostException) {
                Log.e("AuthRepository", "Lỗi DNS/kết nối backend", e)
                Result.failure(Exception("Không thể phân giải địa chỉ máy chủ backend. Vui lòng kiểm tra BASE_URL và kết nối mạng."))
            } catch (e: SocketTimeoutException) {
                Log.e("AuthRepository", "Timeout khi kết nối backend", e)
                Result.failure(Exception("Hết thời gian chờ phản hồi từ máy chủ. Vui lòng thử lại."))
            } catch (e: IOException) {
                Log.e("AuthRepository", "Lỗi I/O mạng", e)
                Result.failure(Exception("Không thể kết nối máy chủ backend. Vui lòng đảm bảo server Node.js đang chạy."))
            } catch (t: Throwable) {
                Log.e("AuthRepository", "Lỗi không xác định khi đăng ký", t)
                Result.failure(Exception(t.localizedMessage ?: "Đã xảy ra lỗi không xác định."))
            }
        }

    suspend fun login(username: String, password: String): Result<AuthResponse> =
        withContext(Dispatchers.IO) {
            try {
                Log.d("AuthRepository", "Bắt đầu đăng nhập tài khoản: $username")
                val response = api.login(LoginRequest(username = username, password = password))
                Log.d("AuthRepository", "Đăng nhập thành công, userId: ${response.userId}")
                Result.success(response)
            } catch (e: HttpException) {
                val errorMessage = parseErrorMessage(e) ?: when (e.code()) {
                    401 -> "Tài khoản không tồn tại hoặc sai mật khẩu."
                    else -> "Đăng nhập thất bại (Mã lỗi: ${e.code()})"
                }
                Log.e("AuthRepository", "Lỗi HTTP khi đăng nhập: $errorMessage", e)
                Result.failure(Exception(errorMessage))
            } catch (e: UnknownHostException) {
                Log.e("AuthRepository", "Lỗi DNS/kết nối backend", e)
                Result.failure(Exception("Không thể phân giải địa chỉ máy chủ backend. Vui lòng kiểm tra BASE_URL và mạng."))
            } catch (e: SocketTimeoutException) {
                Log.e("AuthRepository", "Timeout khi kết nối backend", e)
                Result.failure(Exception("Hết thời gian chờ phản hồi từ máy chủ."))
            } catch (e: IOException) {
                Log.e("AuthRepository", "Lỗi I/O mạng", e)
                Result.failure(Exception("Không thể kết nối máy chủ backend. Vui lòng đảm bảo server Node.js đang chạy."))
            } catch (t: Throwable) {
                Log.e("AuthRepository", "Lỗi không xác định khi đăng nhập", t)
                Result.failure(Exception(t.localizedMessage ?: "Đã xảy ra lỗi không xác định."))
            }
        }

    suspend fun logout(): Result<Boolean> =
        withContext(Dispatchers.IO) {
            try {
                api.logout()
                Result.success(true)
            } catch (_: Exception) {
                // Đăng xuất phía client luôn thành công dù mạng offline
                Result.success(true)
            }
        }

    private fun parseErrorMessage(exception: HttpException): String? {
        return try {
            val errorBody = exception.response()?.errorBody()?.string()
            if (!errorBody.isNullOrBlank()) {
                val parsed = gson.fromJson(errorBody, Map::class.java)
                parsed["message"]?.toString()
            } else null
        } catch (_: Exception) {
            null
        }
    }
}
