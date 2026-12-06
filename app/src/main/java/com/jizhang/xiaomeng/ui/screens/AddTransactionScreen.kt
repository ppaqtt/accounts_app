package com.jizhang.xiaomeng.ui.screens

import android.app.DatePickerDialog
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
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
import androidx.core.content.FileProvider
import androidx.compose.runtime.livedata.observeAsState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.jizhang.xiaomeng.data.model.Account
import com.jizhang.xiaomeng.data.model.Category
import com.jizhang.xiaomeng.data.model.Transaction
import com.jizhang.xiaomeng.data.model.TransactionType
import com.jizhang.xiaomeng.ui.utils.DateUtils
import com.jizhang.xiaomeng.ui.utils.ExchangeRateRepository
import com.jizhang.xiaomeng.ui.utils.IconMapper
import com.jizhang.xiaomeng.ui.utils.ReceiptOcrParser
import com.jizhang.xiaomeng.viewmodel.TransactionViewModel
import java.io.File
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddTransactionScreen(viewModel: TransactionViewModel, navController: NavController) {
    var selectedType by remember { mutableStateOf(TransactionType.EXPENSE) }
    var amount by remember { mutableDoubleStateOf(0.0) }
    var amountText by remember { mutableStateOf("0") }
    var note by remember { mutableStateOf("") }
    var tags by remember { mutableStateOf("") }
    var selectedCategoryId by remember { mutableLongStateOf(-1L) }
    var selectedDate by remember { mutableStateOf(Date()) }
    var selectedAccountId by remember { mutableStateOf<Long?>(null) }
    var selectedToAccountId by remember { mutableStateOf<Long?>(null) }
    var selectedCurrency by remember { mutableStateOf("CNY") }
    var exchangeRate by remember { mutableDoubleStateOf(1.0) }
    var rateLoading by remember { mutableStateOf(false) }
    var showCurrencyMenu by remember { mutableStateOf(false) }
    var isRecognizing by remember { mutableStateOf(false) }
    var ocrHint by remember { mutableStateOf<String?>(null) }

    val context = LocalContext.current
    val calendar = Calendar.getInstance()
    val rateRepository = remember { ExchangeRateRepository(context) }

    val categories = viewModel.getCategoriesByType(selectedType)
        .observeAsState(initial = emptyList())
    val allCategories = viewModel.allCategories.collectAsStateWithLifecycle(initialValue = emptyList())
    val accounts = viewModel.allAccounts.collectAsStateWithLifecycle(initialValue = emptyList())
    val transferCategoryId = allCategories.value
        .firstOrNull { it.type == TransactionType.TRANSFER }?.id ?: -1L

    LaunchedEffect(categories.value, selectedType) {
        if (selectedType != TransactionType.TRANSFER && categories.value.isNotEmpty()) {
            val currentExists = categories.value.any { it.id == selectedCategoryId }
            if (!currentExists) {
                selectedCategoryId = categories.value[0].id
            }
        }
    }

    LaunchedEffect(accounts.value) {
        if (accounts.value.isNotEmpty()) {
            if (selectedAccountId == null) selectedAccountId = accounts.value[0].id
            if (selectedToAccountId == null) {
                selectedToAccountId = accounts.value.getOrNull(1)?.id ?: accounts.value[0].id
            }
        }
    }

    // 按记账日获取汇率
    LaunchedEffect(selectedCurrency, selectedDate, selectedType) {
        if (selectedType == TransactionType.TRANSFER || selectedCurrency == "CNY") {
            exchangeRate = 1.0
            rateLoading = false
            return@LaunchedEffect
        }
        rateLoading = true
        exchangeRate = rateRepository.getRate(selectedCurrency, selectedDate)
        rateLoading = false
    }

    fun showDatePicker() {
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                val cal = Calendar.getInstance()
                cal.set(year, month, dayOfMonth)
                selectedDate = cal.time
            },
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH),
            calendar.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    fun onNumberClick(num: String) {
        if (num == "." && amountText.contains(".")) return
        if (amountText == "0" && num != ".") {
            amountText = num
        } else {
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

    fun onClearClick() {
        amountText = "0"
        amount = 0.0
        note = ""
        tags = ""
        selectedCategoryId = categories.value.firstOrNull()?.id ?: -1L
    }

    fun recognizeReceipt(uri: Uri) {
        isRecognizing = true
        ocrHint = null
        val image = try {
            InputImage.fromFilePath(context, uri)
        } catch (e: Exception) {
            isRecognizing = false
            Toast.makeText(context, "无法读取图片", Toast.LENGTH_SHORT).show()
            return
        }
        val recognizer = TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
        recognizer.process(image)
            .addOnSuccessListener { result ->
                val info = ReceiptOcrParser.parse(result.text)
                if (info.amount != null) {
                    amountText = String.format(Locale.US, "%.2f", info.amount)
                    amount = info.amount
                }
                if (!info.merchant.isNullOrBlank()) note = info.merchant
                if (info.date != null) selectedDate = info.date
                val parts = mutableListOf<String>()
                info.amount?.let { parts.add("金额 ${ReceiptOcrParser.formatCurrency(selectedCurrency, it)}") }
                info.merchant?.let { parts.add("商户 $it") }
                info.date?.let { parts.add("日期 ${DateUtils.formatDate(it)}") }
                ocrHint = if (parts.isEmpty()) "未识别到关键信息，请手动填写" else "已识别：${parts.joinToString(" · ")}"
                isRecognizing = false
            }
            .addOnFailureListener {
                isRecognizing = false
                ocrHint = "识别失败，请重试或手动填写"
            }
    }

    var cameraUri by remember { mutableStateOf<Uri?>(null) }
    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        if (success) cameraUri?.let { recognizeReceipt(it) }
    }
    val pickImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let { recognizeReceipt(it) }
    }

    fun launchCamera() {
        val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
        val file = File(dir, "receipt_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        cameraUri = uri
        takePictureLauncher.launch(uri)
    }

    fun saveTransaction() {
        if (amount <= 0) return
        val isTransfer = selectedType == TransactionType.TRANSFER

        if (isTransfer) {
            if (transferCategoryId == -1L) {
                Toast.makeText(context, "转账分类不可用", Toast.LENGTH_SHORT).show()
                return
            }
            if (selectedAccountId == null || selectedToAccountId == null ||
                selectedAccountId == selectedToAccountId
            ) {
                Toast.makeText(context, "请选择不同的转出和转入账户", Toast.LENGTH_SHORT).show()
                return
            }
        } else if (selectedCategoryId == -1L) {
            return
        }

        val rate = if (isTransfer || selectedCurrency == "CNY") 1.0 else exchangeRate
        val baseAmount = if (isTransfer || selectedCurrency == "CNY") amount else amount * rate

        val transaction = Transaction(
            amount = baseAmount,
            type = selectedType,
            categoryId = if (isTransfer) transferCategoryId else selectedCategoryId,
            note = note,
            tags = tags.trim(),
            date = selectedDate,
            accountId = selectedAccountId,
            toAccountId = if (isTransfer) selectedToAccountId else null,
            currency = if (isTransfer) "CNY" else selectedCurrency,
            originalAmount = if (!isTransfer && selectedCurrency != "CNY") amount else null,
            exchangeRate = rate
        )
        viewModel.insertTransaction(transaction)

        amountText = "0"
        amount = 0.0
        note = ""
        tags = ""
        navController.navigate("home") {
            popUpTo("home") { inclusive = true }
        }
    }

    val currencySymbol = ExchangeRateRepository.symbolOf(if (selectedType == TransactionType.TRANSFER) "CNY" else selectedCurrency)
    val canSave = amount > 0 && when (selectedType) {
        TransactionType.TRANSFER -> transferCategoryId != -1L &&
                selectedAccountId != null && selectedToAccountId != null &&
                selectedAccountId != selectedToAccountId
        else -> selectedCategoryId != -1L
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Text(
            text = "记一笔",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center
        )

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
                    text = if (selectedType == TransactionType.TRANSFER) "转账金额" else "金额",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "$currencySymbol${String.format(Locale.US, "%.2f", amount)}",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = when (selectedType) {
                        TransactionType.INCOME -> Color(0xFF4CAF50)
                        TransactionType.TRANSFER -> Color(0xFF2196F3)
                        else -> Color(0xFFF44336)
                    }
                )
                if (selectedType != TransactionType.TRANSFER && selectedCurrency != "CNY") {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (rateLoading) {
                            "正在获取 ${selectedDate.let { DateUtils.formatDate(it) }} 汇率…"
                        } else {
                            "≈ ¥${String.format(Locale.US, "%.2f", amount * exchangeRate)}  (1 $selectedCurrency = $exchangeRate CNY)"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 账户选择
        Text(
            text = if (selectedType == TransactionType.TRANSFER) "转出账户" else "账户",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(8.dp))
        AccountChipRow(
            accounts = accounts.value,
            selectedId = selectedAccountId,
            onSelect = { selectedAccountId = it }
        )

        if (selectedType == TransactionType.TRANSFER) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "转入账户",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(8.dp))
            AccountChipRow(
                accounts = accounts.value,
                selectedId = selectedToAccountId,
                onSelect = { selectedToAccountId = it }
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 币种
        if (selectedType != TransactionType.TRANSFER) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "币种",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f)
                )
                Box {
                    TextButton(onClick = { showCurrencyMenu = true }) {
                        Text("$selectedCurrency ${ExchangeRateRepository.symbolOf(selectedCurrency)}")
                    }
                    DropdownMenu(
                        expanded = showCurrencyMenu,
                        onDismissRequest = { showCurrencyMenu = false }
                    ) {
                        ExchangeRateRepository.CURRENCIES.forEach { code ->
                            DropdownMenuItem(
                                text = {
                                    Text("$code  ${ExchangeRateRepository.symbolOf(code)}${if (code == "CNY") "（本币）" else ""}")
                                },
                                onClick = {
                                    selectedCurrency = code
                                    showCurrencyMenu = false
                                }
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
        }

        // OCR 票据识别
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TextButton(
                onClick = { launchCamera() },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Filled.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.size(4.dp))
                Text("拍照识别")
            }
            TextButton(
                onClick = {
                    pickImageLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.size(4.dp))
                Text("相册识别")
            }
        }
        if (isRecognizing) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(modifier = Modifier.size(8.dp))
                Text("正在识别票据…", style = MaterialTheme.typography.bodySmall)
            }
        }
        ocrHint?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                textAlign = TextAlign.Center
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 分类选择（转账不需要）
        if (selectedType != TransactionType.TRANSFER) {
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
                items(categories.value) { category ->
                    CategoryItem(
                        category = category,
                        isSelected = selectedCategoryId == category.id,
                        type = selectedType,
                        onClick = { selectedCategoryId = category.id }
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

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

        Spacer(modifier = Modifier.height(8.dp))

        // 标签
        OutlinedTextField(
            value = tags,
            onValueChange = { tags = it },
            label = { Text("标签（用逗号分隔，可选）") },
            placeholder = { Text("例如：出差,报销") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = RoundedCornerShape(8.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline
            )
        )

        Spacer(modifier = Modifier.height(12.dp))

        NumberPad(
            onNumberClick = ::onNumberClick,
            onDeleteClick = ::onDeleteClick,
            onClearClick = ::onClearClick
        )

        Spacer(modifier = Modifier.height(12.dp))

        Button(
            onClick = ::saveTransaction,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(12.dp),
            enabled = canSave
        ) {
            Icon(Icons.Filled.Check, contentDescription = null)
            Spacer(modifier = Modifier.size(8.dp))
            Text(
                text = "保存",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun AccountChipRow(accounts: List<Account>, selectedId: Long?, onSelect: (Long) -> Unit) {
    if (accounts.isEmpty()) {
        Text("暂无账户，请先在「我的-账户管理」中添加", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
        return
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        accounts.filter { !it.isArchived }.forEach { account ->
            FilterChip(
                selected = selectedId == account.id,
                onClick = { onSelect(account.id) },
                label = { Text(account.name) },
                leadingIcon = {
                    Icon(
                        IconMapper.getIcon(account.icon),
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
