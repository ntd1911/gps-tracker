package com.example.gpstracker.data.model

import com.google.gson.annotations.SerializedName

/**
 * Yêu cầu đăng ký tài khoản
 */
data class RegisterRequest(
    @SerializedName("username") val username: String,
    @SerializedName("password") val password: String
)

/**
 * Yêu cầu đăng nhập tài khoản
 */
data class LoginRequest(
    @SerializedName("username") val username: String,
    @SerializedName("password") val password: String
)

/**
 * Phản hồi từ backend khi đăng nhập thành công hoặc có thông điệp
 */
data class AuthResponse(
    @SerializedName("token") val token: String? = null,
    @SerializedName("userId") val userId: String? = null,
    @SerializedName("username") val username: String? = null,
    @SerializedName("message") val message: String? = null
)

/**
 * Phản hồi đăng ký tài khoản
 */
data class RegisterResponse(
    @SerializedName("message") val message: String? = null
)

/**
 * Dữ liệu người dùng đang đăng nhập trong phiên
 */
data class UserData(
    val userId: String,
    val username: String,
    val token: String
)

/**
 * Trạng thái giao diện Đăng ký / Đăng nhập
 */
sealed interface AuthUiState {
    data object Idle : AuthUiState
    data object Loading : AuthUiState
    data class Success(val message: String, val user: UserData? = null) : AuthUiState
    data class Error(val message: String) : AuthUiState
}
