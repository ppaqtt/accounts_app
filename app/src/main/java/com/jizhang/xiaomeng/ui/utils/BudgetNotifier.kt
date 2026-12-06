package com.jizhang.xiaomeng.ui.utils

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.jizhang.xiaomeng.MainActivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 预算使用达到 80% / 100% 时发送一次通知（同一个月每个阈值只提醒一次）。
 */
class BudgetNotifier(private val context: Context) {
    private val prefs = context.getSharedPreferences("budget_notify_prefs", Context.MODE_PRIVATE)

    fun checkAndNotify(expense: Double, budget: Double) {
        if (budget <= 0) return
        val progress = expense / budget
        val monthKey = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())

        when {
            progress >= 1.0 -> notifyOnce(
                key = "${monthKey}_100",
                title = "预算已超支",
                text = "本月支出 ¥${String.format("%.2f", expense)}，已超过预算 ¥${String.format("%.2f", budget)}"
            )
            progress >= 0.8 -> notifyOnce(
                key = "${monthKey}_80",
                title = "预算使用已达 80%",
                text = "本月已支出 ¥${String.format("%.2f", expense)} / ¥${String.format("%.2f", budget)}"
            )
        }
    }

    private fun notifyOnce(key: String, title: String, text: String) {
        if (prefs.getBoolean(key, false)) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "预算提醒", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "预算达到 80% 或超支时提醒"
                }
            )
        }

        val contentIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        manager.notify(key.hashCode(), notification)
        prefs.edit().putBoolean(key, true).apply()
    }

    companion object {
        const val CHANNEL_ID = "budget_channel"
    }
}
