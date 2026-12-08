package com.example.gpstracker.notification

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.gpstracker.MainActivity

/**
 * Quản lý Thông báo Android (Push Notifications) cho Hệ thống Cảnh báo GPS
 */
object AlertNotificationManager {

    const val CHANNEL_ID = "gps_tracker_alerts_channel"
    private const val CHANNEL_NAME = "Cảnh báo Định vị GPS"
    private const val CHANNEL_DESC = "Thông báo vi phạm vùng an toàn, quá tốc độ và mất tín hiệu GPS"

    fun initNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val importance = NotificationManager.IMPORTANCE_HIGH
            val channel = NotificationChannel(CHANNEL_ID, CHANNEL_NAME, importance).apply {
                description = CHANNEL_DESC
                enableVibration(true)
                setShowBadge(true)
            }
            val notificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
            Log.d("AlertNotification", "Notification Channel đã được khởi tạo thành công.")
        }
    }

    fun showNotification(
        context: Context,
        title: String,
        message: String,
        alertType: String,
        notificationId: Int = (System.currentTimeMillis() % 100000).toInt()
    ) {
        initNotificationChannel(context)

        // Kiểm tra quyền POST_NOTIFICATIONS trên Android 13+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ActivityCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                Log.w("AlertNotification", "Quyền POST_NOTIFICATIONS chưa được cấp bởi người dùng.")
                return
            }
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val smallIcon = when (alertType) {
            "OVERSPEED" -> android.R.drawable.ic_dialog_alert
            "GEOFENCE_EXIT", "GEOFENCE_ENTER" -> android.R.drawable.ic_menu_mylocation
            "SIGNAL_LOST" -> android.R.drawable.stat_notify_error
            else -> android.R.drawable.ic_dialog_info
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(smallIcon)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        try {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
            Log.d("AlertNotification", "Đã gửi thông báo: $title - $message")
        } catch (e: SecurityException) {
            Log.e("AlertNotification", "Lỗi bảo mật khi gửi notification", e)
        }
    }
}
