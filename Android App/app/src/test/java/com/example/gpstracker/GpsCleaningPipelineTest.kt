package com.example.gpstracker

import com.example.gpstracker.data.model.GpsCleaningConfig
import com.example.gpstracker.data.model.GpsCleaningPipeline
import com.example.gpstracker.data.model.GpsPoint
import com.example.gpstracker.data.model.GpsPointStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit Test toàn diện cho Pipeline làm sạch dữ liệu GPS
 * Bao gồm đủ 6 kịch bản theo yêu cầu nghiệp vụ:
 * 1. Xe đứng yên nhưng tọa độ dao động (GPS drift).
 * 2. Xe di chuyển bình thường.
 * 3. GPS nhảy bất thường (GPS jump / spike).
 * 4. Bản ghi trùng lặp (Duplicate timestamp/coordinates).
 * 5. Thiếu GPS trong thời gian dài (GPS gap).
 * 6. Tọa độ không hợp lệ (NaN, Out of bounds, 0.0, 0.0).
 */
class GpsCleaningPipelineTest {

    private val baseLat = 21.028511
    private val baseLon = 105.854244
    private val baseTime = 1716000000000L // epoch millis

    /**
     * Test 1: Xe đứng yên nhưng tọa độ dao động (GPS drift).
     * Kỳ vọng: Các điểm dao động nhỏ quanh bán kính 20-25m được phân loại là STOPPED,
     * không bị cộng dồn thành quãng đường ảo (> 0 km), nhưng thời gian dừng vẫn được lưu.
     */
    @Test
    fun testStationaryDriftDetection() {
        val rawPoints = mutableListOf<GpsPoint>()
        // Giả lập xe đỗ 10 phút, mỗi 20 giây gửi 1 điểm dao động ngẫu nhiên trong bán kính ~15m
        // 0.0001 độ vĩ độ ~ 11.1 mét
        val offsets = listOf(
            Pair(0.00000, 0.00000),
            Pair(0.00008, 0.00006),
            Pair(-0.00005, 0.00009),
            Pair(0.00010, -0.00004),
            Pair(0.00003, 0.00002),
            Pair(-0.00008, -0.00007),
            Pair(0.00004, 0.00008),
            Pair(0.00000, 0.00000),
            Pair(0.00007, -0.00005),
            Pair(-0.00006, 0.00006)
        )

        for (i in offsets.indices) {
            val (dLat, dLon) = offsets[i]
            rawPoints.add(
                GpsPoint(
                    latitude = baseLat + dLat,
                    longitude = baseLon + dLon,
                    speed = 0.5, // GPS chip có thể báo trôi nhẹ 0.5 km/h
                    satellites = 12,
                    timestampMillis = baseTime + (i * 20_000L),
                    formattedTime = "2026-05-18 10:00:$i"
                )
            )
        }

        val config = GpsCleaningConfig(
            stopWindowMillis = 2 * 60 * 1000L, // 2 phút cho test
            stopRadiusMeters = 25.0,
            minMovingSpeedKmh = 2.5
        )

        val cleaned = GpsCleaningPipeline.processFullPipeline(rawPoints, config)
        val metrics = GpsCleaningPipeline.calculateCleanedTripMetrics(cleaned, config)

        // Tất cả các điểm phải được phân loại là STOPPED
        val stoppedPoints = cleaned.filter { it.status == GpsPointStatus.STOPPED }
        assertTrue("Hầu hết các điểm phải được nhận diện là STOPPED", stoppedPoints.size >= 8)

        // Quãng đường cộng dồn phải bằng 0.0 km (triệt tiêu GPS drift)
        assertEquals("Quãng đường đứng yên không được tăng ảo", 0.0, metrics.distanceKm, 0.01)
        assertTrue("Thời gian dừng đỗ phải được ghi nhận", metrics.stopDurationMinutes >= 2L)
    }

    /**
     * Test 2: Xe di chuyển bình thường.
     * Kỳ vọng: Các điểm phân loại MOVING, quãng đường và vận tốc tính chính xác.
     */
    @Test
    fun testNormalMovingVehicle() {
        val rawPoints = mutableListOf<GpsPoint>()
        // Xe đi đều với tốc độ ~36 km/h (10 m/s), mỗi 10 giây đi được 100 mét
        // 0.001 độ vĩ ~ 111 mét
        for (i in 0..5) {
            rawPoints.add(
                GpsPoint(
                    latitude = baseLat + (i * 0.001),
                    longitude = baseLon,
                    speed = 36.0,
                    satellites = 14,
                    timestampMillis = baseTime + (i * 10_000L),
                    formattedTime = "2026-05-18 10:00:${i * 10}"
                )
            )
        }

        val cleaned = GpsCleaningPipeline.processFullPipeline(rawPoints)
        val metrics = GpsCleaningPipeline.calculateCleanedTripMetrics(cleaned)

        val movingPoints = cleaned.filter { it.status == GpsPointStatus.MOVING }
        assertTrue("Các điểm phải là MOVING", movingPoints.size >= 5)
        assertTrue("Quãng đường phải > 0.5 km", metrics.distanceKm in 0.5..0.6)
        assertEquals(36.0, metrics.maxSpeedKmH, 1.0)
    }

    /**
     * Test 3: GPS nhảy bất thường (GPS jump / spike).
     * Kỳ vọng: Điểm nhảy xa 2 km trong 10s được đánh dấu GPS_NOISE, không bị nối vào polyline.
     */
    @Test
    fun testAbnormalGpsJumpDetection() {
        val rawPoints = listOf(
            GpsPoint(baseLat, baseLon, 30.0, 12, baseTime, "t0"),
            GpsPoint(baseLat + 0.0005, baseLon, 30.0, 12, baseTime + 10_000L, "t1"),
            // Điểm nhảy giật: cách 0.03 độ (~3.3 km) chỉ sau 10 giây -> tốc độ suy diễn ~1200 km/h
            GpsPoint(baseLat + 0.0300, baseLon, 30.0, 4, baseTime + 20_000L, "t_spike"),
            // Điểm tiếp theo quay lại quỹ đạo bình thường
            GpsPoint(baseLat + 0.0010, baseLon, 30.0, 12, baseTime + 30_000L, "t2"),
            GpsPoint(baseLat + 0.0015, baseLon, 30.0, 12, baseTime + 40_000L, "t3")
        )

        val cleaned = GpsCleaningPipeline.processFullPipeline(rawPoints)
        val metrics = GpsCleaningPipeline.calculateCleanedTripMetrics(cleaned)

        val noisePoints = cleaned.filter { it.status == GpsPointStatus.GPS_NOISE }
        assertEquals("Phải phát hiện chính xác 1 điểm nhảy nhiễu", 1, noisePoints.size)
        assertEquals("Điểm nhảy có tọa độ tương ứng", baseLat + 0.0300, noisePoints.first().raw.latitude, 0.0001)

        // Điểm nhảy không được xuất hiện trong polyline hiển thị
        assertFalse(
            "Polyline hiển thị không được chứa điểm GPS_NOISE",
            metrics.displayPoints.any { it.latitude == baseLat + 0.0300 }
        )
        // Quãng đường không bị phóng đại do điểm nhảy 3.3 km
        assertTrue("Quãng đường phải < 0.3 km", metrics.distanceKm < 0.3)
    }

    /**
     * Test 4: Bản ghi trùng lặp (Duplicate timestamp/coordinates).
     * Kỳ vọng: Điểm trùng bị đánh dấu INVALID / Duplicate và loại bỏ khỏi tính toán.
     */
    @Test
    fun testDuplicateRecords() {
        val rawPoints = listOf(
            GpsPoint(baseLat, baseLon, 20.0, 10, baseTime, "t0"),
            // Trùng mốc thời gian và tọa độ
            GpsPoint(baseLat, baseLon, 20.0, 10, baseTime + 200L, "t0_dup"),
            GpsPoint(baseLat + 0.001, baseLon, 20.0, 10, baseTime + 15_000L, "t1")
        )

        val cleaned = GpsCleaningPipeline.processFullPipeline(rawPoints)
        val duplicates = cleaned.filter { it.status == GpsPointStatus.INVALID && it.reason?.contains("trùng lặp") == true }

        assertEquals("Phải nhận diện 1 bản ghi trùng lặp", 1, duplicates.size)
    }

    /**
     * Test 5: Thiếu GPS trong thời gian dài (GPS gap).
     * Kỳ vọng: Khoảng cách thời gian > 10 phút được đánh dấu GPS_GAP.
     */
    @Test
    fun testLongGpsGap() {
        val rawPoints = listOf(
            GpsPoint(baseLat, baseLon, 25.0, 12, baseTime, "t0"),
            GpsPoint(baseLat + 0.001, baseLon, 25.0, 12, baseTime + 20_000L, "t1"),
            // Mất tín hiệu 45 phút = 2_700_000 ms (> maxGap 10 phút)
            GpsPoint(baseLat + 0.050, baseLon, 20.0, 12, baseTime + 20_000L + 2_700_000L, "t2_after_gap"),
            GpsPoint(baseLat + 0.051, baseLon, 20.0, 12, baseTime + 40_000L + 2_700_000L, "t3")
        )

        val cleaned = GpsCleaningPipeline.processFullPipeline(rawPoints)
        val gaps = cleaned.filter { it.status == GpsPointStatus.GPS_GAP }

        assertEquals("Phải nhận diện 1 điểm sau khoảng gián đoạn GPS", 1, gaps.size)
    }

    /**
     * Test 6: Tọa độ không hợp lệ (NaN, Out of bounds, 0.0, 0.0).
     * Kỳ vọng: Đánh dấu INVALID, không gây crash ứng dụng.
     */
    @Test
    fun testInvalidCoordinates() {
        val rawPoints = listOf(
            GpsPoint(0.0, 0.0, 0.0, 0, baseTime, "zero"),
            GpsPoint(120.0, 105.0, 20.0, 5, baseTime + 10_000L, "out_of_lat"), // Lat > 90
            GpsPoint(21.0285, 205.0, 20.0, 5, baseTime + 20_000L, "out_of_lon"), // Lon > 180
            GpsPoint(Double.NaN, 105.0, 0.0, 0, baseTime + 30_000L, "nan"),
            GpsPoint(baseLat, baseLon, 25.0, 12, baseTime + 40_000L, "valid")
        )

        val cleaned = GpsCleaningPipeline.processFullPipeline(rawPoints)
        val invalidPoints = cleaned.filter { it.status == GpsPointStatus.INVALID }

        assertEquals("Phải nhận diện chính xác 4 điểm không hợp lệ", 4, invalidPoints.size)
    }
}
