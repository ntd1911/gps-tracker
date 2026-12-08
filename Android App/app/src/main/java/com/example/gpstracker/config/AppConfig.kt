package com.example.gpstracker.config

/**
 * Cấu hình hệ thống GPS Tracker Android App
 */
object AppConfig {
    /**
     * URL của Backend Node.js Express.
     * - Khi chạy trên Android Emulator: sử dụng "http://10.0.2.2:3000/" (10.0.2.2 trỏ về localhost máy host)
     * - Khi chạy trên điện thoại thật cùng mạng Wi-Fi: đổi sang IP LAN, ví dụ "http://192.168.1.X:3000/"
     * - Khi triển khai trên cloud: đổi sang domain có SSL, ví dụ "https://api.yourdomain.com/"
     */
    const val BACKEND_BASE_URL = "http://10.0.2.2:3000/"
    const val BACKEND_LAN_URL = "http://172.21.7.131:3000/"

    /**
     * URL cố định của ThingSpeak API (đảm bảo không ảnh hưởng đến luồng GPS)
     */
    const val THINGSPEAK_BASE_URL = "https://api.thingspeak.com/"
    const val DEFAULT_THINGSPEAK_CHANNEL = "3348114"
}
