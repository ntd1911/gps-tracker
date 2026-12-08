package com.example.gpstracker.rule

import com.example.gpstracker.data.model.AlertConfig
import com.example.gpstracker.data.model.GeofenceItem
import com.example.gpstracker.data.model.GpsData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class RuleAlertEngineTest {

    private lateinit var engine: RuleAlertEngine
    private val timeFormat = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).apply {
        timeZone = TimeZone.getTimeZone("Asia/Ho_Chi_Minh")
    }

    @Before
    fun setUp() {
        engine = RuleAlertEngine()
    }

    private fun getCurrentTimeString(): String {
        return timeFormat.format(Date())
    }

    @Test
    fun testGeofenceExitAndEnter_NoDuplicateOnSameState() {
        val fence = GeofenceItem(
            id = "fence_1",
            deviceId = "3348114",
            name = "Khu đô thị Tràng An",
            lat = 20.2445,
            lng = 105.9853,
            radius = 200.0,
            enabled = true
        )
        val geofences = listOf(fence)
        val config = AlertConfig(overspeedThresholdKmH = 60.0, maxSignalAgeMinutes = 60)

        // 1. Khởi tạo xe đang ở bên trong vùng
        engine.syncInitialGeofenceStates(20.2445, 105.9853, geofences)

        // 2. Feed tiếp theo: xe vẫn đang ở trong vùng -> KHÔNG cảnh báo lặp
        val insideGps = GpsData(
            latitude = "20.244510",
            longitude = "105.985310",
            speed = "15.0",
            satellites = "10",
            timestamp = getCurrentTimeString()
        )
        val alerts1 = engine.evaluate("3348114", insideGps, geofences, config)
        assertTrue("Không sinh cảnh báo khi vẫn đang ở trong vùng", alerts1.none { it.type.startsWith("GEOFENCE") })

        // 3. Feed tiếp theo: xe di chuyển ra ngoài vùng (> 600m)
        val outsideGps = GpsData(
            latitude = "20.250000",
            longitude = "105.985300",
            speed = "25.0",
            satellites = "11",
            timestamp = getCurrentTimeString()
        )
        val alerts2 = engine.evaluate("3348114", outsideGps, geofences, config)
        assertEquals(1, alerts2.count { it.type == "GEOFENCE_EXIT" })
        assertEquals("HIGH", alerts2.first { it.type == "GEOFENCE_EXIT" }.severity)

        // 4. Feed tiếp theo: xe vẫn đang ở ngoài vùng -> KHÔNG cảnh báo lặp
        val outsideGps2 = GpsData(
            latitude = "20.251000",
            longitude = "105.985300",
            speed = "30.0",
            satellites = "12",
            timestamp = getCurrentTimeString()
        )
        val alerts3 = engine.evaluate("3348114", outsideGps2, geofences, config)
        assertTrue("Không lặp cảnh báo khi vẫn ở ngoài vùng", alerts3.none { it.type.startsWith("GEOFENCE") })

        // 5. Feed tiếp theo: xe quay trở lại bên trong vùng
        val returnGps = GpsData(
            latitude = "20.244505",
            longitude = "105.985305",
            speed = "10.0",
            satellites = "12",
            timestamp = getCurrentTimeString()
        )
        val alerts4 = engine.evaluate("3348114", returnGps, geofences, config)
        assertEquals(1, alerts4.count { it.type == "GEOFENCE_ENTER" })
        assertEquals("MEDIUM", alerts4.first { it.type == "GEOFENCE_ENTER" }.severity)
    }

    @Test
    fun testOverspeedDetectionAndCooldown() {
        val config = AlertConfig(overspeedThresholdKmH = 50.0, maxSignalAgeMinutes = 60)
        val emptyFences = emptyList<GeofenceItem>()

        // 1. Tốc độ bình thường (35 km/h < 50 km/h)
        val normalGps = GpsData(
            latitude = "20.2445",
            longitude = "105.9853",
            speed = "35.0",
            satellites = "10",
            timestamp = getCurrentTimeString()
        )
        val alerts1 = engine.evaluate("3348114", normalGps, emptyFences, config)
        assertTrue(alerts1.none { it.type == "OVERSPEED" })

        // 2. Vượt tốc độ (72 km/h > 50 km/h)
        val overspeedGps = GpsData(
            latitude = "20.2446",
            longitude = "105.9854",
            speed = "72.0",
            satellites = "10",
            timestamp = getCurrentTimeString()
        )
        val alerts2 = engine.evaluate("3348114", overspeedGps, emptyFences, config)
        assertEquals(1, alerts2.count { it.type == "OVERSPEED" })
        assertEquals("HIGH", alerts2.first { it.type == "OVERSPEED" }.severity)

        // 3. Vẫn đang chạy nhanh (75 km/h) nhưng trong thời gian cooldown (< 60s) -> Không spam
        val overspeedGpsCooldown = GpsData(
            latitude = "20.2447",
            longitude = "105.9855",
            speed = "75.0",
            satellites = "10",
            timestamp = getCurrentTimeString()
        )
        val alerts3 = engine.evaluate("3348114", overspeedGpsCooldown, emptyFences, config)
        assertTrue("Không bắn cảnh báo spam trong thời gian cooldown", alerts3.none { it.type == "OVERSPEED" })
    }

    @Test
    fun testSignalLostDetection() {
        val config = AlertConfig(overspeedThresholdKmH = 60.0, maxSignalAgeMinutes = 10)
        val emptyFences = emptyList<GeofenceItem>()

        // Dữ liệu cũ cách đây 25 phút
        val twentyFiveMinAgo = Date(System.currentTimeMillis() - 25 * 60 * 1000L)
        val oldGps = GpsData(
            latitude = "20.2445",
            longitude = "105.9853",
            speed = "0.0",
            satellites = "8",
            timestamp = timeFormat.format(twentyFiveMinAgo)
        )

        // Lần đầu phát hiện
        val alerts1 = engine.evaluate("3348114", oldGps, emptyFences, config)
        assertEquals(1, alerts1.count { it.type == "SIGNAL_LOST" })

        // Lần thứ hai vẫn dữ liệu cũ -> không phát lại lặp
        val alerts2 = engine.evaluate("3348114", oldGps, emptyFences, config)
        assertTrue("Không lặp cảnh báo mất tín hiệu khi trạng thái không đổi", alerts2.none { it.type == "SIGNAL_LOST" })
    }

    @Test
    fun testInvalidCoordinatesDoNotTriggerFalseAlerts() {
        val fence = GeofenceItem(
            id = "fence_1",
            deviceId = "3348114",
            name = "Tràng An",
            lat = 20.2445,
            lng = 105.9853,
            radius = 200.0,
            enabled = true
        )
        val config = AlertConfig()

        val invalidGps = GpsData(
            latitude = "0.0",
            longitude = "0.0",
            speed = "0.0",
            satellites = "0",
            timestamp = getCurrentTimeString()
        )

        val alerts = engine.evaluate("3348114", invalidGps, listOf(fence), config)
        assertTrue("Không sinh cảnh báo rời vùng khi tọa độ không hợp lệ (0, 0)", alerts.none { it.type == "GEOFENCE_EXIT" })
    }
}
