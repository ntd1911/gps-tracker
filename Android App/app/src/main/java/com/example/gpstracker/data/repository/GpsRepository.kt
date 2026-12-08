package com.example.gpstracker.data.repository

import android.util.Log
import com.example.gpstracker.data.api.RetrofitClient
import com.example.gpstracker.data.api.ThingSpeakApi
import com.example.gpstracker.data.model.GpsData
import com.example.gpstracker.data.model.GpsPoint
import com.example.gpstracker.data.model.GpsTrip
import com.example.gpstracker.data.model.KnownPlace
import com.example.gpstracker.data.model.TripAnomalyItem
import com.example.gpstracker.data.model.TripSegmentationEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

class GpsRepository(
    private val api: ThingSpeakApi = RetrofitClient.thingSpeakApi
) {
    private val vnTimeZone = TimeZone.getTimeZone("Asia/Ho_Chi_Minh")

    suspend fun getLatestGps(channelId: String = "3348114"): GpsData = withContext(Dispatchers.IO) {
        Log.d("GpsRepository", "Bắt đầu gọi API ThingSpeak cho channel: $channelId")
        val response = api.getLatestFeed(channelId = channelId, results = 1)
        Log.d("GpsRepository", "Đã nhận response từ ThingSpeak: $response")

        val feed = response.feeds?.firstOrNull()
            ?: throw IllegalStateException("Không tìm thấy bản ghi GPS nào từ ThingSpeak.")

        val formattedDate = formatIsoTimestamp(feed.createdAt)

        GpsData(
            latitude = feed.field1?.trim()?.ifEmpty { "--" } ?: "--",
            longitude = feed.field2?.trim()?.ifEmpty { "--" } ?: "--",
            speed = feed.field3?.trim()?.ifEmpty { "0" } ?: "0",
            satellites = feed.field4?.trim()?.ifEmpty { "0" } ?: "0",
            timestamp = formattedDate
        )
    }

    /**
     * Lấy toàn bộ lịch sử các điểm GPS từ ThingSpeak và lọc các bản ghi có tọa độ hợp lệ.
     */
    suspend fun getHistoryPoints(channelId: String = "3348114", results: Int = 8000): List<GpsPoint> = withContext(Dispatchers.IO) {
        Log.d("GpsRepository", "Bắt đầu tải lịch sử feeds từ ThingSpeak channel: $channelId, results=$results")
        val response = api.getHistoryFeeds(channelId = channelId, results = results)
        val feeds = response.feeds ?: emptyList()
        Log.d("GpsRepository", "Nhận được ${feeds.size} feeds từ ThingSpeak")

        val inputFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val outputFormat = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).apply {
            timeZone = vnTimeZone
        }

        val points = mutableListOf<GpsPoint>()
        for (feed in feeds) {
            val lat = feed.field1?.trim()?.toDoubleOrNull() ?: continue
            val lng = feed.field2?.trim()?.toDoubleOrNull() ?: continue

            // Chỉ sử dụng các điểm có tọa độ hợp lệ (loại bỏ 0.0, 0.0)
            if (lat == 0.0 && lng == 0.0) continue
            if (lat < -90.0 || lat > 90.0 || lng < -180.0 || lng > 180.0) continue

            val speed = feed.field3?.trim()?.toDoubleOrNull() ?: 0.0
            val satellites = feed.field4?.trim()?.toIntOrNull() ?: 0

            val dateObj = feed.createdAt?.let {
                try { inputFormat.parse(it) } catch (_: Exception) { null }
            }
            val timeMillis = dateObj?.time ?: 0L
            val formattedTime = dateObj?.let { outputFormat.format(it) } ?: (feed.createdAt ?: "--")

            points.add(
                GpsPoint(
                    latitude = lat,
                    longitude = lng,
                    speed = if (speed < 0) 0.0 else speed,
                    satellites = satellites,
                    timestampMillis = timeMillis,
                    formattedTime = formattedTime
                )
            )
        }

        // Sắp xếp các điểm theo thời gian tăng dần
        points.sortedBy { it.timestampMillis }
    }

    /**
     * Tự động phân đoạn và nạp các chuyến đi thực tế từ dữ liệu ThingSpeak
     */
    suspend fun loadRealTripsFromThingSpeak(
        channelId: String = "3348114",
        results: Int = 8000,
        knownPlaces: List<KnownPlace> = TripSegmentationEngine.defaultKnownPlaces,
        aiAssessments: List<TripAnomalyItem> = emptyList()
    ): List<GpsTrip> = withContext(Dispatchers.IO) {
        try {
            val rawPoints = getHistoryPoints(channelId, results)
            if (rawPoints.isEmpty()) {
                return@withContext emptyList()
            }
            val trips = TripSegmentationEngine.segmentGpsPoints(
                rawPoints = rawPoints,
                knownPlaces = knownPlaces,
                aiAssessments = aiAssessments
            )
            Log.d("GpsRepository", "Phân đoạn thành công ${trips.size} chuyến đi thực tế từ ThingSpeak.")
            trips
        } catch (e: Exception) {
            Log.e("GpsRepository", "Lỗi tải và phân đoạn dữ liệu ThingSpeak: ${e.message}", e)
            emptyList()
        }
    }

    /**
     * Tải toàn bộ các chuyến đi: kết hợp chuyến đi thực tế từ ThingSpeak và dữ liệu mô phỏng GPX
     */
    suspend fun loadAllTrips(
        context: android.content.Context,
        channelId: String = "3348114",
        knownPlaces: List<KnownPlace> = TripSegmentationEngine.defaultKnownPlaces,
        aiAssessments: List<TripAnomalyItem> = emptyList()
    ): List<GpsTrip> = withContext(Dispatchers.IO) {
        val simulatedTrips = loadSimulatedTrips(context, aiAssessments)
        val realTrips = loadRealTripsFromThingSpeak(channelId, 8000, knownPlaces, aiAssessments)

        val combined = mutableListOf<GpsTrip>()
        combined.addAll(realTrips)

        // Bổ sung các chuyến simulated nếu chưa có trùng timestamp
        for (sim in simulatedTrips) {
            if (combined.none { it.id == sim.id || (Math.abs(it.startTimeMillis - sim.startTimeMillis) < 60_000L) }) {
                combined.add(sim)
            }
        }

        // Sắp xếp chuyến mới nhất lên đầu
        combined.sortedByDescending { it.startTimeMillis }
    }

    private fun formatIsoTimestamp(isoString: String?): String {
        if (isoString.isNullOrBlank()) return "--"
        return try {
            val inputFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val date = inputFormat.parse(isoString)
            val outputFormat = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).apply {
                timeZone = vnTimeZone
            }
            date?.let { outputFormat.format(it) } ?: isoString
        } catch (_: Exception) {
            isoString
        }
    }

    /**
     * Tải 20 chuyến đi mô phỏng từ file GPX đã sinh sẵn trong assets (10 ngày liên tiếp)
     */
    fun loadSimulatedTrips(
        context: android.content.Context,
        aiAssessments: List<TripAnomalyItem> = emptyList()
    ): List<GpsTrip> {
        return try {
            val jsonString = context.assets.open("simulated_trips.json").bufferedReader().use { it.readText() }
            val array = org.json.JSONArray(jsonString)
            val list = mutableListOf<GpsTrip>()

            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val pointsArr = obj.getJSONArray("points")
                val points = mutableListOf<GpsPoint>()

                for (j in 0 until pointsArr.length()) {
                    val p = pointsArr.getJSONObject(j)
                    points.add(
                        GpsPoint(
                            latitude = p.getDouble("latitude"),
                            longitude = p.getDouble("longitude"),
                            speed = p.optDouble("speed", 0.0),
                            satellites = p.optInt("satellites", 10),
                            timestampMillis = p.optLong("timestampMillis", 0L),
                            formattedTime = p.optString("formattedTime", ""),
                            isSimulated = true,
                            tripType = p.optString("trip_type", ""),
                            activityType = p.optString("activity_type", "WALKING")
                        )
                    )
                }

                val startPt = points.firstOrNull() ?: continue
                val endPt = points.lastOrNull() ?: continue
                val tripType = obj.optString("trip_type", "")
                val defaultTripName = if (tripType == "HOME_TO_SCHOOL") "Nhà → Trường (Bách Khoa)" else "Trường (Bách Khoa) → Nhà"

                val startLocationName = if (tripType == "HOME_TO_SCHOOL") "Nhà"
                    else if (tripType == "SCHOOL_TO_HOME") "Trường (Bách Khoa)"
                    else TripSegmentationEngine.resolveLocationName(startPt.latitude, startPt.longitude)

                val endLocationName = if (tripType == "HOME_TO_SCHOOL") "Trường (Bách Khoa)"
                    else if (tripType == "SCHOOL_TO_HOME") "Nhà"
                    else TripSegmentationEngine.resolveLocationName(endPt.latitude, endPt.longitude)

                val tripId = obj.getString("id")

                // Đối chiếu với AI assessment nếu có
                val matchingAi = aiAssessments.firstOrNull { it.tripId == tripId }
                val aiStatus = matchingAi?.status ?: "NORMAL"
                val anomalyScore = matchingAi?.anomalyScore ?: 0.05
                val reasons = matchingAi?.reasons ?: emptyList()

                list.add(
                    GpsTrip(
                        id = tripId,
                        startTimeMillis = obj.getLong("startTimeMillis"),
                        endTimeMillis = obj.getLong("endTimeMillis"),
                        startTimeFormatted = obj.getString("startTimeFormatted"),
                        endTimeFormatted = obj.getString("endTimeFormatted"),
                        durationMinutes = obj.optLong("durationMinutes", 0L),
                        distanceKm = obj.optDouble("distanceKm", 0.0),
                        avgSpeedKmH = obj.optDouble("avgSpeedKmH", 0.0),
                        maxSpeedKmH = obj.optDouble("maxSpeedKmH", 0.0),
                        points = points,
                        startPoint = startPt,
                        endPoint = endPt,
                        stopCount = obj.optInt("stopCount", 0),
                        stopDurationMinutes = 0L,
                        tripType = tripType,
                        tripName = obj.optString("trip_name", defaultTripName),
                        activityType = obj.optString("activity_type", "WALKING"),
                        activityLabel = obj.optString("activity_label", "Đi bộ"),
                        isSimulated = true,
                        dateFormatted = obj.optString("dateFormatted", ""),
                        startLocationName = startLocationName,
                        endLocationName = endLocationName,
                        aiStatus = aiStatus,
                        anomalyScore = anomalyScore,
                        aiReasons = reasons
                    )
                )
            }
            Log.d("GpsRepository", "Đã nạp thành công ${list.size} chuyến đi mô phỏng từ GPX assets.")
            list
        } catch (e: Exception) {
            Log.e("GpsRepository", "Lỗi nạp simulated_trips.json từ assets", e)
            emptyList()
        }
    }
}
