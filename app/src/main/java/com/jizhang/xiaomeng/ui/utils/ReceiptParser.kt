package com.jizhang.xiaomeng.ui.utils

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * 从票据 OCR 文本中提取金额、日期与商户，用于预填记账表单。
 */
object ReceiptParser {

    data class ReceiptInfo(
        val amount: Double,
        val date: Date?,
        val merchant: String?
    )

    private val numberRegex = Regex("""\d{1,3}(?:,\d{3})+(?:\.\d{1,2})?|\d+(?:\.\d{1,2})?""")
    private val dateRegex = Regex("""(\d{4})[-/年.](\d{1,2})[-/月.](\d{1,2})""")
    private val longDigitsRegex = Regex("""\d{6,}""")

    private val amountKeywords = listOf("实付", "合计", "总计", "应付", "小计", "金额", "消费")

    fun parse(text: String): ReceiptInfo? {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return null

        val amount = extractAmount(lines) ?: return null
        return ReceiptInfo(
            amount = amount,
            date = extractDate(lines),
            merchant = extractMerchant(lines)
        )
    }

    private fun extractAmount(lines: List<String>): Double? {
        for (keyword in amountKeywords) {
            val line = lines.firstOrNull { it.contains(keyword) } ?: continue
            val numbers = numbersIn(line)
            numbers.maxOrNull()?.let { if (it > 0) return it }
        }
        return lines
            .flatMap { numbersIn(it) }
            .filter { it > 0 && it < 1_000_000 }
            .maxOrNull()
    }

    private fun numbersIn(line: String): List<Double> {
        val cleaned = line
            .replace(dateRegex, " ")
            .replace(longDigitsRegex, " ")
        return numberRegex.findAll(cleaned)
            .mapNotNull { it.value.replace(",", "").toDoubleOrNull() }
            .toList()
    }

    private fun extractDate(lines: List<String>): Date? {
        for (line in lines) {
            val match = dateRegex.find(line) ?: continue
            val year = match.groupValues[1].toIntOrNull() ?: continue
            val month = match.groupValues[2].toIntOrNull() ?: continue
            val day = match.groupValues[3].toIntOrNull() ?: continue
            if (month !in 1..12 || day !in 1..31) continue

            val calendar = Calendar.getInstance().apply {
                set(Calendar.YEAR, year)
                set(Calendar.MONTH, month - 1)
                set(Calendar.DAY_OF_MONTH, day)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            return calendar.time
        }
        // 兼容 OCR 把日期识别成分隔符缺失的情况，例如 2026年11月16日
        val loose = SimpleDateFormat("yyyyMMdd", Locale.getDefault())
        return lines.firstNotNullOfOrNull { line ->
            val digits = line.filter { it.isDigit() }
            if (digits.length == 8) {
                runCatching { loose.parse(digits) }.getOrNull()
            } else {
                null
            }
        }
    }

    private fun extractMerchant(lines: List<String>): String? {
        val keywords = listOf("商户", "商家", "门店", "店铺")
        lines.firstOrNull { line ->
            keywords.any { line.contains(it) } && line.length <= 30
        }?.let { line ->
            val value = line.substringAfter("：").substringAfter(":")
            return (value.ifBlank { line }).trim().take(24)
        }

        val ignored = listOf("发票", "小票", "电子", "收据", "订单", "支付", "微信", "支付宝")
        return lines.firstOrNull { line ->
            line.length in 2..24 &&
                line.any { it.isLetter() } &&
                ignored.none { line.contains(it) } &&
                !line.first().isDigit()
        }?.take(24)
    }
}
