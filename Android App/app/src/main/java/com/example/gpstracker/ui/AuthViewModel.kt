package com.example.gpstracker.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.gpstracker.data.api.BackendRetrofitClient
import com.example.gpstracker.data.local.SessionManager
import com.example.gpstracker.data.model.AuthUiState
import com.example.gpstracker.data.model.UserData
import com.example.gpstracker.data.repository.AuthRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class AuthViewModel(
    application: Application,
    private val repository: AuthRepository,
    private val sessionManager: SessionManager
) : AndroidViewModel(application) {

    // Constructor dành cho AndroidViewModelFactory mặc định
    constructor(application: Application) : this(
        application,
        AuthRepository(),
        SessionManager.getInstance(application)
    )

    private val _uiState = MutableStateFlow<AuthUiState>(AuthUiState.Idle)
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    val currentUser: StateFlow<UserData?> = sessionManager.currentUser

    init {
        // Cung cấp token và URL động cho RetrofitClient của backend
        BackendRetrofitClient.setTokenProvider {
            sessionManager.getToken()
        }
        BackendRetrofitClient.setBaseUrlProvider {
            sessionManager.getServerUrl()
        }
    }

    fun getServerUrl(): String = sessionManager.getServerUrl()

    fun setServerUrl(url: String) {
        sessionManager.setServerUrl(url)
    }

    fun resetState() {
        _uiState.value = AuthUiState.Idle
    }

    // ==========================================
    // QUẢN LÝ GHI NHỚ TÀI KHOẢN (ANDROID KEYSTORE)
    // ==========================================

    fun isRememberAccountEnabled(): Boolean {
        return sessionManager.isRememberAccountEnabled()
    }

    fun getRememberedCredentials(): Pair<String, String>? {
        return sessionManager.getRememberedCredentials()
    }

    fun clearRememberedAccount() {
        sessionManager.clearRememberedCredentials()
    }

    fun register(username: String, password: String, confirmPassword: String) {
        val trimmedUser = username.trim()
        val trimmedPass = password.trim()
        val trimmedConfirm = confirmPassword.trim()

        if (trimmedUser.isEmpty()) {
            _uiState.value = AuthUiState.Error("Tên đăng nhập không được để trống.")
            return
        }

        if (trimmedUser.length < 3) {
            _uiState.value = AuthUiState.Error("Tên đăng nhập phải có ít nhất 3 ký tự.")
            return
        }

        if (trimmedPass.length < 6) {
            _uiState.value = AuthUiState.Error("Mật khẩu phải có độ dài tối thiểu 6 ký tự.")
            return
        }

        if (trimmedPass != trimmedConfirm) {
            _uiState.value = AuthUiState.Error("Mật khẩu xác nhận không trùng khớp.")
            return
        }

        viewModelScope.launch {
            _uiState.value = AuthUiState.Loading
            val result = repository.register(trimmedUser, trimmedPass)
            result.onSuccess { response ->
                _uiState.value = AuthUiState.Success(
                    message = response.message ?: "Đã đăng ký tài khoản thành công! Vui lòng đăng nhập."
                )
            }.onFailure { err ->
                _uiState.value = AuthUiState.Error(err.message ?: "Đăng ký thất bại.")
            }
        }
    }

    fun login(username: String, password: String, rememberMe: Boolean = false) {
        val trimmedUser = username.trim()
        val trimmedPass = password.trim()

        if (trimmedUser.isEmpty() || trimmedPass.isEmpty()) {
            _uiState.value = AuthUiState.Error("Vui lòng nhập đầy đủ tên đăng nhập và mật khẩu.")
            return
        }

        viewModelScope.launch {
            _uiState.value = AuthUiState.Loading
            val result = repository.login(trimmedUser, trimmedPass)
            result.onSuccess { response ->
                val token = response.token
                val userId = response.userId
                val retUsername = response.username ?: trimmedUser

                if (!token.isNullOrBlank() && !userId.isNullOrBlank()) {
                    // Lưu session In-Memory RAM
                    sessionManager.saveAuth(token = token, userId = userId, username = retUsername)

                    // Xử lý ghi nhớ mật khẩu an toàn qua Android Keystore
                    if (rememberMe) {
                        sessionManager.saveRememberedCredentials(trimmedUser, trimmedPass)
                    } else {
                        sessionManager.clearRememberedCredentials()
                    }

                    val user = UserData(userId = userId, username = retUsername, token = token)
                    _uiState.value = AuthUiState.Success(
                        message = "Đăng nhập thành công!",
                        user = user
                    )
                } else {
                    _uiState.value = AuthUiState.Error("Phản hồi từ máy chủ không hợp lệ (thiếu token).")
                }
            }.onFailure { err ->
                _uiState.value = AuthUiState.Error(err.message ?: "Đăng nhập thất bại.")
            }
        }
    }

    fun logout() {
        viewModelScope.launch {
            try {
                repository.logout()
            } catch (_: Exception) {}
        }
        sessionManager.clearSession()
        _uiState.value = AuthUiState.Idle
    }
}
