package com.jizhang.xiaomeng.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jizhang.xiaomeng.data.model.Transaction
import com.jizhang.xiaomeng.data.model.TransactionType
import com.jizhang.xiaomeng.ui.utils.ReportCategory
import com.jizhang.xiaomeng.ui.utils.ReportData
import com.jizhang.xiaomeng.ui.utils.ReportExpense
import com.jizhang.xiaomeng.ui.utils.ReportExporter
import com.jizhang.xiaomeng.ui.utils.ReportPoint
import com.jizhang.xiaomeng.viewmodel.TransactionViewModel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private enum class ReportPeriod(val label: String) {
    WEEK("周报"),
    MONTH("月报"),
    YEAR("年报")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportScreen(viewModel: TransactionViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    var period by remember { mutableIntStateOf(1) }
    var offset by remember { mutableIntStateOf(0) }

    val allTransactions = viewModel.allTransactions.collectAsStateWithLifecycle(initialValue = emptyList())
    val categories = viewModel.allCategories.collectAsStateWithLifecycle(initialValue = emptyList())

    val reportPeriod = ReportPeriod.values().getOrElse(period) { ReportPeriod.MONTH }
    val range = remember(reportPeriod, offset) { periodRange(reportPeriod, offset) }
    val categoryColors = listOf(
        Color(0xFFF44336), Color(0xFFFF9800), Color(0xFFFFEB3B), Color(0xFF4CAF50),
        Color(0xFF00BCD4), Color(0xFF2196F3), Color(0xFF9C27B0), Color(0xFFE91E63)
    )

    val reportData = remember(allTransactions.value, categories.value, range, reportPeriod, offset) {
        val previousRange = periodRange(reportPeriod, offset - 1)
        val previousTransactions = allTransactions.value.filter {
            it.date.time in previousRange.start..previousRange.end
        }
        buildReportData(
            type = reportPeriod,
            range = range,
            transactions = allTransactions.value,
            categoryNames = categories.value.associate { it.id to it.name },
            previousIncome = previousTransactions
                .filter { it.type == TransactionType.INCOME }
                .sumOf { it.amount },
            previousExpense = previousTransactions
                .filter { it.type == TransactionType.EXPENSE }
                .sumOf { it.amount }
        )
    }

    val pdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            try {
                ReportExporter.writePdf(context, reportData, uri)
                Toast.makeText(context, "PDF 已导出", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(context, "导出失败：${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("收支报告") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    IconButton(onClick = {
                        ReportExporter.shareLongImage(context, reportData)
                    }) {
                        Icon(Icons.Filled.Share, contentDescription = "分享报告")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReportPeriod.values().forEachIndexed { index, item ->
                    FilterChip(
                        selected = period == index,
                        onClick = {
                            period = index
                            offset = 0
                        },
                        label = { Text(item.label) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                IconButton(onClick = { offset-- }) {
                    Icon(Icons.Filled.ChevronLeft, contentDescription = "上一周期")
                }
                Text(
                    text = range.label,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = { if (offset < 0) offset++ }) {
                    Icon(
                        Icons.Filled.ChevronRight,
                        contentDescription = "下一周期",
                        tint = if (offset < 0) MaterialTheme.colorScheme.onSurface
                        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("收支概要", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("总收入", color = Color.Gray)
                            Text(
                                "¥${money(reportData.income)}",
                                color = Color(0xFF4CAF50),
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Column {
                            Text("总支出", color = Color.Gray)
                            Text(
                                "¥${money(reportData.expense)}",
                                color = Color(0xFFF44336),
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("结余", color = Color.Gray)
                            Text("¥${money(reportData.balance)}", fontWeight = FontWeight.Bold)
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "支出${reportData.changeText(reportData.expenseChangePercent)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if ((reportData.expenseChangePercent ?: 0.0) > 0)
                                Color(0xFFF44336) else Color(0xFF4CAF50)
                        )
                        Text(
                            text = "收入${reportData.changeText(reportData.incomeChangePercent)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("支出排行", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(8.dp))
                    if (reportData.categories.isEmpty()) {
                        Text("暂无数据", color = Color.Gray)
                    } else {
                        reportData.categories.forEachIndexed { index, item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(4.dp)
                                        .height(28.dp)
                                ) {
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        drawRoundRect(
                                            color = categoryColors[index % categoryColors.size],
                                            cornerRadius = CornerRadius(4f, 4f)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(item.name, style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            "¥${money(item.amount)} · ${String.format(Locale.US, "%.1f", item.ratio * 100)}%",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    LinearProgressIndicator(
                                        progress = { item.ratio },
                                        modifier = Modifier.fillMaxWidth().height(6.dp),
                                        color = categoryColors[index % categoryColors.size],
                                        trackColor = MaterialTheme.colorScheme.surface
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = if (reportPeriod == ReportPeriod.YEAR) "月度支出趋势" else "每日支出趋势",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    if (reportData.expense <= 0) {
                        Text("暂无数据", color = Color.Gray)
                    } else {
                        ReportTrendChart(points = reportData.points)
                    }
                }
            }

            if (reportData.topExpenses.isNotEmpty()) {
                Spacer(modifier = Modifier.height(16.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Top 支出", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(8.dp))
                        reportData.topExpenses.forEachIndexed { index, item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${index + 1}", color = Color.Gray, modifier = Modifier.width(20.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.category, style = MaterialTheme.typography.bodyMedium)
                                    val sub = listOf(item.note, item.date)
                                        .filter { it.isNotBlank() }
                                        .joinToString(" · ")
                                    if (sub.isNotEmpty()) {
                                        Text(
                                            sub,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Text(
                                    "¥${money(item.amount)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = { ReportExporter.shareLongImage(context, reportData) },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("分享长图")
                }
                Button(
                    onClick = {
                        pdfLauncher.launch("收支报告_${range.label.replace(" ", "").replace("/", "-")}.pdf")
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("导出PDF")
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun ReportTrendChart(points: List<ReportPoint>) {
    val maxValue = points.maxOfOrNull { it.amount }?.coerceAtLeast(1.0) ?: 1.0
    val labelStep = when {
        points.size > 16 -> 5
        points.size > 8 -> 2
        else -> 1
    }
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(200.dp)
    ) {
        val bottomPadding = 30f
        val chartHeight = size.height - bottomPadding
        val slot = size.width / points.size
        val gap = slot * 0.25f
        val labelColor = Color(0xFF757575).toArgb()
        val labelTextSize = 10.sp.toPx()

        points.forEachIndexed { index, point ->
            val barHeight = (point.amount / maxValue * chartHeight).toFloat()
            drawRoundRect(
                color = Color(0xFFF44336).copy(alpha = 0.85f),
                topLeft = Offset(index * slot + gap / 2f, chartHeight - barHeight),
                size = Size(slot - gap, barHeight.coerceAtLeast(0f)),
                cornerRadius = CornerRadius(3f, 3f)
            )
        }

        drawIntoCanvas { canvas ->
            val paint = android.graphics.Paint().apply {
                color = labelColor
                textSize = labelTextSize
                textAlign = android.graphics.Paint.Align.CENTER
                isAntiAlias = true
            }
            points.forEachIndexed { index, point ->
                if (index % labelStep == 0 || index == points.lastIndex) {
                    canvas.nativeCanvas.drawText(
                        point.label,
                        index * slot + slot / 2f,
                        size.height - 6f,
                        paint
                    )
                }
            }
        }
    }
}

private data class PeriodRange(val start: Long, val end: Long, val label: String)

private fun periodRange(period: ReportPeriod, offset: Int): PeriodRange {
    val cal = Calendar.getInstance().apply {
        firstDayOfWeek = Calendar.MONDAY
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val labelFormat = SimpleDateFormat("M月d日", Locale.getDefault())

    return when (period) {
        ReportPeriod.WEEK -> {
            cal.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
            cal.add(Calendar.WEEK_OF_YEAR, offset)
            val start = cal.timeInMillis
            val endCal = cal.clone() as Calendar
            endCal.add(Calendar.DAY_OF_MONTH, 6)
            endCal.set(Calendar.HOUR_OF_DAY, 23)
            endCal.set(Calendar.MINUTE, 59)
            endCal.set(Calendar.SECOND, 59)
            endCal.set(Calendar.MILLISECOND, 999)
            PeriodRange(start, endCal.timeInMillis, "${labelFormat.format(cal.time)} - ${labelFormat.format(endCal.time)}")
        }
        ReportPeriod.MONTH -> {
            cal.set(Calendar.DAY_OF_MONTH, 1)
            cal.add(Calendar.MONTH, offset)
            val start = cal.timeInMillis
            val endCal = cal.clone() as Calendar
            endCal.set(Calendar.DAY_OF_MONTH, endCal.getActualMaximum(Calendar.DAY_OF_MONTH))
            endCal.set(Calendar.HOUR_OF_DAY, 23)
            endCal.set(Calendar.MINUTE, 59)
            endCal.set(Calendar.SECOND, 59)
            endCal.set(Calendar.MILLISECOND, 999)
            PeriodRange(
                start, endCal.timeInMillis,
                "${cal.get(Calendar.YEAR)}年${cal.get(Calendar.MONTH) + 1}月"
            )
        }
        ReportPeriod.YEAR -> {
            cal.set(Calendar.DAY_OF_YEAR, 1)
            cal.add(Calendar.YEAR, offset)
            val start = cal.timeInMillis
            val endCal = cal.clone() as Calendar
            endCal.set(Calendar.MONTH, 11)
            endCal.set(Calendar.DAY_OF_MONTH, 31)
            endCal.set(Calendar.HOUR_OF_DAY, 23)
            endCal.set(Calendar.MINUTE, 59)
            endCal.set(Calendar.SECOND, 59)
            endCal.set(Calendar.MILLISECOND, 999)
            PeriodRange(start, endCal.timeInMillis, "${cal.get(Calendar.YEAR)}年")
        }
    }
}

private fun buildReportData(
    type: ReportPeriod,
    range: PeriodRange,
    transactions: List<Transaction>,
    categoryNames: Map<Long, String>,
    previousIncome: Double = 0.0,
    previousExpense: Double = 0.0
): ReportData {
    val periodTransactions = transactions.filter { it.date.time in range.start..range.end }
    val income = periodTransactions.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
    val expenseTransactions = periodTransactions.filter { it.type == TransactionType.EXPENSE }
    val expense = expenseTransactions.sumOf { it.amount }

    val categoryTotals = expenseTransactions
        .groupBy { it.categoryId }
        .map { (categoryId, items) -> (categoryNames[categoryId] ?: "未知分类") to items.sumOf { it.amount } }
        .sortedByDescending { it.second }

    val categories = categoryTotals.map { (name, amount) ->
        ReportCategory(name = name, amount = amount, ratio = if (expense > 0) (amount / expense).toFloat() else 0f)
    }

    val points = when (type) {
        ReportPeriod.WEEK -> {
            val cal = Calendar.getInstance().apply { timeInMillis = range.start }
            (0 until 7).map { index ->
                val dayCal = cal.clone() as Calendar
                dayCal.add(Calendar.DAY_OF_MONTH, index)
                val total = expenseTransactions.filter {
                    val c = Calendar.getInstance().apply { time = it.date }
                    c.get(Calendar.YEAR) == dayCal.get(Calendar.YEAR) &&
                            c.get(Calendar.MONTH) == dayCal.get(Calendar.MONTH) &&
                            c.get(Calendar.DAY_OF_MONTH) == dayCal.get(Calendar.DAY_OF_MONTH)
                }.sumOf { it.amount }
                ReportPoint(label = "${dayCal.get(Calendar.MONTH) + 1}/${dayCal.get(Calendar.DAY_OF_MONTH)}", amount = total)
            }
        }
        ReportPeriod.MONTH -> {
            val cal = Calendar.getInstance().apply { timeInMillis = range.start }
            val days = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
            (1..days).map { day ->
                val total = expenseTransactions.filter {
                    val c = Calendar.getInstance().apply { time = it.date }
                    c.get(Calendar.YEAR) == cal.get(Calendar.YEAR) &&
                            c.get(Calendar.MONTH) == cal.get(Calendar.MONTH) &&
                            c.get(Calendar.DAY_OF_MONTH) == day
                }.sumOf { it.amount }
                ReportPoint(label = day.toString(), amount = total)
            }
        }
        ReportPeriod.YEAR -> {
            val year = Calendar.getInstance().apply { timeInMillis = range.start }.get(Calendar.YEAR)
            val monthFormat = SimpleDateFormat("M月", Locale.getDefault())
            (1..12).map { month ->
                val cal = Calendar.getInstance().apply {
                    set(year, month - 1, 1, 0, 0, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                val total = expenseTransactions.filter {
                    val c = Calendar.getInstance().apply { time = it.date }
                    c.get(Calendar.YEAR) == year && c.get(Calendar.MONTH) == month - 1
                }.sumOf { it.amount }
                ReportPoint(label = monthFormat.format(cal.time), amount = total)
            }
        }
    }

    val dateFormat = SimpleDateFormat("M月d日", Locale.getDefault())
    val topExpenses = expenseTransactions
        .sortedByDescending { it.amount }
        .take(5)
        .map {
            ReportExpense(
                category = categoryNames[it.categoryId] ?: "未知分类",
                note = it.note,
                amount = it.amount,
                date = dateFormat.format(it.date)
            )
        }

    val expenseChange = if (previousExpense > 0) (expense - previousExpense) / previousExpense * 100 else null
    val incomeChange = if (previousIncome > 0) (income - previousIncome) / previousIncome * 100 else null

    return ReportData(
        title = "收支报告",
        periodLabel = range.label,
        income = income,
        expense = expense,
        categories = categories,
        points = points,
        topExpenses = topExpenses,
        expenseChangePercent = expenseChange,
        incomeChangePercent = incomeChange
    )
}

private fun money(value: Double): String = String.format(Locale.US, "%.2f", value)
