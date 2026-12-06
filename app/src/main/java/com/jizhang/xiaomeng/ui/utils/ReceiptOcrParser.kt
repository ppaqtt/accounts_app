package com.jizhang.xiaomeng.ui.utils

import java.util.Calendar
import java.util.Date
import java.util.Locale

data class ReceiptInfo(
    val amount: Double? = null,
    val merchant: String? = null,
    val date: Date? = null
)

/**
 * 从票据 OCR 文本中提取金额、商户与日期，用于预填「记一笔」。
 */
object ReceiptOcrParser {

    private val amountRegex = Regex("""(?:¥|￥|RMB|CNY)?\s*(\d{1,3}(?:,\d{3})+|\d+)(?:\.(\d{1,2}))?""")
    private val dateRegex = Regex("""(20\d{2})\s*[年./-]\s*(\d{1,2})\s*[月./-]\s*(\d{1,2})""")
    private val amountKeywords = listOf("实付", "合计", "总计", "应付", "消费金额", "金额", "小计")
    private val merchantKeywords = listOf("商户", "店名", "商家")
    private val merchantSkipKeywords = listOf(
        "发票", "小票", "收据", "欢迎", "电话", "地址", "日期", "金额",
        "单号", "流水", "订单", "谢谢", "扫码", "支付", "微信", "支付宝"
    )

    fun parse(text: String): ReceiptInfo {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        return ReceiptInfo(
            amount = parseAmount(lines),
            merchant = parseMerchant(lines),
            date = parseDate(text)
        )
    }

    private fun parseAmount(lines: List<String>): Double? {
        // 优先取「实付 / 合计」等关键字所在行的金额
        val keywordLine = lines.firstOrNull { line ->
            amountKeywords.any { line.contains(it) } &&
                    amountRegex.containsMatchIn(line)
        }
        val prioritized = keywordLine?.let { extractAmounts(it).maxOrNull() }
        if (prioritized != null && prioritized > 0) return prioritized

        // 否则取全文中金额最大的合理数字
        return lines.flatMap { extractAmounts(it) }
            .filter { it > 0 && it < 10_000_000 }
            .maxOrNull()
    }

    private fun extractAmounts(line: String): List<Double> {
        return amountRegex.findAll(line).mapNotNull { match ->
            val integerPart = match.groupValues[1].replace(",", "")
            val decimalPart = match.groupValues[2]
            val value = if (decimalPart.isNotEmpty()) "$integerPart.$decimalPart" else integerPart
            value.toDoubleOrNull()
        }.toList()
    }

    private fun parseMerchant(lines: List<String>): String? {
        lines.firstOrNull { line ->
            merchantKeywords.any { line.contains(it) } && line.length in 2..40
        }?.let { line ->
            val value = line.substringAfter("：", line.substringAfter(":", line)).trim()
            if (value.length in 2..30) return value
        }

        return lines.firstOrNull { line ->
            line.length in 2..20 &&
                    line.any { it.isLetter() } &&
                    merchantSkipKeywords.none { line.contains(it) } &&
                    !dateRegex.containsMatchIn(line) &&
                    extractAmounts(line).isEmpty()
        }
    }

    private fun parseDate(text: String): Date? {
        val match = dateRegex.find(text) ?: return null
        val year = match.groupValues[1].toIntOrNull() ?: return null
        val month = match.groupValues[2].toIntOrNull() ?: return null
        val day = match.groupValues[3].toIntOrNull() ?: return null
        if (month !in 1..12 || day !in 1..31) return null
        return Calendar.getInstance().apply {
            set(year, month - 1, day, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.time
    }

    fun formatCurrency(currency: String, amount: Double): String {
        val symbol = ExchangeRateRepository.symbolOf(currency)
        return String.format(Locale.US, "%s%.2f", symbol, amount)
    }
}
