package com.example.gpstracker.security

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Trợ thủ bảo mật quản lý mã hóa thông tin đăng nhập bằng Android Keystore phần cứng (Hardware-backed Keystore).
 * Tuân thủ nghiêm ngặt nguyên tắc:
 * 1. Sử dụng thuật toán chuẩn AES-256 GCM (Galois/Counter Mode).
 * 2. Khóa bí mật (Master Key) được sinh và lưu trữ an toàn trong AndroidKeyStore, ứng dụng không thể trích xuất khóa.
 * 3. Tuyệt đối không lưu mật khẩu dạng plaintext trong SharedPreferences, DataStore, DB hay logcat.
 * 4. Hỗ trợ ghi nhớ an toàn, tự động điền và xóa thông tin khi người dùng yêu cầu.
 */
class KeystoreHelper(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    companion object {
        private const val ANDROID_KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "gps_tracker_master_key_aes256"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_LENGTH = 128
        private const val GCM_IV_LENGTH = 12 // 12 bytes IV chuẩn cho GCM

        private const val PREF_NAME = "gps_tracker_secure_remember"
        private const val KEY_REMEMBER_ENABLED = "remember_enabled"
        private const val KEY_ENC_USERNAME = "enc_username"
        private const val KEY_ENC_PASSWORD = "enc_password"

        @Volatile
        private var instance: KeystoreHelper? = null

        fun getInstance(context: Context): KeystoreHelper {
            return instance ?: synchronized(this) {
                instance ?: KeystoreHelper(context.applicationContext).also { instance = it }
            }
        }
    }

    init {
        ensureMasterKey()
    }

    /**
     * Khởi tạo hoặc lấy khóa bí mật AES trong Android Keystore phần cứng.
     */
    private fun ensureMasterKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE_PROVIDER).apply { load(null) }
        if (!keyStore.containsAlias(KEY_ALIAS)) {
            val keyGenerator = KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES,
                ANDROID_KEYSTORE_PROVIDER
            )
            val keyGenParameterSpec = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()

            keyGenerator.init(keyGenParameterSpec)
            keyGenerator.generateKey()
            Log.d("KeystoreHelper", "Đã tạo mới Master Key 256-bit an toàn trong Android Keystore.")
        }
        val keyEntry = keyStore.getEntry(KEY_ALIAS, null) as KeyStore.SecretKeyEntry
        return keyEntry.secretKey
    }

    /**
     * Mã hóa chuỗi văn bản bằng AES-256 GCM.
     * Cấu trúc payload mã hóa: [12 bytes IV] + [Ciphertext + Auth Tag] -> Base64
     */
    private fun encrypt(plainText: String): String? {
        if (plainText.isEmpty()) return null
        return try {
            val secretKey = ensureMasterKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            val iv = cipher.iv
            val cipherText = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))

            val combined = ByteArray(iv.size + cipherText.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(cipherText, 0, combined, iv.size, cipherText.size)

            Base64.encodeToString(combined, Base64.NO_WRAP)
        } catch (e: Exception) {
            Log.e("KeystoreHelper", "Lỗi mã hóa dữ liệu: ${e.message}")
            null
        }
    }

    /**
     * Giải mã chuỗi Base64 bằng AES-256 GCM.
     */
    private fun decrypt(base64Payload: String?): String? {
        if (base64Payload.isNullOrBlank()) return null
        return try {
            val combined = Base64.decode(base64Payload, Base64.NO_WRAP)
            if (combined.size <= GCM_IV_LENGTH) return null

            val iv = ByteArray(GCM_IV_LENGTH)
            val cipherText = ByteArray(combined.size - GCM_IV_LENGTH)
            System.arraycopy(combined, 0, iv, 0, GCM_IV_LENGTH)
            System.arraycopy(combined, GCM_IV_LENGTH, cipherText, 0, cipherText.size)

            val secretKey = ensureMasterKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            val spec = GCMParameterSpec(GCM_TAG_LENGTH, iv)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, spec)

            val plainBytes = cipher.doFinal(cipherText)
            String(plainBytes, Charsets.UTF_8)
        } catch (e: Exception) {
            Log.e("KeystoreHelper", "Lỗi giải mã dữ liệu: ${e.message}")
            null
        }
    }

    /**
     * Lưu thông tin đăng nhập an toàn khi bật "Ghi nhớ tài khoản".
     */
    fun saveRememberedCredentials(username: String, password: String) {
        val encUser = encrypt(username)
        val encPass = encrypt(password)

        if (encUser != null && encPass != null) {
            prefs.edit()
                .putBoolean(KEY_REMEMBER_ENABLED, true)
                .putString(KEY_ENC_USERNAME, encUser)
                .putString(KEY_ENC_PASSWORD, encPass)
                .apply()
            Log.d("KeystoreHelper", "Đã lưu thông tin tài khoản an toàn với Android Keystore.")
        }
    }

    /**
     * Đọc thông tin đăng nhập đã lưu an toàn để điền sẵn vào màn hình Login.
     * Trả về Pair(username, password) nếu có, hoặc null.
     */
    fun getRememberedCredentials(): Pair<String, String>? {
        val isEnabled = prefs.getBoolean(KEY_REMEMBER_ENABLED, false)
        if (!isEnabled) return null

        val encUser = prefs.getString(KEY_ENC_USERNAME, null)
        val encPass = prefs.getString(KEY_ENC_PASSWORD, null)

        val username = decrypt(encUser)
        val password = decrypt(encPass)

        return if (!username.isNullOrBlank() && !password.isNullOrBlank()) {
            Pair(username, password)
        } else {
            null
        }
    }

    /**
     * Kiểm tra trạng thái có đang bật Ghi nhớ tài khoản hay không.
     */
    fun isRememberEnabled(): Boolean {
        return prefs.getBoolean(KEY_REMEMBER_ENABLED, false)
    }

    /**
     * Xóa sạch thông tin đăng nhập đã lưu an toàn (khi người dùng bỏ chọn hoặc đăng xuất xóa nhớ).
     */
    fun clearRememberedCredentials() {
        prefs.edit()
            .putBoolean(KEY_REMEMBER_ENABLED, false)
            .remove(KEY_ENC_USERNAME)
            .remove(KEY_ENC_PASSWORD)
            .apply()
        Log.d("KeystoreHelper", "Đã xóa toàn bộ thông tin đăng nhập đã ghi nhớ.")
    }
}
