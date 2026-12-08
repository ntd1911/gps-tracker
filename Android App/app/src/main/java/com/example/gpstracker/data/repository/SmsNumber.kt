package com.example.gpstracker.data.repository

import com.example.gpstracker.data.api.BackendApi

internal suspend fun saveSmsNumber(input: String, api: BackendApi): String {
    val number = input.filterNot { it.isWhitespace() || it == '-' }
    val valid = number.matches(Regex("""(0[0-9]{9}|[+]84[1-9][0-9]{8}|[+](?!84)[1-9][0-9]{8,14})"""))

    if (!valid) return "Nhập số Việt Nam 10 chữ số hoặc số có mã quốc gia, ví dụ +84912345678."
    try {
        val response = api.saveSmsNumber(mapOf("phoneNumber" to number))
        return when {
            response.isSuccessful -> "Đã lưu số nhận SMS."
            response.code() == 401 -> "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại."
            else -> "Chưa lưu được số. Vui lòng thử lại."
        }
    } catch (e: java.io.IOException) {
        return "Chưa kết nối được với máy chủ. Vui lòng thử lại."
    }
}
