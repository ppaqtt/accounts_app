package com.jizhang.xiaomeng.ui.screens

import android.app.DatePickerDialog
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items as lazyRowItems
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.livedata.observeAsState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.jizhang.xiaomeng.data.model.Account
import com.jizhang.xiaomeng.data.model.AccountType
import com.jizhang.xiaomeng.data.model.Category
import com.jizhang.xiaomeng.data.model.Transaction
import com.jizhang.xiaomeng.data.model.TransactionType
import com.jizhang.xiaomeng.ui.utils.CurrencyUtils
import com.jizhang.xiaomeng.ui.utils.DateUtils
import com.jizhang.xiaomeng.ui.utils.ExchangeRateService
import com.jizhang.xiaomeng.ui.utils.IconMapper
import com.jizhang.xiaomeng.ui.utils.LocalAppSettings
import com.jizhang.xiaomeng.ui.utils.LocalBookManager
import com.jizhang.xiaomeng.viewmodel.TransactionViewModel
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddTransactionScreen(
    viewModel: TransactionViewModel,
    navController: NavController,
    transactionId: Long = -1L,
    initialAmountText: String = "0",
    initialNote: String = "",
    initialDateMillis: Long? = null
) {
    val bookManager = LocalBookManager.current
    val appSettings = LocalAppSettings.current
    val isEditing = transactionId > 0

    var selectedType by remember {
        mutableStateOf(if (appSettings.defaultExpense) TransactionType.EXPENSE else TransactionType.INCOME)
    }
    var amountText by remember {
        mutableStateOf(
            if (initialAmountText.toDoubleOrNull() != null) initialAmountText else "0"
        )
    }
    var amount by remember { mutableDoubleStateOf(amountText.toDoubleOrNull() ?: 0.0) }
    var note by remember { mutableStateOf(initialNote) }
    var selectedCategoryId by remember { mutableLongStateOf(-1L) }
    var selectedAccountId by remember { mutableLongStateOf(-1L) }
    var selectedToAccountId by remember { mutableLongStateOf(-1L) }
    var selectedDate by remember {
        mutableStateOf(initialDateMillis?.let { Date(it) } ?: Date())
    }
    var installmentPeriods by remember { mutableIntStateOf(1) }
    var selectedCurrency by remember { mutableStateOf(CurrencyUtils.CNY) }
    var rates by remember { mutableStateOf<Map<String, Double>>(emptyMap()) }
    var rateLoading by remember { mutableStateOf(false) }
    var rateError by remember { mutableStateOf(false) }
    var existingTransaction by remember { mutableStateOf<Transaction?>(null) }

    val context = LocalContext.current

    // 非人民币时按 ECB 参考汇率换算
    LaunchedEffect(selectedCurrency.code) {
        val code = selectedCurrency.code
        if (code == "CNY" || rates.containsKey(code)) return@LaunchedEffect
        rateLoading = true
        rateError = false
        val result = ExchangeRateService.fetchRates()
        rateLoading = false
        if (result == null) {
            rateError = true
        } else {
            rates = rates + result
        }
    }

    val rate = if (selectedCurrency.code == "CNY") 1.0 else rates[selectedCurrency.code] ?: 0.0
    val cnyAmount = if (rate > 0) amount / rate else 0.0

    val categories = viewModel.getCategoriesByType(selectedType)
        .observeAsState(initial = emptyList())
    val incomeCategories = viewModel.getCategoriesByType(TransactionType.INCOME)
        .observeAsState(initial = emptyList())
    val accounts by viewModel.allAccounts.collectAsStateWithLifecycle(initialValue = emptyList())

    val visibleCategories = when (selectedType) {
        TransactionType.INCOME -> incomeCategories.value
        TransactionType.EXPENSE -> categories.value
        TransactionType.TRANSFER -> emptyList()
    }

    LaunchedEffect(transactionId) {
        if (transactionId > 0) {
            val transaction = viewModel.getTransactionById(transactionId)
            if (transaction != null) {
                existingTransaction = transaction
                selectedType = transaction.type
                amount = transaction.amount
                amountText = if (transaction.amount % 1.0 == 0.0) {
                    transaction.amount.toLong().toString()
                } else {
                    transaction.amount.toString()
                }
                note = transaction.note
                selectedCategoryId = transaction.categoryId
                selectedDate = transaction.date
            }
        }
    }

    // 统一处理分类选择：当分类列表变化或切换类型时，自动选中第一个分类
    LaunchedEffect(visibleCategories, selectedType) {
        if (selectedType != TransactionType.TRANSFER && visibleCategories.isNotEmpty()) {
            val currentExists = visibleCategories.any { it.id == selectedCategoryId }
            if (!currentExists) {
                selectedCategoryId = visibleCategories[0].id
            }
        }
    }

    LaunchedEffect(accounts) {
        if (accounts.isNotEmpty()) {
            if (accounts.none { it.id == selectedAccountId }) {
                selectedAccountId = accounts.first().id
            }
            if (accounts.none { it.id == selectedToAccountId }) {
                selectedToAccountId = accounts.firstOrNull { it.id != selectedAccountId }?.id ?: accounts.first().id
            }
        }
    }

    val selectedAccount = accounts.find { it.id == selectedAccountId }
    val isTransfer = selectedType == TransactionType.TRANSFER
    val isCreditCardExpense = selectedType == TransactionType.EXPENSE &&
            selectedAccount?.type == AccountType.CREDIT_CARD

    LaunchedEffect(isCreditCardExpense) {
        if (!isCreditCardExpense) installmentPeriods = 1
    }

    fun showDatePicker() {
        val cal = Calendar.getInstance().apply { time = selectedDate }
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                val picked = Calendar.getInstance()
                picked.set(year, month, dayOfMonth)
                selectedDate = picked.time
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    fun onNumberClick(num: String) {
        if (num == "." && amountText.contains(".")) return
        if (amountText == "0" && num != ".") {
            amountText = num
        } else {
            // 限制小数点后最多两位
            if (amountText.contains(".")) {
                val afterDot = amountText.substringAfter(".")
                if (afterDot.length >= 2) return
            }
            amountText += num
        }
        amount = amountText.toDoubleOrNull() ?: 0.0
    }

    fun onDeleteClick() {
        if (amountText.isNotEmpty() && amountText != "0") {
            amountText = amountText.dropLast(1)
            if (amountText.isEmpty() || amountText == ".") {
                amountText = "0"
            }
            amount = amountText.toDoubleOrNull() ?: 0.0
        }
    }

    fun resetForm() {
        amountText = "0"
        amount = 0.0
        note = ""
        selectedCategoryId = visibleCategories.firstOrNull()?.id ?: -1L
        installmentPeriods = 1
    }

    fun onClearClick() {
        resetForm()
    }

    fun saveTransaction() {
        if (amount <= 0) return

        if (isTransfer) {
            if (selectedAccountId == -1L ||
                selectedToAccountId == -1L ||
                selectedAccountId == selectedToAccountId
            ) {
                return
            }
            viewModel.transfer(
                fromAccountId = selectedAccountId,
                toAccountId = selectedToAccountId,
                amount = amount,
                note = note,
                date = selectedDate
            )
            resetForm()
            navController.navigate("home") {
                popUpTo("home") { inclusive = true }
            }
            return
        }

        if (selectedCategoryId == -1L || selectedAccountId == -1L) return
        if (selectedCurrency.code != "CNY" && rate <= 0) return

        val isForeign = selectedCurrency.code != "CNY"
        val finalAmount = if (isForeign) cnyAmount else amount
        val finalNote = if (isForeign) {
            val original = "${selectedCurrency.code} ${String.format(Locale.CHINA, "%.2f", amount)}"
            if (note.isBlank()) "原币 $original" else "$note（原币 $original）"
        } else {
            note
        }

        val existing = existingTransaction
        if (existing != null) {
            viewModel.updateTransaction(
                existing.copy(
                    amount = finalAmount,
                    type = selectedType,
                    categoryId = selectedCategoryId,
                    note = finalNote,
                    date = selectedDate,
                    accountId = selectedAccountId
                )
            )
            // 从详情页进入编辑时，替换掉旧的详情页，保证返回后看到最新数据。
            val popped = navController.popBackStack("transaction_detail/{transactionId}", inclusive = true)
            if (popped) {
                navController.navigate("transaction_detail/$transactionId")
            } else {
                navController.popBackStack()
            }
            return
        }

        viewModel.insertTransaction(
            Transaction(
                amount = finalAmount,
                type = selectedType,
                categoryId = selectedCategoryId,
                note = finalNote,
                date = selectedDate,
                bookId = bookManager.currentBook,
                accountId = selectedAccountId
            ),
            installmentPeriods
        )

        resetForm()
        navController.navigate("home") {
            popUpTo("home") { inclusive = true }
        }
    }

    val canSave = when {
        amount <= 0 -> false
        isTransfer -> selectedAccountId != -1L &&
                selectedToAccountId != -1L &&
                selectedAccountId != selectedToAccountId
        else -> selectedCategoryId != -1L && selectedAccountId != -1L
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Spacer(modifier = Modifier.size(48.dp))
            Text(
                text = if (isEditing) "编辑账单" else "记一笔",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center
            )
            IconButton(onClick = { navController.navigate("receipt_ocr") }) {
                Icon(
                    Icons.Filled.DocumentScanner,
                    contentDescription = "票据识别",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 支出/收入/转账切换
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selectedType == TransactionType.EXPENSE,
                onClick = { selectedType = TransactionType.EXPENSE },
                label = { Text("支出") },
                modifier = Modifier.weight(1f),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = Color(0xFFFFEBEE),
                    selectedLabelColor = Color(0xFFF44336)
                )
            )
            FilterChip(
                selected = selectedType == TransactionType.INCOME,
                onClick = { selectedType = TransactionType.INCOME },
                label = { Text("收入") },
                modifier = Modifier.weight(1f),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = Color(0xFFE8F5E9),
                    selectedLabelColor = Color(0xFF4CAF50)
                )
            )
            FilterChip(
                selected = selectedType == TransactionType.TRANSFER,
                onClick = { selectedType = TransactionType.TRANSFER },
                label = { Text("转账") },
                modifier = Modifier.weight(1f),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = Color(0xFFE3F2FD),
                    selectedLabelColor = Color(0xFF2196F3)
                )
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 金额显示
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "金额",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${selectedCurrency.symbol}${String.format(Locale.CHINA, "%.2f", amount)}",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = when (selectedType) {
                        TransactionType.INCOME -> Color(0xFF4CAF50)
                        TransactionType.TRANSFER -> Color(0xFF2196F3)
                        else -> Color(0xFFF44336)
                    }
                )
                if (selectedCurrency.code != "CNY") {
                    Spacer(modifier = Modifier.height(4.dp))
                    when {
                        rateLoading -> Text(
                            text = "正在获取 ${selectedCurrency.code} 汇率…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        rateError -> Text(
                            text = "汇率获取失败，请检查网络后重试",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                        rate > 0 -> Text(
                            text = "≈ ¥${String.format(Locale.CHINA, "%.2f", cnyAmount)}　1 CNY ≈ ${String.format(Locale.CHINA, "%.4f", rate)} ${selectedCurrency.code}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 币种选择（海淘 / 出境）
        Text(
            text = "币种",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(6.dp))
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            lazyRowItems(CurrencyUtils.supported, key = { it.code }) { currency ->
                FilterChip(
                    selected = selectedCurrency.code == currency.code,
                    onClick = {
                        selectedCurrency = currency
                        rateError = false
                    },
                    label = { Text("${currency.symbol} ${currency.code}") }
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 账户选择
        if (isTransfer) {
            AccountSelector(
                title = "转出账户",
                accounts = accounts,
                selectedId = selectedAccountId,
                onSelect = { selectedAccountId = it }
            )
            Spacer(modifier = Modifier.height(8.dp))
            AccountSelector(
                title = "转入账户",
                accounts = accounts,
                selectedId = selectedToAccountId,
                onSelect = { selectedToAccountId = it }
            )
        } else {
            AccountSelector(
                title = "账户",
                accounts = accounts,
                selectedId = selectedAccountId,
                onSelect = { selectedAccountId = it }
            )
        }

        if (!isTransfer) {
            Spacer(modifier = Modifier.height(12.dp))

            // 分类选择
            Text(
                text = "选择分类",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            Spacer(modifier = Modifier.height(8.dp))

            LazyVerticalGrid(
                columns = GridCells.Fixed(5),
                modifier = Modifier.height(120.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(visibleCategories) { category ->
                    CategoryItem(
                        category = category,
                        isSelected = selectedCategoryId == category.id,
                        type = selectedType,
                        onClick = { selectedCategoryId = category.id }
                    )
                }
            }
        }

        if (isCreditCardExpense) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "信用卡分期",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(1 to "不分期", 3 to "3期", 6 to "6期", 12 to "12期").forEach { (periods, label) ->
                    FilterChip(
                        selected = installmentPeriods == periods,
                        onClick = { installmentPeriods = periods },
                        label = { Text(label) }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 日期选择
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "日期",
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = DateUtils.formatDate(selectedDate),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable { showDatePicker() }
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 备注
        OutlinedTextField(
            value = note,
            onValueChange = { note = it },
            label = { Text("备注（可选）") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = RoundedCornerShape(8.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline
            )
        )

        Spacer(modifier = Modifier.height(12.dp))

        // 数字键盘
        NumberPad(
            onNumberClick = ::onNumberClick,
            onDeleteClick = ::onDeleteClick,
            onClearClick = ::onClearClick
        )

        Spacer(modifier = Modifier.height(12.dp))

        // 保存按钮 - 始终显示在底部
        Button(
            onClick = ::saveTransaction,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(12.dp),
            enabled = canSave && (selectedCurrency.code == "CNY" || rate > 0)
        ) {
            Icon(Icons.Filled.Check, contentDescription = null)
            Spacer(modifier = Modifier.size(8.dp))
            Text(
                text = when {
                    isTransfer -> "确认转账"
                    isEditing -> "保存修改"
                    else -> "保存"
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun AccountSelector(
    title: String,
    accounts: List<Account>,
    selectedId: Long,
    onSelect: (Long) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        accounts.forEach { account ->
            FilterChip(
                selected = selectedId == account.id,
                onClick = { onSelect(account.id) },
                label = { Text(account.name) },
                leadingIcon = {
                    Icon(
                        IconMapper.getIcon(account.type.icon),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                }
            )
        }
    }
}

@Composable
fun CategoryItem(
    category: Category,
    isSelected: Boolean,
    type: TransactionType,
    onClick: () -> Unit
) {
    val selectedColor = if (type == TransactionType.INCOME) Color(0xFF4CAF50) else Color(0xFFF44336)
    val selectedBg = if (type == TransactionType.INCOME) Color(0xFFE8F5E9) else Color(0xFFFFEBEE)

    Column(
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = CircleShape,
            color = if (isSelected) selectedBg else MaterialTheme.colorScheme.surface,
            tonalElevation = if (isSelected) 0.dp else 1.dp,
            modifier = Modifier.size(40.dp)
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = IconMapper.getIcon(category.icon),
                    contentDescription = category.name,
                    tint = if (isSelected) selectedColor else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = category.name,
            style = MaterialTheme.typography.labelSmall,
            color = if (isSelected) selectedColor else MaterialTheme.colorScheme.onSurface,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1
        )
    }
}

@Composable
fun NumberPad(
    onNumberClick: (String) -> Unit,
    onDeleteClick: () -> Unit,
    onClearClick: () -> Unit
) {
    val buttons = listOf(
        "1", "2", "3",
        "4", "5", "6",
        "7", "8", "9",
        "C", "0", "⌫"
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        for (row in 0 until 4) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                for (col in 0 until 3) {
                    val index = row * 3 + col
                    val button = buttons[index]
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .clickable {
                                when (button) {
                                    "⌫" -> onDeleteClick()
                                    "C" -> onClearClick()
                                    else -> onNumberClick(button)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = button,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Medium,
                            fontSize = 22.sp
                        )
                    }
                }
            }
        }
    }
}
