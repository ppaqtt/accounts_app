package com.jizhang.xiaomeng.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jizhang.xiaomeng.data.model.Account
import com.jizhang.xiaomeng.data.model.AccountBalance
import com.jizhang.xiaomeng.data.model.AccountType
import com.jizhang.xiaomeng.ui.utils.IconMapper
import com.jizhang.xiaomeng.viewmodel.TransactionViewModel
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountsScreen(viewModel: TransactionViewModel, onBack: () -> Unit) {
    val balances = viewModel.accountBalances.collectAsStateWithLifecycle(initialValue = emptyList())
    var showEditDialog by remember { mutableStateOf(false) }
    var editingAccount by remember { mutableStateOf<Account?>(null) }
    var accountToDelete by remember { mutableStateOf<Account?>(null) }

    val assetBalances = balances.value.filter { !it.account.type.isLiability }
    val liabilityBalances = balances.value.filter { it.account.type.isLiability }
    val totalAssets = assetBalances.sumOf { it.balance }
    val totalLiabilities = liabilityBalances.sumOf { it.balance }
    val netWorth = totalAssets + totalLiabilities

    fun openAdd() {
        editingAccount = null
        showEditDialog = true
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("账户管理") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    IconButton(onClick = { openAdd() }) {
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
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text("净资产", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = "¥${String.format(Locale.US, "%.2f", netWorth)}",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("资产", style = MaterialTheme.typography.bodySmall)
                            Text(
                                "¥${String.format(Locale.US, "%.2f", totalAssets)}",
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF4CAF50)
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("负债", style = MaterialTheme.typography.bodySmall)
                            Text(
                                "¥${String.format(Locale.US, "%.2f", totalLiabilities)}",
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFFF44336)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (balances.value.isEmpty()) {
                Text("暂无账户，点击右上角添加", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                if (assetBalances.isNotEmpty()) {
                    Text("资产账户", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(8.dp))
                    assetBalances.forEach { item ->
                        AccountRow(
                            item = item,
                            onEdit = { editingAccount = item.account; showEditDialog = true },
                            onDelete = { accountToDelete = item.account }
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }
                if (liabilityBalances.isNotEmpty()) {
                    Text("负债账户", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(8.dp))
                    liabilityBalances.forEach { item ->
                        AccountRow(
                            item = item,
                            onEdit = { editingAccount = item.account; showEditDialog = true },
                            onDelete = { accountToDelete = item.account }
                        )
                    }
                }
            }
        }
    }

    if (showEditDialog) {
        AccountEditDialog(
            initial = editingAccount,
            onDismiss = { showEditDialog = false },
            onSave = { account ->
                if (editingAccount == null) {
                    viewModel.insertAccount(account)
                } else {
                    viewModel.updateAccount(account)
                }
                showEditDialog = false
            }
        )
    }

    if (accountToDelete != null) {
        AlertDialog(
            onDismissRequest = { accountToDelete = null },
            title = { Text("删除账户") },
            text = { Text("确定删除「${accountToDelete!!.name}」吗？已有账单不会被删除，但会失去账户归属。") },
            confirmButton = {
                TextButton(onClick = {
                    accountToDelete?.let { viewModel.deleteAccount(it) }
                    accountToDelete = null
                }) {
                    Text("删除", color = Color(0xFFF44336))
                }
            },
            dismissButton = {
                TextButton(onClick = { accountToDelete = null }) { Text("取消") }
            }
        )
    }
}

@Composable
fun AccountRow(item: AccountBalance, onEdit: () -> Unit, onDelete: () -> Unit) {
    val color = parseColor(item.account.color)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(color.copy(alpha = 0.15f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    IconMapper.getIcon(item.account.icon),
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(item.account.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                Text(
                    item.account.type.displayName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "¥${String.format(Locale.US, "%.2f", item.balance)}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (item.balance >= 0) Color(0xFF4CAF50) else Color(0xFFF44336)
            )
            IconButton(onClick = onEdit) {
                Icon(Icons.Filled.Edit, contentDescription = "编辑", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = "删除", tint = Color(0xFFF44336))
            }
        }
    }
}

@Composable
fun AccountEditDialog(
    initial: Account?,
    onDismiss: () -> Unit,
    onSave: (Account) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var type by remember { mutableStateOf(initial?.type ?: AccountType.CASH) }
    var balanceText by remember {
        mutableStateOf(initial?.initialBalance?.let { String.format(Locale.US, "%.2f", it) } ?: "0")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "添加账户" else "编辑账户") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("账户名称") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text("账户类型", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                Spacer(modifier = Modifier.height(8.dp))
                AccountType.values().forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { type = option }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = type == option,
                            onClick = { type = option },
                            label = { Text(option.displayName) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = balanceText,
                    onValueChange = { balanceText = it.filter { c -> c.isDigit() || c == '.' || c == '-' } },
                    label = { Text(if (type.isLiability) "初始欠款（填负数）" else "初始余额") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp)
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (name.isBlank()) return@TextButton
                    val meta = defaultIconAndColor(type)
                    onSave(
                        (initial ?: Account(name = name)).copy(
                            name = name.trim(),
                            type = type,
                            initialBalance = balanceText.toDoubleOrNull() ?: 0.0,
                            icon = if (initial == null || initial.type != type) meta.first else initial.icon,
                            color = if (initial == null || initial.type != type) meta.second else initial.color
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

private fun defaultIconAndColor(type: AccountType): Pair<String, String> = when (type) {
    AccountType.CASH -> "payments" to "#4CAF50"
    AccountType.BANK_CARD -> "account_balance" to "#FF9800"
    AccountType.ALIPAY -> "account_balance_wallet" to "#2196F3"
    AccountType.WECHAT -> "phone_android" to "#4CAF50"
    AccountType.CREDIT_CARD -> "credit_card" to "#F44336"
    AccountType.OTHER -> "account_balance_wallet" to "#607D8B"
}

fun parseColor(value: String): Color {
    return try {
        Color(android.graphics.Color.parseColor(value))
    } catch (e: Exception) {
        Color(0xFF2196F3)
    }
}
