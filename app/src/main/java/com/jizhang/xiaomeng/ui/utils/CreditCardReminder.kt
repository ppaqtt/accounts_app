package com.jizhang.xiaomeng.ui.utils

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.jizhang.xiaomeng.MainActivity
import com.jizhang.xiaomeng.data.model.Account
import com.jizhang.xiaomeng.data.model.AccountType
import java.util.Calendar
import kotlin.math.min

/**
 * 信用卡还款提醒：在每月还款日前 3 天 09:00 提醒。
 */
class CreditCardReminderScheduler(private val context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun scheduleAll(accounts: List<Account>) {
        val cards = accounts.filter { it.type == AccountType.CREDIT_CARD }
        val currentIds = cards.map { it.id.toString() }.toSet()
        val previousIds = prefs.getStringSet(KEY_SCHEDULED_IDS, emptySet()) ?: emptySet()

        (previousIds - currentIds).forEach { id ->
            id.toLongOrNull()?.let { cancel(it) }
        }
        cards.forEach { schedule(it.id, it.name, it.repaymentDay) }
        prefs.edit().putStringSet(KEY_SCHEDULED_IDS, currentIds).apply()
    }

    fun schedule(accountId: Long, name: String, repaymentDay: Int) {
        if (accountId <= 0 || repaymentDay !in 1..31) return
        try {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val pendingIntent = pendingIntent(accountId, name, repaymentDay)
            val triggerAt = nextTriggerMillis(repaymentDay)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAt,
                    pendingIntent
                )
            } else {
                alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            }
        } catch (_: Exception) {
        }
    }

    private fun cancel(accountId: Long) {
        try {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(context, CreditCardReminderReceiver::class.java)
            val pending = PendingIntent.getBroadcast(
                context,
                requestCode(accountId),
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pending != null) {
                alarmManager.cancel(pending)
                pending.cancel()
            }
        } catch (_: Exception) {
        }
    }

    private fun pendingIntent(accountId: Long, name: String, repaymentDay: Int): PendingIntent {
        val intent = Intent(context, CreditCardReminderReceiver::class.java).apply {
            putExtra(EXTRA_ACCOUNT_ID, accountId)
            putExtra(EXTRA_NAME, name)
            putExtra(EXTRA_REPAYMENT_DAY, repaymentDay)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode(accountId),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        private const val PREFS_NAME = "credit_card_reminder_prefs"
        private const val KEY_SCHEDULED_IDS = "scheduled_ids"
        const val EXTRA_ACCOUNT_ID = "account_id"
        const val EXTRA_NAME = "account_name"
        const val EXTRA_REPAYMENT_DAY = "repayment_day"
        const val CHANNEL_ID = "credit_card_channel"

        private fun requestCode(accountId: Long): Int = 20000 + (accountId % 100000).toInt()

        /** 下次提醒时间：还款日前 3 天 09:00，若已过期则取下个月 */
        fun nextTriggerMillis(repaymentDay: Int, now: Long = System.currentTimeMillis()): Long {
            repeat(3) { offset ->
                val calendar = Calendar.getInstance().apply {
                    timeInMillis = now
                    add(Calendar.MONTH, offset)
                    set(
                        Calendar.DAY_OF_MONTH,
                        min(repaymentDay, getActualMaximum(Calendar.DAY_OF_MONTH))
                    )
                    set(Calendar.HOUR_OF_DAY, 9)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                    add(Calendar.DAY_OF_MONTH, -3)
                }
                if (calendar.timeInMillis > now) return calendar.timeInMillis
            }
            return now + 24 * 60 * 60 * 1000L
        }
    }
}

class CreditCardReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent == null) return
        val accountId = intent.getLongExtra(CreditCardReminderScheduler.EXTRA_ACCOUNT_ID, -1L)
        val name = intent.getStringExtra(CreditCardReminderScheduler.EXTRA_NAME) ?: "信用卡"
        val repaymentDay = intent.getIntExtra(CreditCardReminderScheduler.EXTRA_REPAYMENT_DAY, 1)

        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CreditCardReminderScheduler.CHANNEL_ID,
                "信用卡还款提醒",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "信用卡还款日前 3 天提醒"
            }
            notificationManager.createNotificationChannel(channel)
        }

        val mainIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            0,
            mainIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(
            context,
            CreditCardReminderScheduler.CHANNEL_ID
        )
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("💳 信用卡还款提醒")
            .setContentText("$name 将在 3 天后（每月 $repaymentDay 日）到还款日，请及时还款")
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        try {
            notificationManager.notify(3000 + (accountId % 1000).toInt(), notification)
        } catch (_: Exception) {
        }

        // 安排下个月的提醒
        CreditCardReminderScheduler(context).schedule(accountId, name, repaymentDay)
    }
}
