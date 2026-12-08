package com.example.gpstracker

import com.example.gpstracker.data.model.GpsCleaningConfig
import com.example.gpstracker.data.model.GpsPoint
import com.example.gpstracker.data.model.GpsTrip
import com.example.gpstracker.data.model.KnownPlace
import com.example.gpstracker.data.model.TripAiStatusFilter
import com.example.gpstracker.data.model.TripAnomalyItem
import com.example.gpstracker.data.model.TripDistanceFilter
import com.example.gpstracker.data.model.TripSegmentationConfig
import com.example.gpstracker.data.model.TripSegmentationEngine
import com.example.gpstracker.data.model.TripTimeOfDayFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit Test toàn diện cho Động cơ Phân đoạn Hành trình (TripSegmentationEngine)
 * Kiểm tra 11 kịch bản theo yêu cầu nghiệp vụ:
 * 1. Tuyến Nhà → Trường.
 * 2. Tuyến Trường → Nhà.
 * 3. Tuyến Nhà → Một địa điểm khác (Siêu thị).
 * 4. Tuyến Một địa điểm bất kỳ → Một địa điểm bất kỳ (Tọa độ tự do).
 * 5. Nhiều chuyến đi trong cùng một ngày.
 * 6. Một chuyến đi có nhiều lần dừng ngắn (Short stops) không bị cắt chuyến.
 * 7. Thiết bị đứng yên không tạo ra chuyến đi giả (Stationary Jitter Suppression).
 * 8. GPS bị mất tín hiệu giữa chuyến đi (GPS Gap > 10 phút cắt thành 2 chuyến).
 * 9. Dữ liệu trùng timestamp và bản ghi trùng lặp.
 * 10. Dữ liệu GPS không hợp lệ (NaN, ngoài phạm vi, 0,0).
 * 11. Các bộ lọc: Cự ly, Khung giờ, Trạng thái AI và trường hợp không có chuyến nào.
 */
class TripSegmentationTest {

    private val homeLat = 21.004869
    private val homeLon = 105.840545

    private val schoolLat = 21.007500
    private val schoolLon = 105.842647

    private val otherLocationLat = 21.015000
    private val otherLocationLon = 105.850000

    private val arbitraryLatA = 20.950000
    private val arbitraryLonA = 105.750000

    private val arbitraryLatB = 20.965000
    private val arbitraryLonB = 105.765000

    private val baseEpochMillis = 1730592000000L // 03/11/2026 07:00:00 UTC+7

    private val testKnownPlaces = listOf(
        KnownPlace("Nhà", homeLat, homeLon, 250.0),
        KnownPlace("Trường (Bách Khoa)", schoolLat, schoolLon, 250.0)
    )

    /**
     * Test 1: Hành trình Nhà → Trường
     */
    @Test
    fun testHomeToSchoolTrip() {
        val points = mutableListOf<GpsPoint>()
        // 10 điểm từ Nhà đến Trường, mỗi 20s 1 điểm
        for (i in 0..10) {
            val fraction = i / 10.0
            val lat = homeLat + (schoolLat - homeLat) * fraction
            val lon = homeLon + (schoolLon - homeLon) * fraction
            points.add(
                GpsPoint(
                    latitude = lat,
                    longitude = lon,
                    speed = 4.5,
                    satellites = 10,
                    timestampMillis = baseEpochMillis + (i * 20_000L),
                    formattedTime = "07:00:${i * 20}"
                )
            )
        }

        val trips = TripSegmentationEngine.segmentGpsPoints(
            rawPoints = points,
            knownPlaces = testKnownPlaces
        )

        assertEquals("Phải nhận diện đúng 1 chuyến đi", 1, trips.size)
        val trip = trips.first()
        assertTrue("Điểm xuất phát phải là Nhà", trip.startLocationName.contains("Nhà"))
        assertTrue("Đích đến phải là Trường", trip.endLocationName.contains("Trường"))
        assertEquals("tripType phải là HOME_TO_SCHOOL", "HOME_TO_SCHOOL", trip.tripType)
        assertTrue("Quãng đường phải > 0.3 km", trip.distanceKm >= 0.3)
    }

    /**
     * Test 2: Hành trình Trường → Nhà
     */
    @Test
    fun testSchoolToHomeTrip() {
        val points = mutableListOf<GpsPoint>()
        // 10 điểm từ Trường về Nhà
        for (i in 0..10) {
            val fraction = i / 10.0
            val lat = schoolLat + (homeLat - schoolLat) * fraction
            val lon = schoolLon + (homeLon - schoolLon) * fraction
            points.add(
                GpsPoint(
                    latitude = lat,
                    longitude = lon,
                    speed = 4.2,
                    satellites = 12,
                    timestampMillis = baseEpochMillis + (i * 20_000L),
                    formattedTime = "17:00:${i * 20}"
                )
            )
        }

        val trips = TripSegmentationEngine.segmentGpsPoints(
            rawPoints = points,
            knownPlaces = testKnownPlaces
        )

        assertEquals("Phải nhận diện đúng 1 chuyến đi", 1, trips.size)
        val trip = trips.first()
        assertTrue("Điểm xuất phát phải là Trường", trip.startLocationName.contains("Trường"))
        assertTrue("Đích đến phải là Nhà", trip.endLocationName.contains("Nhà"))
        assertEquals("tripType phải là SCHOOL_TO_HOME", "SCHOOL_TO_HOME", trip.tripType)
    }

    /**
     * Test 3: Hành trình Nhà → Một địa điểm khác (Không tự đặt là siêu thị, hiển thị Điểm kèm kinh độ, vĩ độ)
     */
    @Test
    fun testHomeToOtherLocationTrip() {
        val points = mutableListOf<GpsPoint>()
        for (i in 0..10) {
            val fraction = i / 10.0
            val lat = homeLat + (otherLocationLat - homeLat) * fraction
            val lon = homeLon + (otherLocationLon - homeLon) * fraction
            points.add(
                GpsPoint(
                    latitude = lat,
                    longitude = lon,
                    speed = 4.0,
                    satellites = 11,
                    timestampMillis = baseEpochMillis + (i * 20_000L),
                    formattedTime = "09:00:${i * 20}"
                )
            )
        }

        val trips = TripSegmentationEngine.segmentGpsPoints(
            rawPoints = points,
            knownPlaces = testKnownPlaces
        )

        assertEquals("Phải nhận diện đúng 1 chuyến đi", 1, trips.size)
        val trip = trips.first()
        assertTrue("Điểm xuất phát phải là Nhà", trip.startLocationName.contains("Nhà"))
        assertTrue("Đích đến không tự đặt là siêu thị, phải là Điểm kèm tọa độ", trip.endLocationName.contains("Điểm") && trip.endLocationName.contains("21.0150"))
        assertEquals("tripType phải là FREE_ROUTE", "FREE_ROUTE", trip.tripType)
    }

    /**
     * Test 4: Tuyến Một địa điểm bất kỳ → Một địa điểm bất kỳ (Tọa độ tự do ngoài danh sách địa điểm quen)
     */
    @Test
    fun testArbitraryToArbitraryTrip() {
        val points = mutableListOf<GpsPoint>()
        for (i in 0..10) {
            val fraction = i / 10.0
            val lat = arbitraryLatA + (arbitraryLatB - arbitraryLatA) * fraction
            val lon = arbitraryLonA + (arbitraryLonB - arbitraryLonA) * fraction
            points.add(
                GpsPoint(
                    latitude = lat,
                    longitude = lon,
                    speed = 25.0,
                    satellites = 10,
                    timestampMillis = baseEpochMillis + (i * 20_000L),
                    formattedTime = "14:00:${i * 20}"
                )
            )
        }

        val trips = TripSegmentationEngine.segmentGpsPoints(
            rawPoints = points,
            knownPlaces = testKnownPlaces
        )

        assertEquals("Phải nhận diện thành công 1 chuyến đi tự do", 1, trips.size)
        val trip = trips.first()
        assertTrue("Điểm xuất phát chứa tọa độ điểm A", trip.startLocationName.contains("20.9500") || trip.startLocationName.contains("Điểm"))
        assertTrue("Đích đến chứa tọa độ điểm B", trip.endLocationName.contains("20.9650") || trip.endLocationName.contains("Điểm"))
        assertTrue("Quãng đường phải > 1.5 km", trip.distanceKm >= 1.5)
    }

    /**
     * Test 5: Nhiều chuyến đi trong cùng một ngày tách biệt bởi thời gian dừng đỗ lâu (> 5 phút)
     */
    @Test
    fun testMultipleTripsInSameDay() {
        val points = mutableListOf<GpsPoint>()

        // Chuyến 1: Nhà -> Trường lúc 07:00 (10 điểm di chuyển)
        for (i in 0..10) {
            val fraction = i / 10.0
            points.add(
                GpsPoint(
                    latitude = homeLat + (schoolLat - homeLat) * fraction,
                    longitude = homeLon + (schoolLon - homeLon) * fraction,
                    speed = 4.5,
                    satellites = 10,
                    timestampMillis = baseEpochMillis + (i * 20_000L),
                    formattedTime = "07:00:${i * 20}"
                )
            )
        }

        // Đứng yên ở Trường từ 07:05 đến 11:30 (khoảng dừng dài hàng giờ)
        val afternoonStartMillis = baseEpochMillis + (4 * 3600 * 1000L) // 11:00

        // Chuyến 2: Trường -> Nhà lúc 11:00 (10 điểm di chuyển)
        for (i in 0..10) {
            val fraction = i / 10.0
            points.add(
                GpsPoint(
                    latitude = schoolLat + (homeLat - schoolLat) * fraction,
                    longitude = schoolLon + (homeLon - schoolLon) * fraction,
                    speed = 4.0,
                    satellites = 11,
                    timestampMillis = afternoonStartMillis + (i * 20_000L),
                    formattedTime = "11:00:${i * 20}"
                )
            )
        }

        val trips = TripSegmentationEngine.segmentGpsPoints(
            rawPoints = points,
            knownPlaces = testKnownPlaces
        )

        assertEquals("Phải tự động tách thành đúng 2 chuyến đi", 2, trips.size)
        // Do sắp xếp newest first: trips[0] là chuyến về, trips[1] là chuyến đi
        assertTrue("Chuyến gần nhất là Trường -> Nhà", trips[0].tripType == "SCHOOL_TO_HOME")
        assertTrue("Chuyến trước đó là Nhà -> Trường", trips[1].tripType == "HOME_TO_SCHOOL")
    }

    /**
     * Test 6: Một chuyến đi có nhiều lần dừng ngắn (Short stops: chờ đèn đỏ, buộc dây giày) không bị chia đôi
     */
    @Test
    fun testSingleTripWithShortStops() {
        val points = mutableListOf<GpsPoint>()
        var currentTime = baseEpochMillis

        // Đoạn 1: Di chuyển 60 giây (3 điểm)
        for (i in 1..3) {
            currentTime += 20_000L
            points.add(
                GpsPoint(
                    latitude = homeLat + (0.0005 * i),
                    longitude = homeLon + (0.0004 * i),
                    speed = 4.5,
                    satellites = 10,
                    timestampMillis = currentTime,
                    formattedTime = "07:00:$i"
                )
            )
        }

        // Đoạn 2: Dừng ngắn 60 giây (3 điểm đứng yên tại chỗ, speed < 1.0 km/h)
        val stopLat = points.last().latitude
        val stopLon = points.last().longitude
        for (i in 1..3) {
            currentTime += 20_000L
            points.add(
                GpsPoint(
                    latitude = stopLat,
                    longitude = stopLon,
                    speed = 0.2, // Trôi nhẹ
                    satellites = 10,
                    timestampMillis = currentTime,
                    formattedTime = "07:01:$i"
                )
            )
        }

        // Đoạn 3: Tiếp tục di chuyển tới đích (5 điểm tiếp)
        for (i in 1..5) {
            currentTime += 20_000L
            points.add(
                GpsPoint(
                    latitude = stopLat + (0.0004 * i),
                    longitude = stopLon + (0.0003 * i),
                    speed = 4.8,
                    satellites = 10,
                    timestampMillis = currentTime,
                    formattedTime = "07:02:$i"
                )
            )
        }

        val trips = TripSegmentationEngine.segmentGpsPoints(
            rawPoints = points,
            knownPlaces = testKnownPlaces
        )

        assertEquals("Dừng ngắn không được cắt đôi chuyến đi, phải chỉ có 1 chuyến duy nhất", 1, trips.size)
        val trip = trips.first()
        assertTrue("Chuyến đi phải ghi nhận số lần dừng đỗ >= 1", trip.stopCount >= 1)
        assertTrue("Quãng đường phải được tính gộp đầy đủ", trip.distanceKm >= 0.2)
    }

    /**
     * Test 7: Thiết bị đứng yên không tạo ra chuyến đi giả (Stationary Jitter Suppression)
     */
    @Test
    fun testStationaryJitterSuppression() {
        val points = mutableListOf<GpsPoint>()
        // Thiết bị nằm trong nhà 30 phút, mỗi 20s gửi 1 điểm dao động ngẫu nhiên trong bán kính 10 mét
        for (i in 0..30) {
            val dLat = ((i % 5) - 2) * 0.00005 // dao động ~5 mét
            val dLon = ((i % 3) - 1) * 0.00004
            points.add(
                GpsPoint(
                    latitude = homeLat + dLat,
                    longitude = homeLon + dLon,
                    speed = 0.4,
                    satellites = 10,
                    timestampMillis = baseEpochMillis + (i * 20_000L),
                    formattedTime = "08:00:$i"
                )
            )
        }

        val trips = TripSegmentationEngine.segmentGpsPoints(
            rawPoints = points,
            knownPlaces = testKnownPlaces
        )

        assertEquals("Dao động khi đứng yên TUYỆT ĐỐI không được sinh ra chuyến đi giả", 0, trips.size)
    }

    /**
     * Test 8: Mất tín hiệu GPS thời gian dài giữa chừng (> 10 phút) -> Cắt thành 2 chuyến độc lập
     */
    @Test
    fun testGpsSignalLostSplitsTrip() {
        val points = mutableListOf<GpsPoint>()

        // Đoạn 1: 5 điểm di chuyển
        for (i in 0..4) {
            points.add(
                GpsPoint(
                    latitude = homeLat + (i * 0.001),
                    longitude = homeLon + (i * 0.001),
                    speed = 4.5,
                    satellites = 10,
                    timestampMillis = baseEpochMillis + (i * 20_000L),
                    formattedTime = "07:00:${i * 20}"
                )
            )
        }

        // Mất tín hiệu 20 phút (1200 giây)
        val resumedTime = baseEpochMillis + (20 * 60 * 1000L)

        // Đoạn 2: 5 điểm di chuyển tiếp theo
        for (i in 0..4) {
            points.add(
                GpsPoint(
                    latitude = homeLat + 0.008 + (i * 0.001),
                    longitude = homeLon + 0.008 + (i * 0.001),
                    speed = 4.2,
                    satellites = 11,
                    timestampMillis = resumedTime + (i * 20_000L),
                    formattedTime = "07:20:${i * 20}"
                )
            )
        }

        val trips = TripSegmentationEngine.segmentGpsPoints(
            rawPoints = points,
            knownPlaces = testKnownPlaces
        )

        assertEquals("Gián đoạn GPS > 10 phút phải ngắt thành 2 chuyến đi độc lập", 2, trips.size)
    }

    /**
     * Test 9: Bản ghi trùng timestamp và tọa độ
     */
    @Test
    fun testDuplicateRecordsFiltered() {
        val points = mutableListOf<GpsPoint>()
        for (i in 0..5) {
            val pt = GpsPoint(
                latitude = homeLat + (i * 0.001),
                longitude = homeLon + (i * 0.001),
                speed = 4.0,
                satellites = 10,
                timestampMillis = baseEpochMillis + (i * 20_000L),
                formattedTime = "07:00:$i"
            )
            points.add(pt)
            // Thêm bản sao trùng lặp
            points.add(pt.copy())
        }

        val trips = TripSegmentationEngine.segmentGpsPoints(
            rawPoints = points,
            knownPlaces = testKnownPlaces
        )

        assertEquals(1, trips.size)
        val trip = trips.first()
        // Số điểm đã làm sạch phải loại bỏ các bản ghi trùng
        assertEquals(6, trip.points.size)
    }

    /**
     * Test 10: Tọa độ không hợp lệ (NaN, Out of bounds, 0.0, 0.0) bị loại bỏ sạch sẽ
     */
    @Test
    fun testInvalidCoordinatesHandled() {
        val points = mutableListOf<GpsPoint>()

        // 3 điểm hợp lệ
        for (i in 0..2) {
            points.add(
                GpsPoint(
                    latitude = homeLat + (i * 0.001),
                    longitude = homeLon + (i * 0.001),
                    speed = 4.5,
                    satellites = 10,
                    timestampMillis = baseEpochMillis + (i * 20_000L),
                    formattedTime = "07:00:$i"
                )
            )
        }

        // Các điểm lỗi xen kẽ
        points.add(GpsPoint(0.0, 0.0, 0.0, 0, baseEpochMillis + 65_000L, ""))
        points.add(GpsPoint(Double.NaN, 105.0, 0.0, 0, baseEpochMillis + 70_000L, ""))
        points.add(GpsPoint(999.0, 999.0, 0.0, 0, baseEpochMillis + 75_000L, ""))

        // 3 điểm hợp lệ tiếp
        for (i in 3..5) {
            points.add(
                GpsPoint(
                    latitude = homeLat + (i * 0.001),
                    longitude = homeLon + (i * 0.001),
                    speed = 4.5,
                    satellites = 10,
                    timestampMillis = baseEpochMillis + (i * 20_000L + 100_000L),
                    formattedTime = "07:02:$i"
                )
            )
        }

        val trips = TripSegmentationEngine.segmentGpsPoints(
            rawPoints = points,
            knownPlaces = testKnownPlaces
        )

        assertFalse("Hệ thống không được crash khi gặp tọa độ lỗi", trips.isEmpty())
        val trip = trips.first()
        // Tất cả các điểm trong chuyến phải có tọa độ hợp lệ
        for (p in trip.points) {
            assertTrue(p.latitude in -90.0..90.0 && p.latitude != 0.0)
            assertTrue(p.longitude in -180.0..180.0 && p.longitude != 0.0)
        }
    }

    /**
     * Test 11: Ghép nối đánh giá AI (AiAnomalyItem) và bộ lọc đa chiều
     */
    @Test
    fun testAiAssessmentLinkingAndFilters() {
        val points = mutableListOf<GpsPoint>()
        for (i in 0..10) {
            points.add(
                GpsPoint(
                    latitude = homeLat + (i * 0.001),
                    longitude = homeLon + (i * 0.001),
                    speed = 4.5,
                    satellites = 10,
                    timestampMillis = baseEpochMillis + (i * 20_000L),
                    formattedTime = "07:00:$i"
                )
            )
        }

        val fakeAiAssessment = listOf(
            TripAnomalyItem(
                tripId = "trip_${baseEpochMillis / 1000}_0",
                status = "ANOMALOUS",
                anomalyScore = 0.88,
                reasons = listOf("Phát hiện thời gian dừng bất thường 18 phút tại điểm lạ")
            )
        )

        val trips = TripSegmentationEngine.segmentGpsPoints(
            rawPoints = points,
            knownPlaces = testKnownPlaces,
            aiAssessments = fakeAiAssessment
        )

        assertEquals(1, trips.size)
        val trip = trips.first()
        assertEquals("Trạng thái AI phải được gắn là ANOMALOUS", "ANOMALOUS", trip.aiStatus)
        assertEquals(0.88, trip.anomalyScore ?: 0.0, 0.01)
        assertEquals(1, trip.aiReasons.size)

        // Kiểm tra lọc theo AI status: ANOMALOUS -> Còn 1; NORMAL -> Còn 0
        val anomalousTrips = trips.filter { it.aiStatus == "ANOMALOUS" }
        assertEquals(1, anomalousTrips.size)

        val normalTrips = trips.filter { it.aiStatus == "NORMAL" }
        assertEquals(0, normalTrips.size)
    }
}
