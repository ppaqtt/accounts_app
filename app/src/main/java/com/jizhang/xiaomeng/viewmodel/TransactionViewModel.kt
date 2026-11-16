package com.jizhang.xiaomeng.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.asLiveData
import androidx.lifecycle.viewModelScope
import com.jizhang.xiaomeng.JiZhangBenApplication
import com.jizhang.xiaomeng.data.model.Account
import com.jizhang.xiaomeng.data.model.Category
import com.jizhang.xiaomeng.data.model.RecurringTransaction
import com.jizhang.xiaomeng.data.model.Transaction
import com.jizhang.xiaomeng.data.model.TransactionType
import com.jizhang.xiaomeng.data.repository.AccountRepository
import com.jizhang.xiaomeng.data.repository.CategoryRepository
import com.jizhang.xiaomeng.data.repository.RecurringTransactionRepository
import com.jizhang.xiaomeng.data.repository.TransactionRepository
import com.jizhang.xiaomeng.ui.utils.CsvUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream
import java.util.Calendar
import java.util.Date
import kotlin.math.min
import kotlin.math.round

class TransactionViewModel(application: Application) : AndroidViewModel(application) {
    private val transactionRepository: TransactionRepository
    private val categoryRepository: CategoryRepository
    private val recurringTransactionRepository: RecurringTransactionRepository
    private val accountRepository: AccountRepository

    val allTransactions: Flow<List<Transaction>>
    val allCategories: Flow<List<Category>>
    val allRecurringTransactions: Flow<List<RecurringTransaction>>
    val allAccounts: Flow<List<Account>>

    private val calendar = Calendar.getInstance()
    val currentYear = calendar.get(Calendar.YEAR)
    val currentMonth = calendar.get(Calendar.MONTH)

    init {
        val app = application as JiZhangBenApplication
        transactionRepository = app.transactionRepository
        categoryRepository = app.categoryRepository
        recurringTransactionRepository = app.recurringTransactionRepository
        accountRepository = app.accountRepository
        allTransactions = transactionRepository.allTransactions
        allCategories = categoryRepository.allCategories
        allRecurringTransactions = recurringTransactionRepository.allRecurringTransactions
        allAccounts = accountRepository.allAccounts
    }

    fun getCategoriesByType(type: TransactionType): LiveData<List<Category>> {
        return categoryRepository.getCategoriesByType(type).asLiveData()
    }

    fun getTransactionsByMonth(year: Int, month: Int): LiveData<List<Transaction>> {
        return transactionRepository.getTransactionsByMonth(year, month).asLiveData()
    }

    fun getTotalIncomeByMonth(year: Int, month: Int): LiveData<Double?> {
        return transactionRepository.getTotalAmountByTypeAndMonth(TransactionType.INCOME, year, month).asLiveData()
    }

    fun getTotalExpenseByMonth(year: Int, month: Int): LiveData<Double?> {
        return transactionRepository.getTotalAmountByTypeAndMonth(TransactionType.EXPENSE, year, month).asLiveData()
    }

    fun getExpenseCategorySummary(year: Int, month: Int): LiveData<List<com.jizhang.xiaomeng.data.dao.CategorySummary>> {
        return transactionRepository.getCategorySummaryByTypeAndMonth(TransactionType.EXPENSE, year, month).asLiveData()
    }

    fun getIncomeCategorySummary(year: Int, month: Int): LiveData<List<com.jizhang.xiaomeng.data.dao.CategorySummary>> {
        return transactionRepository.getCategorySummaryByTypeAndMonth(TransactionType.INCOME, year, month).asLiveData()
    }

    fun getTotalIncomeByYear(year: Int): LiveData<Double?> {
        return transactionRepository.getTotalAmountByTypeAndYear(TransactionType.INCOME, year).asLiveData()
    }

    fun getTotalExpenseByYear(year: Int): LiveData<Double?> {
        return transactionRepository.getTotalAmountByTypeAndYear(TransactionType.EXPENSE, year).asLiveData()
    }

    fun getExpenseCategorySummaryByYear(year: Int): LiveData<List<com.jizhang.xiaomeng.data.dao.CategorySummary>> {
        return transactionRepository.getCategorySummaryByTypeAndYear(TransactionType.EXPENSE, year).asLiveData()
    }

    fun getIncomeCategorySummaryByYear(year: Int): LiveData<List<com.jizhang.xiaomeng.data.dao.CategorySummary>> {
        return transactionRepository.getCategorySummaryByTypeAndYear(TransactionType.INCOME, year).asLiveData()
    }

    /**
     * 保存账单。installmentPeriods > 1 时按信用卡分期拆成多笔（每月一笔）。
     */
    fun insertTransaction(transaction: Transaction, installmentPeriods: Int = 1) = viewModelScope.launch {
        if (installmentPeriods > 1 && transaction.type == TransactionType.EXPENSE) {
            transactionRepository.insertTransactions(buildInstallments(transaction, installmentPeriods))
        } else {
            transactionRepository.insertTransaction(transaction)
        }
    }

    private fun buildInstallments(transaction: Transaction, periods: Int): List<Transaction> {
        val total = transaction.amount
        val perPeriod = round(total / periods * 100) / 100
        val baseCalendar = Calendar.getInstance().apply { time = transaction.date }
        val day = baseCalendar.get(Calendar.DAY_OF_MONTH)
        val note = transaction.note.ifEmpty { "信用卡分期" }

        return (0 until periods).map { index ->
            val target = (baseCalendar.clone() as Calendar).apply {
                add(Calendar.MONTH, index)
                set(Calendar.DAY_OF_MONTH, min(day, getActualMaximum(Calendar.DAY_OF_MONTH)))
            }
            val amount = if (index == periods - 1) {
                round((total - perPeriod * (periods - 1)) * 100) / 100
            } else {
                perPeriod
            }
            transaction.copy(
                id = 0,
                amount = amount,
                note = "$note（${index + 1}/$periods）",
                date = target.time,
                createdAt = Date()
            )
        }
    }

    /**
     * 账户间转账，不改变本月收支，只改变账户余额。
     */
    fun transfer(
        fromAccountId: Long,
        toAccountId: Long,
        amount: Double,
        note: String,
        date: Date
    ) = viewModelScope.launch {
        if (fromAccountId == toAccountId || amount <= 0) return@launch
        val categoryId = categoryRepository.allCategories.first()
            .firstOrNull { it.type == TransactionType.TRANSFER }?.id ?: return@launch

        transactionRepository.insertTransaction(
            Transaction(
                amount = amount,
                type = TransactionType.TRANSFER,
                categoryId = categoryId,
                note = note,
                date = date,
                accountId = fromAccountId,
                toAccountId = toAccountId
            )
        )
    }

    fun updateTransaction(transaction: Transaction) = viewModelScope.launch {
        transactionRepository.updateTransaction(transaction)
    }

    fun deleteTransaction(transaction: Transaction) = viewModelScope.launch {
        transactionRepository.deleteTransaction(transaction)
    }

    fun deleteTransactionsByIds(ids: List<Long>) = viewModelScope.launch {
        transactionRepository.deleteTransactionsByIds(ids)
    }

    suspend fun getTransactionById(id: Long): Transaction? {
        return transactionRepository.getTransactionById(id)
    }

    suspend fun getCategoryById(id: Long): Category? {
        return categoryRepository.getCategoryById(id)
    }

    suspend fun getAccountById(id: Long): Account? {
        return accountRepository.getAccountById(id)
    }

    fun insertAccount(account: Account) = viewModelScope.launch {
        accountRepository.insertAccount(account)
    }

    fun updateAccount(account: Account) = viewModelScope.launch {
        accountRepository.updateAccount(account)
    }

    fun deleteAccount(account: Account) = viewModelScope.launch {
        accountRepository.deleteAccount(account)
    }

    fun insertCategory(category: Category) = viewModelScope.launch {
        categoryRepository.insertCategory(category)
    }

    fun updateCategory(category: Category) = viewModelScope.launch {
        categoryRepository.updateCategory(category)
    }

    fun deleteCategory(category: Category) = viewModelScope.launch {
        categoryRepository.deleteCategory(category)
    }

    suspend fun exportToCsv(outputStream: OutputStream): Int = withContext(Dispatchers.IO) {
        val transactions = transactionRepository.allTransactions.first()
        val categories = categoryRepository.allCategories.first()
        val accounts = accountRepository.allAccounts.first()
        CsvUtils.exportToCsv(transactions, categories, accounts, outputStream)
    }

    /**
     * 导入支付宝/微信/QQ/小萌 CSV 账单：解析 -> 智能分类 -> 按交易单号去重 -> 批量入账。
     */
    suspend fun importFromCsv(inputStream: InputStream, accountId: Long?): CsvUtils.ImportResult =
        withContext(Dispatchers.IO) {
            val categories = categoryRepository.allCategories.first()
            val existing = transactionRepository.getAllTransactionsOnce()
            val parsed = CsvUtils.parseFile(inputStream)
            val inserted = CsvUtils.buildTransactions(parsed.records, categories, accountId)

            val existingKeys = existing.mapNotNull { dedupKey(it) }.toMutableSet()
            val toInsert = mutableListOf<Transaction>()
            var duplicateCount = 0

            inserted.forEach { transaction ->
                val key = dedupKey(transaction)
                if (key != null && !existingKeys.add(key)) {
                    duplicateCount++
                } else {
                    toInsert.add(transaction)
                }
            }

            if (toInsert.isNotEmpty()) {
                transactionRepository.insertTransactions(toInsert)
            }

            CsvUtils.ImportResult(
                transactions = toInsert,
                totalLines = parsed.totalLines,
                successCount = toInsert.size,
                failedCount = parsed.failedCount,
                skippedCount = duplicateCount,
                format = parsed.format
            )
        }

    private fun dedupKey(transaction: Transaction): String? {
        transaction.externalId?.takeIf { it.isNotBlank() }?.let { return "ext:$it" }
        if (transaction.amount <= 0) return null
        val minute = transaction.date.time / 60000
        return "sig:${transaction.type.name}:${transaction.amount}:$minute:${transaction.note}"
    }

    // 周期性账单
    fun insertRecurringTransaction(transaction: RecurringTransaction) = viewModelScope.launch {
        recurringTransactionRepository.insert(transaction)
    }

    fun updateRecurringTransaction(transaction: RecurringTransaction) = viewModelScope.launch {
        recurringTransactionRepository.update(transaction)
    }

    fun deleteRecurringTransaction(transaction: RecurringTransaction) = viewModelScope.launch {
        recurringTransactionRepository.delete(transaction)
    }
}
