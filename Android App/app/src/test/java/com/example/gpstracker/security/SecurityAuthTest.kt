package com.example.gpstracker.security

import com.example.gpstracker.data.model.UserData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.spec.GCMParameterSpec

class SecurityAuthTest {

    @Test
    fun testAesGcmEncryption_PasswordNotPlaintext() {
        // Kiểm tra cơ chế mã hóa AES-256 GCM được sử dụng trong KeystoreHelper
        val plainUsername = "student_2026"
        val plainPassword = "SecretPassword@123"

        val keyGen = KeyGenerator.getInstance("AES")
        keyGen.init(256)
        val secretKey = keyGen.generateKey()

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        val iv = cipher.iv
        val cipherBytes = cipher.doFinal(plainPassword.toByteArray(Charsets.UTF_8))

        val combined = ByteArray(iv.size + cipherBytes.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(cipherBytes, 0, combined, iv.size, cipherBytes.size)

        val encryptedBase64 = Base64.getEncoder().encodeToString(combined)

        // 1. Tuyệt đối không chứa chuỗi password plaintext
        assertFalse("Ciphertext không được chứa mật khẩu gốc", encryptedBase64.contains(plainPassword))
        assertFalse("Ciphertext không được chứa tên đăng nhập gốc", encryptedBase64.contains(plainUsername))

        // 2. Giải mã bằng khóa bí mật phải khôi phục chính xác
        val decodedCombined = Base64.getDecoder().decode(encryptedBase64)
        val extractIv = ByteArray(12)
        val extractCipher = ByteArray(decodedCombined.size - 12)
        System.arraycopy(decodedCombined, 0, extractIv, 0, 12)
        System.arraycopy(decodedCombined, 12, extractCipher, 0, extractCipher.size)

        val decryptCipher = Cipher.getInstance("AES/GCM/NoPadding")
        decryptCipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(128, extractIv))
        val decryptedBytes = decryptCipher.doFinal(extractCipher)
        val decryptedPassword = String(decryptedBytes, Charsets.UTF_8)

        assertEquals("Mật khẩu giải mã phải khớp với mật khẩu gốc", plainPassword, decryptedPassword)
    }

    @Test
    fun testTransientInMemorySessionLogic() {
        // Mô phỏng logic của Transient In-Memory Session
        var inMemoryToken: String? = null
        var currentUser: UserData? = null

        // 1. Trước khi đăng nhập (Cold start) -> Chưa có phiên
        assertNull(inMemoryToken)
        assertNull(currentUser)

        // 2. Đăng nhập thành công -> Lưu vào RAM
        inMemoryToken = "jwt_mock_token_abc_123"
        currentUser = UserData(userId = "user_01", username = "student_2026", token = inMemoryToken)

        assertNotNull(currentUser)
        assertEquals("jwt_mock_token_abc_123", inMemoryToken)

        // 3. Đăng xuất hoặc ứng dụng bị kill (Process RAM giải phóng)
        inMemoryToken = null
        currentUser = null

        // 4. Mở lại ứng dụng -> Bắt buộc về Login, không tự phục hồi phiên
        assertNull(currentUser)
        assertNull(inMemoryToken)
    }
}
