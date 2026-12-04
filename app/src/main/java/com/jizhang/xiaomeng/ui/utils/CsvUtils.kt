package com.jizhang.xiaomeng.ui.utils

import com.jizhang.xiaomeng.data.model.Account
import com.jizhang.xiaomeng.data.model.Category
import com.jizhang.xiaomeng.data.model.Transaction
import com.jizhang.xiaomeng.data.model.TransactionType
import java.io.InputStream
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CsvUtils {

    private const val CSV_HEADER = "id,type,amount,category_name,note,date,created_at,account,external_id"

    /** 单条解析结果，尚未绑定分类与账户 */
    data class ParsedRecord(
        val amount: Double,
        val type: TransactionType,
        val note: String,
        val date: Date,
        val externalId: String? = null,
        val categoryName: String? = null
    )

    data class ParseResult(
        val records: List<ParsedRecord>,
        val totalLines: Int,
        val failedCount: Int,
        val format: CsvFormat
    )

    data class ImportResult(
        val transactions: List<Transaction>,
        val totalLines: Int,
        val successCount: Int,
        val failedCount: Int,
        val skippedCount: Int = 0,
        val format: CsvFormat
    )

    fun exportToCsv(
        transactions: List<Transaction>,
        categories: List<Category>,
        accounts: List<Account>,
        outputStream: OutputStream
    ): Int {
        val categoryMap = categories.associateBy { it.id }
        val accountMap = accounts.associateBy { it.id }
        val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
        var count = 0

        OutputStreamWriter(outputStream).use { writer ->
            writer.write(CSV_HEADER)
            writer.write("\n")

            for (transaction in transactions) {
                val categoryName = categoryMap[transaction.categoryId]?.name ?: "未知分类"
                val accountName = transaction.accountId?.let { accountMap[it]?.name } ?: ""
                val line = listOf(
                    transaction.id.toString(),
                    transaction.type.name,
                    String.format(Locale.US, "%.2f", transaction.amount),
                    escapeCsv(categoryName),
                    escapeCsv(transaction.note),
                    dateFormat.format(transaction.date),
                    dateFormat.format(transaction.createdAt),
                    escapeCsv(accountName),
                    escapeCsv(transaction.externalId ?: "")
                ).joinToString(",")
                writer.write(line)
                writer.write("\n")
                count++
            }
            writer.flush()
        }
        return count
    }

    /**
     * 解析账单文件，兼容支付宝、微信/QQ、小萌记账导出格式。
     * 支付宝/微信账单表头前可能有多行说明文字，会先定位真正的表头。
     */
    fun parseFile(inputStream: InputStream): ParseResult {
        val content = inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            .removePrefix("\uFEFF")
        val rows = parseCsv(content)
        if (rows.isEmpty()) {
            return ParseResult(emptyList(), 0, 0, CsvFormat.CUSTOM)
        }

        val headerIndex = findHeaderIndex(rows)
        val format = detectFormat(rows.getOrNull(headerIndex))
        val header = if (headerIndex >= 0) rows[headerIndex] else null
        val dataRows = rows.drop(headerIndex + 1)

        val records = mutableListOf<ParsedRecord>()
        var totalLines = 0
        var failedCount = 0

        dataRows.forEach { row ->
            if (row.all { it.isBlank() }) return@forEach
            totalLines++

            // “不计收支”等行直接跳过，不计入失败
            if (format != CsvFormat.CUSTOM) {
                val map = buildColumnMap(header ?: emptyList())
                val direction = columnValue(row, map, "收/支")
                    ?: columnValue(row, map, "收支类型")
                    ?: columnValue(row, map, "收支")
                if (direction != null && normalizeDirection(direction) == null) {
                    return@forEach
                }
            }

            val record = when (format) {
                CsvFormat.CUSTOM -> parseCustomRow(row, header)
                CsvFormat.ALIPAY, CsvFormat.WECHAT, CsvFormat.QQ -> parseWalletsRow(row, header, format)
            }
            if (record != null) records.add(record) else failedCount++
        }

        return ParseResult(
            records = records,
            totalLines = totalLines,
            failedCount = failedCount,
            format = format
        )
    }

    fun buildTransactions(
        records: List<ParsedRecord>,
        categories: List<Category>,
        accountId: Long?
    ): List<Transaction> {
        return records.mapNotNull { record ->
            if (record.amount <= 0) return@mapNotNull null
            val matched = record.categoryName?.let { name ->
                categories.firstOrNull {
                    it.type == record.type && it.name.equals(name, ignoreCase = true)
                }
            }
            val category = matched
                ?: SmartCategoryMatcher.recommendCategory(record.note, record.type, categories)
                ?: categories.firstOrNull { it.type == record.type }
                ?: return@mapNotNull null

            Transaction(
                amount = record.amount,
                type = record.type,
                categoryId = category.id,
                note = record.note,
                date = record.date,
                accountId = accountId,
                externalId = record.externalId
            )
        }
    }

    private fun parseCustomRow(row: List<String>, header: List<String>?): ParsedRecord? {
        val map = header?.let { buildColumnMap(it) } ?: emptyMap()

        val typeStr = columnValue(row, map, "type") ?: row.getOrNull(1) ?: return null
        val amountStr = columnValue(row, map, "amount") ?: row.getOrNull(2) ?: return null
        val categoryName = columnValue(row, map, "category_name") ?: row.getOrNull(3)
        val note = columnValue(row, map, "note") ?: row.getOrNull(4) ?: ""
        val dateStr = columnValue(row, map, "date") ?: row.getOrNull(5) ?: return null
        val externalId = columnValue(row, map, "external_id")?.takeIf { it.isNotBlank() }

        val type = try {
            TransactionType.valueOf(typeStr.trim().uppercase(Locale.US))
        } catch (e: Exception) {
            return null
        }
        // 转账需要转出/转入账户信息，导出的 CSV 无法完整还原，跳过。
        if (type == TransactionType.TRANSFER) return null

        val amount = parseAmount(amountStr) ?: return null
        val date = parseDate(dateStr) ?: return null

        return ParsedRecord(
            amount = amount,
            type = type,
            note = note,
            date = date,
            externalId = externalId,
            categoryName = categoryName?.takeIf { it.isNotBlank() }
        )
    }

    private fun parseWalletsRow(
        row: List<String>,
        header: List<String>?,
        format: CsvFormat
    ): ParsedRecord? {
        if (header == null) return null
        val map = buildColumnMap(header)

        val timeStr = columnValue(row, map, "交易时间")
            ?: columnValue(row, map, "交易创建时间")
            ?: columnValue(row, map, "付款时间")
            ?: return null
        val amountStr = columnValue(row, map, "金额") ?: return null
        val directionStr = columnValue(row, map, "收/支")
            ?: columnValue(row, map, "收支类型")
            ?: columnValue(row, map, "收支")
            ?: return null

        val type = normalizeDirection(directionStr) ?: return null

        val status = columnValue(row, map, "交易状态")
            ?: columnValue(row, map, "当前状态")
            ?: ""
        val normalizedStatus = status.replace(" ", "")
        if (normalizedStatus.contains("关闭") ||
            normalizedStatus.contains("退款") ||
            normalizedStatus.contains("失败")
        ) {
            return null
        }

        val amount = parseAmount(amountStr) ?: return null
        val date = parseDate(timeStr) ?: return null

        val merchant = columnValue(row, map, "交易对方")?.trim().orEmpty()
        val product = columnValue(row, map, "商品说明")
            ?: columnValue(row, map, "商品名称")
            ?: columnValue(row, map, "商品")
            ?: ""
        val note = listOf(merchant, product.trim())
            .filter { it.isNotBlank() }
            .joinToString(" · ")
            .ifBlank {
                when (format) {
                    CsvFormat.WECHAT, CsvFormat.QQ -> "微信导入"
                    else -> "支付宝导入"
                }
            }

        val externalId = columnValue(row, map, "交易单号")
            ?: columnValue(row, map, "交易订单号")
            ?: columnValue(row, map, "交易号")
            ?: columnValue(row, map, "商户单号")

        return ParsedRecord(
            amount = amount,
            type = type,
            note = note,
            date = date,
            externalId = externalId?.trim()?.takeIf { it.isNotBlank() }
        )
    }

    private fun buildColumnMap(header: List<String>): Map<String, Int> {
        val map = mutableMapOf<String, Int>()
        header.forEachIndexed { index, cell ->
            val name = cell.trim().removePrefix("\uFEFF")
            if (name.isNotEmpty()) map[name] = index
        }
        return map
    }

    private fun columnValue(row: List<String>, map: Map<String, Int>, keyword: String): String? {
        val index = map.entries.firstOrNull { it.key.contains(keyword) }?.value ?: return null
        return row.getOrNull(index)
    }

    private fun findHeaderIndex(rows: List<List<String>>): Int {
        val limit = minOf(rows.size, 40)
        for (i in 0 until limit) {
            val joined = rows[i].joinToString(",").replace(" ", "")
            if (joined.contains("交易时间") ||
                joined.contains("收/支") ||
                joined.contains("收支类型") ||
                joined.contains("category_name") ||
                (joined.contains("type") && joined.contains("amount"))
            ) {
                return i
            }
        }
        // 无表头的旧版 CSV：第二列是 EXPENSE/INCOME
        for (i in 0 until limit) {
            val typeCell = rows[i].getOrNull(1)?.trim()?.uppercase(Locale.US)
            if (typeCell == "EXPENSE" || typeCell == "INCOME") return -1
        }
        return -1
    }

    private fun detectFormat(headerRow: List<String>?): CsvFormat {
        if (headerRow == null) return CsvFormat.CUSTOM
        val header = headerRow.joinToString(",").replace(" ", "").replace("\uFEFF", "")

        if (header.contains("category_name") ||
            (header.contains("type") && header.contains("amount"))
        ) {
            return CsvFormat.CUSTOM
        }
        if (!header.contains("收/支") && !header.contains("收支")) {
            return CsvFormat.CUSTOM
        }
        if (header.contains("收/付款方式") ||
            header.contains("商品说明") ||
            header.contains("交易订单号") ||
            header.contains("交易分类")
        ) {
            return CsvFormat.ALIPAY
        }
        if (header.contains("支付方式") ||
            header.contains("当前状态") ||
            header.contains("交易单号") ||
            header.contains("商户单号")
        ) {
            return CsvFormat.WECHAT
        }
        if (header.contains("交易金额") || header.contains("交易状态")) {
            return CsvFormat.QQ
        }
        return CsvFormat.ALIPAY
    }

    private fun normalizeDirection(raw: String): TransactionType? {
        val value = raw.replace(" ", "").replace("　", "")
        return when {
            value.startsWith("收入") -> TransactionType.INCOME
            value.startsWith("支出") -> TransactionType.EXPENSE
            else -> null
        }
    }

    private fun parseAmount(raw: String): Double? {
        val cleaned = raw
            .replace("¥", "")
            .replace("￥", "")
            .replace(",", "")
            .replace(" ", "")
            .replace("+", "")
            .trim()
        if (cleaned.isEmpty() || cleaned == "-") return null
        val value = cleaned.removePrefix("-").toDoubleOrNull() ?: return null
        return if (value > 0) value else null
    }

    private fun parseDate(raw: String): Date? {
        val value = raw.trim()
        if (value.isEmpty()) return null
        val patterns = listOf(
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd HH:mm",
            "yyyy-MM-dd",
            "yyyy/M/d HH:mm:ss",
            "yyyy/M/d HH:mm",
            "yyyy/M/d",
            "yyyy年M月d日 HH:mm:ss",
            "yyyy年M月d日 HH:mm",
            "yyyy年M月d日"
        )
        for (pattern in patterns) {
            val format = SimpleDateFormat(pattern, Locale.getDefault()).apply { isLenient = false }
            val position = ParsePosition(0)
            val parsed = format.parse(value, position)
            if (parsed != null && position.index == value.length) return parsed
        }
        return null
    }

    private fun parseCsv(content: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val cell = StringBuilder()
        var inQuotes = false
        var index = 0

        while (index < content.length) {
            val char = content[index]
            when {
                char == '"' -> {
                    if (inQuotes && index + 1 < content.length && content[index + 1] == '"') {
                        cell.append('"')
                        index++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                char == ',' && !inQuotes -> {
                    row.add(cell.toString())
                    cell.setLength(0)
                }
                (char == '\n' || char == '\r') && !inQuotes -> {
                    if (char == '\r' && index + 1 < content.length && content[index + 1] == '\n') {
                        index++
                    }
                    row.add(cell.toString())
                    cell.setLength(0)
                    if (row.any { it.isNotBlank() }) rows.add(row)
                    row = mutableListOf()
                }
                else -> cell.append(char)
            }
            index++
        }
        row.add(cell.toString())
        if (row.any { it.isNotBlank() }) rows.add(row)
        return rows
    }

    private fun escapeCsv(value: String): String {
        return if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }
    }

    enum class CsvFormat(val displayName: String) {
        CUSTOM("小萌记账"),
        ALIPAY("支付宝"),
        WECHAT("微信"),
        QQ("QQ")
    }
}
