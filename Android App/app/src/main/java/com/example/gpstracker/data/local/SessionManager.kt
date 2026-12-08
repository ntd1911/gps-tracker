package com.example.gpstracker.data.local

import android.content.Context
import android.content.SharedPreferences
import com.example.gpstracker.config.AppConfig
import com.example.gpstracker.data.api.BackendRetrofitClient
import com.example.gpstracker.data.model.UserData
import com.example.gpstracker.security.KeystoreHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Quản lý phiên làm việc (Session) và Token xác thực của người dùng.
 * 
 * NGUYÊN TẮC THIẾT KẾ PHIÊN (TRANSIENT IN-MEMORY SESSION):
 * 1. Token xác thực và phiên làm việc (currentUser) CHỈ được lưu trong bộ nhớ RAM của tiến trình (Process Memory).
 * 2. Khi người dùng thoát ứng dụng hoàn toàn (vuốt đa nhiệm, OS kill, force stop), bộ nhớ RAM tự động bị hủy.
 * 3. Khi mở lại app: Ứng dụng luôn bắt đầu với currentUser = null -> Bắt buộc hiển thị màn hình LoginScreen.
 *    Tuyệt đối không tự động khôi phục access token của phiên trước trên ổ đĩa.
 * 4. Tích hợp KeystoreHelper để hỗ trợ chức năng "Ghi nhớ tài khoản":
 *    - Nếu bật ghi nhớ: Mật khẩu được mã hóa phần cứng bằng Android Keystore (AES-256 GCM) và điền sẵn ở form Login.
 *    - Nếu tắt ghi nhớ: Không lưu bất kỳ thông tin nào, form Login hoàn toàn trống.
 */
class SessionManager(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    private val keystoreHelper = KeystoreHelper.getInstance(context)

    // Phiên làm việc chỉ tồn tại trong RAM (In-Memory). Khởi tạo mặc định luôn là null khi app khởi động lại.
    private val _currentUser = MutableStateFlow<UserData?>(null)
    val currentUser: StateFlow<UserData?> = _currentUser.asStateFlow()

    private var inMemoryToken: String? = null

    companion object {
        private const val PREF_NAME = "gps_tracker_auth_session"
        private const val KEY_SERVER_URL = "backend_server_url"

        @Volatile
        private var instance: SessionManager? = null

        fun getInstance(context: Context): SessionManager {
            return instance ?: synchronized(this) {
                instance ?: SessionManager(context.applicationContext).also { instance = it }
            }
        }
    }

    init {
        // Đảm bảo dọn dẹp mọi token lưu dạng file cũ nếu có để tuân thủ Transient Session
        prefs.edit().remove("jwt_token").remove("user_id").remove("username").apply()
    }

    /**
     * Lưu thông tin đăng nhập thành công vào bộ nhớ In-Memory RAM.
     */
    fun saveAuth(token: String, userId: String, username: String) {
        inMemoryToken = token
        _currentUser.value = UserData(userId = userId, username = username, token = token)
    }

    /**
     * Lấy token xác thực trong phiên hiện tại (dùng cho Retrofit Client).
     */
    fun getToken(): String? {
        return inMemoryToken ?: _currentUser.value?.token
    }

    /**
     * Kiểm tra trạng thái đã đăng nhập trong phiên làm việc hiện tại hay chưa.
     */
    fun isLoggedIn(): Boolean {
        return !getToken().isNullOrBlank()
    }

    /**
     * Lấy URL máy chủ hiện tại (cấu hình môi trường mạng).
     */
    fun getServerUrl(): String {
        return prefs.getString(KEY_SERVER_URL, AppConfig.BACKEND_BASE_URL) ?: AppConfig.BACKEND_BASE_URL
    }

    /**
     * Cập nhật URL máy chủ và áp dụng ngay lập tức cho client mạng.
     */
    fun setServerUrl(url: String) {
        val trimmed = url.trim()
        val cleanUrl = if (trimmed.endsWith("/")) trimmed else "$trimmed/"
        prefs.edit().putString(KEY_SERVER_URL, cleanUrl).apply()
        BackendRetrofitClient.updateBaseUrl(cleanUrl)
    }

    /**
     * Đăng xuất - xóa toàn bộ thông tin phiên làm việc trong RAM và thu hồi session.
     */
    fun clearSession() {
        inMemoryToken = null
        _currentUser.value = null
    }

    // ==========================================
    // QUẢN LÝ GHI NHỚ TÀI KHOẢN (ANDROID KEYSTORE)
    // ==========================================

    fun isRememberAccountEnabled(): Boolean {
        return keystoreHelper.isRememberEnabled()
    }

    fun getRememberedCredentials(): Pair<String, String>? {
        return keystoreHelper.getRememberedCredentials()
    }

    fun saveRememberedCredentials(username: String, password: String) {
        keystoreHelper.saveRememberedCredentials(username, password)
    }

    fun clearRememberedCredentials() {
        keystoreHelper.clearRememberedCredentials()
    }
}
