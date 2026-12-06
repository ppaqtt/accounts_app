package com.jizhang.xiaomeng.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jizhang.xiaomeng.data.model.Transaction
import com.jizhang.xiaomeng.data.model.TransactionType
import com.jizhang.xiaomeng.ui.utils.DateUtils
import com.jizhang.xiaomeng.viewmodel.TransactionViewModel
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BillCalendarScreen(viewModel: TransactionViewModel, onBack: () -> Unit) {
    val allTransactions = viewModel.allTransactions.collectAsStateWithLifecycle(initialValue = emptyList())
    val categories = viewModel.allCategories.collectAsStateWithLifecycle(initialValue = emptyList())
    val accounts = viewModel.allAccounts.collectAsStateWithLifecycle(initialValue = emptyList())

    val today = Calendar.getInstance()
    var year by remember { mutableIntStateOf(today.get(Calendar.YEAR)) }
    var month by remember { mutableIntStateOf(today.get(Calendar.MONTH)) }
    var selectedDay by remember { mutableStateOf<Int?>(null) }

    val dailyExpenses = remember(allTransactions.value, year, month) {
        val map = mutableMapOf<Int, Double>()
        allTransactions.value.forEach { tx ->
            if (tx.type != TransactionType.EXPENSE) return@forEach
            val cal = Calendar.getInstance().apply { time = tx.date }
            if (cal.get(Calendar.YEAR) == year && cal.get(Calendar.MONTH) == month) {
                val day = cal.get(Calendar.DAY_OF_MONTH)
                map[day] = (map[day] ?: 0.0) + tx.amount
            }
        }
        map
    }
    val monthExpense = dailyExpenses.values.sum()
    val maxDaily = dailyExpenses.values.maxOrNull() ?: 0.0

    fun shiftMonth(delta: Int) {
        var newMonth = month + delta
        var newYear = year
        if (newMonth < 0) {
            newMonth = 11
            newYear--
        } else if (newMonth > 11) {
            newMonth = 0
            newYear++
        }
        month = newMonth
        year = newYear
        selectedDay = null
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("账单日历") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                IconButton(onClick = { shiftMonth(-1) }) {
                    Icon(Icons.Filled.ChevronLeft, contentDescription = "上月")
                }
                Text(
                    text = DateUtils.formatMonthYear(year, month),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = { shiftMonth(1) }) {
                    Icon(Icons.Filled.ChevronRight, contentDescription = "下月")
                }
            }

            Text(
                text = "本月支出 ¥${String.format(Locale.US, "%.2f", monthExpense)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(modifier = Modifier.fillMaxWidth()) {
                listOf("一", "二", "三", "四", "五", "六", "日").forEach { label ->
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            val firstDay = Calendar.getInstance().apply {
                set(year, month, 1)
            }
            val leadingBlanks = (firstDay.get(Calendar.DAY_OF_WEEK) + 5) % 7
            val daysInMonth = firstDay.getActualMaximum(Calendar.DAY_OF_MONTH)
            val cells = leadingBlanks + daysInMonth
            val rows = (cells + 6) / 7

            repeat(rows) { rowIndex ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    repeat(7) { colIndex ->
                        val cellIndex = rowIndex * 7 + colIndex
                        val day = cellIndex - leadingBlanks + 1
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .padding(2.dp)
                                .aspectRatio(0.85f)
                        ) {
                            if (day in 1..daysInMonth) {
                                val expense = dailyExpenses[day] ?: 0.0
                                val intensity = if (maxDaily > 0) (expense / maxDaily).toFloat() else 0f
                                val background = if (expense > 0) {
                                    Color(0xFFF44336).copy(alpha = 0.08f + 0.42f * intensity)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                                }
                                val isToday = today.get(Calendar.YEAR) == year &&
                                        today.get(Calendar.MONTH) == month &&
                                        today.get(Calendar.DAY_OF_MONTH) == day
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(background, RoundedCornerShape(8.dp))
                                        .then(
                                            if (isToday) Modifier.border(
                                                1.dp,
                                                MaterialTheme.colorScheme.primary,
                                                RoundedCornerShape(8.dp)
                                            ) else Modifier
                                        )
                                        .clickable { selectedDay = day }
                                        .padding(4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = day.toString(),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal
                                    )
                                    if (expense > 0) {
                                        Text(
                                            text = String.format(Locale.US, "%.0f", expense),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontSize = 9.sp,
                                            color = Color(0xFFF44336),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    selectedDay?.let { day ->
        val dayTransactions = allTransactions.value.filter { tx ->
            val cal = Calendar.getInstance().apply { time = tx.date }
            cal.get(Calendar.YEAR) == year && cal.get(Calendar.MONTH) == month &&
                    cal.get(Calendar.DAY_OF_MONTH) == day
        }.sortedByDescending { it.date }

        AlertDialog(
            onDismissRequest = { selectedDay = null },
            title = { Text("${year}年${month + 1}月${day}日") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    if (dayTransactions.isEmpty()) {
                        Text("当天没有账单", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        dayTransactions.forEach { tx ->
                            TransactionSummaryRow(
                                transaction = tx,
                                categoryName = categories.value.find { it.id == tx.categoryId }?.name ?: "未知分类",
                                accountName = accounts.value.find { it.id == tx.accountId }?.name,
                                toAccountName = accounts.value.find { it.id == tx.toAccountId }?.name
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedDay = null }) { Text("关闭") }
            }
        )
    }
}

@Composable
fun TransactionSummaryRow(
    transaction: Transaction,
    categoryName: String,
    accountName: String?,
    toAccountName: String?
) {
    val color = when (transaction.type) {
        TransactionType.INCOME -> Color(0xFF4CAF50)
        TransactionType.TRANSFER -> Color(0xFF2196F3)
        else -> Color(0xFFF44336)
    }
    val prefix = when (transaction.type) {
        TransactionType.INCOME -> "+"
        TransactionType.TRANSFER -> "⇄"
        else -> "-"
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(categoryName, fontWeight = FontWeight.Medium)
                val sub = buildString {
                    if (transaction.type == TransactionType.TRANSFER) {
                        append(accountName ?: "转出")
                        append(" → ")
                        append(toAccountName ?: "转入")
                    } else {
                        accountName?.let { append(it) }
                    }
                    if (transaction.note.isNotEmpty()) {
                        if (isNotEmpty()) append(" · ")
                        append(transaction.note)
                    }
                }
                if (sub.isNotEmpty()) {
                    Text(
                        sub,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                "$prefix¥${String.format(Locale.US, "%.2f", transaction.amount)}",
                color = color,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
