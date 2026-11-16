package com.jizhang.xiaomeng.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jizhang.xiaomeng.data.model.Account
import com.jizhang.xiaomeng.data.model.AccountType
import com.jizhang.xiaomeng.ui.utils.AccountBalance
import com.jizhang.xiaomeng.ui.utils.AccountBalanceCalculator
import com.jizhang.xiaomeng.ui.utils.IconMapper
import com.jizhang.xiaomeng.ui.utils.NetWorthPoint
import com.jizhang.xiaomeng.viewmodel.TransactionViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountsScreen(viewModel: TransactionViewModel, onBack: () -> Unit) {
    val accounts by viewModel.allAccounts.collectAsStateWithLifecycle(initialValue = emptyList())
    val transactions by viewModel.allTransactions.collectAsStateWithLifecycle(initialValue = emptyList())

    val summary = remember(accounts, transactions) {
        AccountBalanceCalculator.calculate(accounts, transactions)
    }
    val series = remember(accounts, transactions) {
        AccountBalanceCalculator.netWorthSeries(accounts, transactions, months = 6)
    }

    var showEditDialog by remember { mutableStateOf(false) }
    var editingAccount by remember { mutableStateOf<Account?>(null) }
    var deletingAccount by remember { mutableStateOf<Account?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("资产与账户") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    IconButton(onClick = {
                        editingAccount = null
                        showEditDialog = true
                    }) {
                        Icon(Icons.Filled.Add, contentDescription = "添加账户")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            NetWorthCard(summary.netWorth, summary.totalAssets, summary.totalLiabilities, series)
            Spacer(modifier = Modifier.height(20.dp))

            val assetBalances = summary.balances.filter { !it.isLiability }
            val liabilityBalances = summary.balances.filter { it.isLiability }

            Text("资产账户", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                if (assetBalances.isEmpty()) {
                    Text(
                        "暂无资产账户，点击右上角添加",
                        modifier = Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    assetBalances.forEachIndexed { index, item ->
                        AccountRow(
                            item = item,
                            onClick = {
                                editingAccount = item.account
                                showEditDialog = true
                            },
                            onDelete = { deletingAccount = item.account }
                        )
                        if (index != assetBalances.lastIndex) HorizontalDivider()
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text("负债账户", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                if (liabilityBalances.isEmpty()) {
                    Text(
                        "暂无负债账户，添加信用卡后可提醒还款",
                        modifier = Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    liabilityBalances.forEachIndexed { index, item ->
                        AccountRow(
                            item = item,
                            onClick = {
                                editingAccount = item.account
                                showEditDialog = true
                            },
                            onDelete = { deletingAccount = item.account }
                        )
                        if (index != liabilityBalances.lastIndex) HorizontalDivider()
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Text(
                "信用卡会在还款日前 3 天提醒；账单可选择分 3/6/12 期入账。删除账户不会删除历史账单。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    if (showEditDialog) {
        AccountEditDialog(
            account = editingAccount,
            onDismiss = { showEditDialog = false },
            onConfirm = { account ->
                if (editingAccount == null) {
                    viewModel.insertAccount(account)
                } else {
                    viewModel.updateAccount(account)
                }
                showEditDialog = false
            }
        )
    }

    deletingAccount?.let { account ->
        AlertDialog(
            onDismissRequest = { deletingAccount = null },
            title = { Text("删除账户") },
            text = { Text("删除「${account.name}」后，关联账单会保留并变为未指定账户。确定删除吗？") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteAccount(account)
                    deletingAccount = null
                }) {
                    Text("删除", color = Color(0xFFF44336))
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingAccount = null }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun NetWorthCard(
    netWorth: Double,
    totalAssets: Double,
    totalLiabilities: Double,
    series: List<NetWorthPoint>
) {
    val monthChange = if (series.size >= 2) {
        series.last().netWorth - series[series.size - 2].netWorth
    } else {
        0.0
    }
    val changeColor = if (monthChange >= 0) Color(0xFF2E7D32) else Color(0xFFF44336)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                "净资产",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                "¥${String.format("%.2f", netWorth)}",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("总资产", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Text(
                        "¥${String.format("%.2f", totalAssets)}",
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF2E7D32)
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("总负债", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Text(
                        "¥${String.format("%.2f", totalLiabilities)}",
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFF44336)
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                "较上月 ${if (monthChange >= 0) "+" else ""}¥${String.format("%.2f", monthChange)}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = changeColor
            )

            Spacer(modifier = Modifier.height(16.dp))
            NetWorthChart(series)
        }
    }
}

@Composable
private fun NetWorthChart(points: List<NetWorthPoint>) {
    if (points.isEmpty()) return
    val lineColor = MaterialTheme.colorScheme.primary
    val fillColor = lineColor.copy(alpha = 0.18f)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                "近 6 个月净资产",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            if (points.all { it.netWorth == points.first().netWorth }) {
                Text(
                    "暂无变化",
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(96.dp)
                        .padding(top = 32.dp),
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Canvas(modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp)) {
                    val values = points.map { it.netWorth }
                    val minValue = values.minOrNull() ?: 0.0
                    val maxValue = values.maxOrNull() ?: 0.0
                    val range = (maxValue - minValue).coerceAtLeast(1.0)
                    val stepX = if (points.size > 1) size.width / (points.size - 1) else size.width
                    val verticalPadding = 8.dp.toPx()
                    val chartHeight = size.height - verticalPadding * 2

                    fun x(index: Int) = stepX * index
                    fun y(value: Double) =
                        verticalPadding + chartHeight - ((value - minValue) / range * chartHeight).toFloat()

                    val path = Path()
                    points.forEachIndexed { index, point ->
                        if (index == 0) path.moveTo(x(index), y(point.netWorth))
                        else path.lineTo(x(index), y(point.netWorth))
                    }
                    val fillPath = Path().apply {
                        addPath(path)
                        lineTo(x(points.lastIndex), size.height)
                        lineTo(x(0), size.height)
                        close()
                    }
                    drawPath(fillPath, color = fillColor)
                    drawPath(path, color = lineColor, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round))
                    points.forEachIndexed { index, point ->
                        drawCircle(color = lineColor, radius = 3.dp.toPx(), center = Offset(x(index), y(point.netWorth)))
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                points.forEach { point ->
                    Text(
                        text = point.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun AccountRow(
    item: AccountBalance,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val color = accountColor(item.account.type)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Card(
            shape = CircleShape,
            modifier = Modifier.size(40.dp),
            colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.12f))
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    IconMapper.getIcon(item.account.type.icon),
                    contentDescription = item.account.name,
                    tint = color,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(item.account.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            val subtitle = when {
                item.isLiability && item.account.creditLimit > 0 ->
                    "待还 ¥${String.format("%.2f", item.outstanding)} · 额度 ¥${String.format("%.0f", item.account.creditLimit)} · ${item.account.repaymentDay}日还款"
                item.isLiability ->
                    "待还 ¥${String.format("%.2f", item.outstanding)} · ${item.account.repaymentDay}日还款"
                else -> item.account.type.displayName
            }
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            "¥${String.format("%.2f", if (item.isLiability) item.outstanding else item.balance)}",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (item.isLiability) Color(0xFFF44336) else MaterialTheme.colorScheme.onSurface
        )
        IconButton(onClick = onDelete) {
            Icon(
                Icons.Filled.Delete,
                contentDescription = "删除账户",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun AccountEditDialog(
    account: Account?,
    onDismiss: () -> Unit,
    onConfirm: (Account) -> Unit
) {
    var name by remember { mutableStateOf(account?.name ?: "") }
    var type by remember { mutableStateOf(account?.type ?: AccountType.CASH) }
    var balanceText by remember { mutableStateOf(account?.initialBalance?.toString() ?: "0") }
    var creditLimitText by remember { mutableStateOf(account?.creditLimit?.toString() ?: "0") }
    var billingDayText by remember { mutableStateOf(account?.billingDay?.toString() ?: "1") }
    var repaymentDayText by remember { mutableStateOf(account?.repaymentDay?.toString() ?: "10") }
    var note by remember { mutableStateOf(account?.note ?: "") }

    val isCreditCard = type == AccountType.CREDIT_CARD

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (account == null) "添加账户" else "编辑账户") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("账户名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("账户类型", style = MaterialTheme.typography.labelMedium)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(AccountType.CASH, AccountType.BANK_CARD, AccountType.CREDIT_CARD).forEach { item ->
                            FilterChip(
                                selected = type == item,
                                onClick = { type = item },
                                label = { Text(item.displayName) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(AccountType.ALIPAY, AccountType.WECHAT).forEach { item ->
                            FilterChip(
                                selected = type == item,
                                onClick = { type = item },
                                label = { Text(item.displayName) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = balanceText,
                    onValueChange = { balanceText = it },
                    label = { Text(if (isCreditCard) "初始欠款（正数）" else "初始余额") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                if (isCreditCard) {
                    OutlinedTextField(
                        value = creditLimitText,
                        onValueChange = { creditLimitText = it },
                        label = { Text("信用额度") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = billingDayText,
                            onValueChange = { input ->
                                val day = input.toIntOrNull()
                                if (input.isEmpty() || (day != null && day in 1..31)) billingDayText = input
                            },
                            label = { Text("账单日") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = repaymentDayText,
                            onValueChange = { input ->
                                val day = input.toIntOrNull()
                                if (input.isEmpty() || (day != null && day in 1..31)) repaymentDayText = input
                            },
                            label = { Text("还款日") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("备注（可选）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = {
                    val base = account ?: Account(name = name.trim(), type = type)
                    onConfirm(
                        base.copy(
                            name = name.trim(),
                            type = type,
                            initialBalance = balanceText.toDoubleOrNull() ?: 0.0,
                            creditLimit = creditLimitText.toDoubleOrNull() ?: 0.0,
                            billingDay = billingDayText.toIntOrNull() ?: 1,
                            repaymentDay = repaymentDayText.toIntOrNull() ?: 10,
                            note = note
                        )
                    )
                }
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

private fun accountColor(type: AccountType): Color = when (type) {
    AccountType.CASH -> Color(0xFF4CAF50)
    AccountType.BANK_CARD -> Color(0xFF2196F3)
    AccountType.CREDIT_CARD -> Color(0xFFF44336)
    AccountType.ALIPAY -> Color(0xFF1677FF)
    AccountType.WECHAT -> Color(0xFF07C160)
}
