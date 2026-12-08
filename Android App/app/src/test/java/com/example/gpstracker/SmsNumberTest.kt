package com.example.gpstracker

import com.example.gpstracker.data.api.BackendApi
import com.example.gpstracker.data.repository.saveSmsNumber
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.*
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.IOException

class SmsNumberTest {
    private val requests = mutableListOf<String>()
    private fun api(code: Int): BackendApi {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val body = Buffer().also { request.body!!.writeTo(it) }.readUtf8()
            requests += "${request.method} ${request.url.encodedPath} $body"
            if (code == 0) throw IOException("offline")
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(code)
                .message("test").body("{}".toResponseBody()).build()
        }.build()
        return Retrofit.Builder().baseUrl("https://test.invalid/").client(client)
            .addConverterFactory(GsonConverterFactory.create()).build().create(BackendApi::class.java)
    }

    @Test fun invalidNumbersNeverReachBackend() = runBlocking {
        for (number in listOf("", "123", "09012a4567", "+84123", "+840912345678")) {
            assertTrue(saveSmsNumber(number, api(200)).startsWith("Nhập số"))
        }
        assertTrue(requests.isEmpty())
    }
    @Test fun savesNormalizedNumbersUsingPhoneEndpoint() = runBlocking {
        for (number in listOf("0912 345-678", "+84 912 345 678")) {
            assertEquals("Đã lưu số nhận SMS.", saveSmsNumber(number, api(200)))
        }
        assertEquals(listOf("""POST /api/phone {"phoneNumber":"0912345678"}""",
            """POST /api/phone {"phoneNumber":"+84912345678"}"""), requests)
    }
    @Test fun expiredTokenRequiresLogin() = runBlocking {
        assertTrue(saveSmsNumber("0912345678", api(401)).contains("đăng nhập lại"))
    }
    @Test fun serverFailureDoesNotConfirmSave() = runBlocking {
        assertTrue(saveSmsNumber("0912345678", api(500)).startsWith("Chưa lưu"))
    }
    @Test fun offlineAllowsRetry() = runBlocking {
        assertTrue(saveSmsNumber("0912345678", api(0)).startsWith("Chưa kết nối"))
    }
}
