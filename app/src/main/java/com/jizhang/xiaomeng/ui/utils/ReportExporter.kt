package com.jizhang.xiaomeng.ui.utils

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ReportCategory(val name: String, val amount: Double, val ratio: Float)

data class ReportPoint(val label: String, val amount: Double)

data class ReportExpense(
    val category: String,
    val note: String,
    val amount: Double,
    val date: String
)

data class ReportData(
    val title: String,
    val periodLabel: String,
    val income: Double,
    val expense: Double,
    val categories: List<ReportCategory>,
    val points: List<ReportPoint>,
    val topExpenses: List<ReportExpense>,
    val expenseChangePercent: Double? = null,
    val incomeChangePercent: Double? = null
) {
    val balance: Double get() = income - expense

    fun changeText(percent: Double?): String {
        if (percent == null) return "环比 --"
        val sign = if (percent > 0) "+" else ""
        return "环比 $sign${String.format(Locale.US, "%.1f", percent)}%"
    }
}

object ReportExporter {

    private val chartColors = intArrayOf(
        Color.parseColor("#F44336"),
        Color.parseColor("#FF9800"),
        Color.parseColor("#FFEB3B"),
        Color.parseColor("#4CAF50"),
        Color.parseColor("#00BCD4"),
        Color.parseColor("#2196F3"),
        Color.parseColor("#9C27B0"),
        Color.parseColor("#E91E63")
    )

    fun shareLongImage(context: Context, data: ReportData) {
        val bitmap = renderBitmap(data)
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val file = File(dir, "report_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.png")
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "分享收支报告"))
    }

    fun writePdf(context: Context, data: ReportData, uri: Uri) {
        val document = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
        val page = document.startPage(pageInfo)
        drawPdf(page.canvas, data)
        document.finishPage(page)
        context.contentResolver.openOutputStream(uri)?.use { document.writeTo(it) }
        document.close()
    }

    private fun renderBitmap(data: ReportData): Bitmap {
        val width = 1080
        val categoryRows = data.categories.take(6).size
        val topRows = data.topExpenses.take(5).size
        val height = 250 + 230 + 340 + 340 + topRows * 72 + 160
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        val titlePaint = textPaint(44f, Color.parseColor("#212121"), bold = true)
        val subPaint = textPaint(28f, Color.parseColor("#757575"))
        val sectionPaint = textPaint(32f, Color.parseColor("#212121"), bold = true)
        val bodyPaint = textPaint(26f, Color.parseColor("#424242"))
        val smallPaint = textPaint(22f, Color.parseColor("#757575"))

        canvas.drawText(data.title, 48f, 82f, titlePaint)
        canvas.drawText(data.periodLabel, 48f, 128f, subPaint)
        canvas.drawText("小萌记账", 48f, 176f, smallPaint)

        // 概要卡片
        val summaryRect = RectF(40f, 200f, 1040f, 390f)
        val summaryBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E3F2FD") }
        canvas.drawRoundRect(summaryRect, 24f, 24f, summaryBg)
        canvas.drawText("总收入", 80f, 260f, smallPaint)
        canvas.drawText("¥${money(data.income)}", 80f, 312f, textPaint(36f, Color.parseColor("#4CAF50"), true))
        canvas.drawText("总支出", 420f, 260f, smallPaint)
        canvas.drawText("¥${money(data.expense)}", 420f, 312f, textPaint(36f, Color.parseColor("#F44336"), true))
        canvas.drawText("结余", 760f, 260f, smallPaint)
        canvas.drawText("¥${money(data.balance)}", 760f, 312f, textPaint(36f, Color.parseColor("#212121"), true))
        canvas.drawText(
            "统计周期：${data.periodLabel}    支出${data.changeText(data.expenseChangePercent)}",
            80f, 362f, smallPaint
        )

        // 分类排行
        var y = 450f
        canvas.drawText("支出分类排行", 48f, y, sectionPaint)
        y += 30f
        val pieCenterX = 190f
        val pieCenterY = y + 150f
        val pieRadius = 120f
        val total = data.categories.sumOf { it.amount }
        if (total > 0) {
            var startAngle = -90f
            val rect = RectF(pieCenterX - pieRadius, pieCenterY - pieRadius, pieCenterX + pieRadius, pieCenterY + pieRadius)
            data.categories.take(8).forEachIndexed { index, category ->
                val sweep = category.ratio * 360f
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = chartColors[index % chartColors.size]
                    style = Paint.Style.FILL
                }
                canvas.drawArc(rect, startAngle, sweep, true, paint)
                startAngle += sweep
            }
        } else {
            canvas.drawText("暂无支出数据", 90f, pieCenterY, bodyPaint)
        }

        var legendY = y + 30f
        data.categories.take(6).forEachIndexed { index, category ->
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = chartColors[index % chartColors.size]
            }
            canvas.drawCircle(400f, legendY - 8f, 10f, paint)
            canvas.drawText(category.name, 425f, legendY, bodyPaint)
            canvas.drawText(
                "¥${money(category.amount)}  ${String.format(Locale.US, "%.1f", category.ratio * 100)}%",
                680f, legendY, smallPaint
            )
            legendY += 48f
        }
        y = pieCenterY + pieRadius + 60f

        // 趋势
        canvas.drawText(if (data.points.size > 12) "月度支出趋势" else "每日支出趋势", 48f, y, sectionPaint)
        y += 26f
        val chartLeft = 60f
        val chartRight = 1020f
        val chartTop = y
        val chartBottom = y + 220f
        drawBarChart(canvas, data.points, chartLeft, chartTop, chartRight, chartBottom, smallPaint)
        y = chartBottom + 56f

        // Top 支出
        canvas.drawText("Top 支出", 48f, y, sectionPaint)
        y += 30f
        if (data.topExpenses.isEmpty()) {
            canvas.drawText("暂无支出记录", 48f, y + 20f, bodyPaint)
            y += 40f
        } else {
            data.topExpenses.take(5).forEachIndexed { index, expense ->
                val lineY = y + 24f
                canvas.drawText("${index + 1}. ${expense.category}", 48f, lineY, bodyPaint)
                canvas.drawText(
                    listOf(expense.note, expense.date).filter { it.isNotBlank() }.joinToString(" · "),
                    240f, lineY, smallPaint
                )
                canvas.drawText("¥${money(expense.amount)}", 900f, lineY, bodyPaint)
                y += 60f
            }
        }

        canvas.drawText(
            "由小萌记账生成 · ${SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())}",
            48f, height - 60f, smallPaint
        )
        return bitmap
    }

    private fun drawPdf(canvas: Canvas, data: ReportData) {
        canvas.drawColor(Color.WHITE)
        val titlePaint = textPaint(20f, Color.parseColor("#212121"), true)
        val subPaint = textPaint(11f, Color.parseColor("#757575"))
        val sectionPaint = textPaint(14f, Color.parseColor("#212121"), true)
        val bodyPaint = textPaint(10f, Color.parseColor("#424242"))

        canvas.drawText("小萌记账 · 收支报告", 40f, 50f, titlePaint)
        canvas.drawText(data.periodLabel, 40f, 70f, subPaint)

        val summaryBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E3F2FD") }
        canvas.drawRoundRect(RectF(40f, 88f, 555f, 168f), 10f, 10f, summaryBg)
        canvas.drawText("收入", 60f, 115f, subPaint)
        canvas.drawText("¥${money(data.income)}", 60f, 138f, textPaint(13f, Color.parseColor("#4CAF50"), true))
        canvas.drawText("支出", 230f, 115f, subPaint)
        canvas.drawText("¥${money(data.expense)}", 230f, 138f, textPaint(13f, Color.parseColor("#F44336"), true))
        canvas.drawText("结余", 400f, 115f, subPaint)
        canvas.drawText("¥${money(data.balance)}", 400f, 138f, textPaint(13f, Color.parseColor("#212121"), true))
        canvas.drawText(
            "支出${data.changeText(data.expenseChangePercent)}",
            60f, 160f, subPaint
        )

        var y = 200f
        canvas.drawText("支出分类", 40f, y, sectionPaint)
        y += 14f
        val total = data.categories.sumOf { it.amount }
        if (total > 0) {
            val rect = RectF(44f, y, 184f, y + 140f)
            var start = -90f
            data.categories.take(8).forEachIndexed { index, category ->
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = chartColors[index % chartColors.size]
                    style = Paint.Style.FILL
                }
                canvas.drawArc(rect, start, category.ratio * 360f, true, paint)
                start += category.ratio * 360f
            }
        }
        var legendY = y + 18f
        data.categories.take(8).forEachIndexed { index, category ->
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = chartColors[index % chartColors.size] }
            canvas.drawCircle(230f, legendY - 4f, 4f, paint)
            canvas.drawText(category.name, 242f, legendY, bodyPaint)
            canvas.drawText(
                "¥${money(category.amount)}  ${String.format(Locale.US, "%.1f", category.ratio * 100)}%",
                380f, legendY, bodyPaint
            )
            legendY += 20f
        }
        y += 175f

        canvas.drawText("支出趋势", 40f, y, sectionPaint)
        y += 12f
        drawBarChart(canvas, data.points, 50f, y, 545f, y + 110f, bodyPaint)
        y += 150f

        canvas.drawText("Top 支出", 40f, y, sectionPaint)
        y += 18f
        if (data.topExpenses.isEmpty()) {
            canvas.drawText("暂无支出记录", 40f, y, bodyPaint)
        } else {
            data.topExpenses.take(5).forEachIndexed { index, expense ->
                canvas.drawText("${index + 1}. ${expense.category}", 40f, y, bodyPaint)
                canvas.drawText(
                    listOf(expense.note, expense.date).filter { it.isNotBlank() }.joinToString(" · "),
                    140f, y, bodyPaint
                )
                canvas.drawText("¥${money(expense.amount)}", 470f, y, bodyPaint)
                y += 22f
            }
        }

        canvas.drawText(
            "由小萌记账生成 · ${SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())}",
            40f, 815f, subPaint
        )
    }

    private fun drawBarChart(
        canvas: Canvas,
        points: List<ReportPoint>,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        labelPaint: Paint
    ) {
        if (points.isEmpty()) return
        val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E0E0E0")
            strokeWidth = 2f
        }
        canvas.drawLine(left, bottom, right, bottom, axisPaint)

        val maxValue = points.maxOfOrNull { it.amount }?.coerceAtLeast(1.0) ?: 1.0
        val gap = 8f
        val barWidth = ((right - left) - gap * (points.size - 1)) / points.size
        val chartHeight = bottom - top

        points.forEachIndexed { index, point ->
            val barHeight = (point.amount / maxValue * chartHeight).toFloat()
            val barLeft = left + index * (barWidth + gap)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#F44336")
                alpha = 220
            }
            canvas.drawRoundRect(
                RectF(barLeft, bottom - barHeight, barLeft + barWidth, bottom),
                barWidth.coerceAtMost(8f) / 2f,
                barWidth.coerceAtMost(8f) / 2f,
                paint
            )
            // 标签过密时隔几个显示一个
            val step = if (points.size > 16) 5 else if (points.size > 8) 2 else 1
            if (index % step == 0) {
                val textWidth = labelPaint.measureText(point.label)
                canvas.drawText(point.label, barLeft + barWidth / 2f - textWidth / 2f, bottom + 24f, labelPaint)
            }
        }
    }

    private fun textPaint(size: Float, color: Int, bold: Boolean = false): Paint {
        return Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color
            typeface = if (bold) Typeface.create(Typeface.DEFAULT, Typeface.BOLD) else Typeface.DEFAULT
        }
    }

    private fun money(value: Double): String = String.format(Locale.US, "%.2f", value)
}
