package com.jizhang.xiaomeng.ui.utils

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 基于 Frankfurter（https://api.frankfurter.app，免 Key）的汇率服务。
 * 按记账日拉取外币 -> 人民币汇率，并按日期缓存（历史汇率不会变化）。
 */
class ExchangeRateRepository(context: Context) {
    private val prefs = context.getSharedPreferences("exchange_rate_prefs", Context.MODE_PRIVATE)
    private val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    suspend fun getRate(currency: String, date: Date): Double = withContext(Dispatchers.IO) {
        val from = currency.uppercase(Locale.US)
        if (from == "CNY") return@withContext 1.0

        val day = dateFormat.format(date)
        val key = "${from}_CNY_$day"
        prefs.getString(key, null)?.toDoubleOrNull()?.let { return@withContext it }

        // 优先使用记账日的历史汇率
        val historical = requestRate("https://api.frankfurter.app/$day?from=$from&to=CNY")
        if (historical != null) {
            prefs.edit().putString(key, historical.toString()).apply()
            return@withContext historical
        }

        // 当日汇率尚未发布或网络失败时，回退到最新汇率
        val latestKey = "${from}_CNY_latest"
        val latest = requestRate("https://api.frankfurter.app/latest?from=$from&to=CNY")
        if (latest != null) {
            prefs.edit().putString(latestKey, latest.toString()).apply()
            return@withContext latest
        }

        prefs.getString(latestKey, null)?.toDoubleOrNull() ?: 1.0
    }

    private fun requestRate(urlString: String): Double? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
            }
            if (connection.responseCode !in 200..299) return null
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val rate = JSONObject(body).optJSONObject("rates")?.optDouble("CNY", 0.0) ?: 0.0
            if (rate > 0) rate else null
        } catch (_: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    companion object {
        val CURRENCIES = listOf(
            "CNY", "USD", "EUR", "JPY", "GBP", "HKD",
            "KRW", "THB", "SGD", "AUD", "CAD", "MYR"
        )

        fun symbolOf(currency: String): String = when (currency.uppercase(Locale.US)) {
            "CNY" -> "¥"
            "USD" -> "$"
            "EUR" -> "€"
            "JPY" -> "JP¥"
            "GBP" -> "£"
            "HKD" -> "HK$"
            "KRW" -> "₩"
            "THB" -> "฿"
            "SGD" -> "S$"
            "AUD" -> "A$"
            "CAD" -> "C$"
            "MYR" -> "RM"
            else -> currency
        }
    }
}
