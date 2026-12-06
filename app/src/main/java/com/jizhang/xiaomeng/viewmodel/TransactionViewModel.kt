package com.jizhang.xiaomeng.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.asLiveData
import androidx.lifecycle.viewModelScope
import com.jizhang.xiaomeng.JiZhangBenApplication
import com.jizhang.xiaomeng.data.model.Account
import com.jizhang.xiaomeng.data.model.AccountBalance
import com.jizhang.xiaomeng.data.model.Category
import com.jizhang.xiaomeng.data.model.RecurringTransaction
import com.jizhang.xiaomeng.data.model.Transaction
import com.jizhang.xiaomeng.data.model.TransactionType
import com.jizhang.xiaomeng.data.repository.AccountRepository
import com.jizhang.xiaomeng.data.repository.CategoryRepository
import com.jizhang.xiaomeng.data.repository.RecurringTransactionRepository
import com.jizhang.xiaomeng.data.repository.TransactionRepository
import com.jizhang.xiaomeng.ui.utils.BudgetManager
import com.jizhang.xiaomeng.ui.utils.BudgetNotifier
import com.jizhang.xiaomeng.ui.utils.CsvUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream
import java.util.Calendar

class TransactionViewModel(application: Application) : AndroidViewModel(application) {
    private val transactionRepository: TransactionRepository
    private val categoryRepository: CategoryRepository
    private val recurringTransactionRepository: RecurringTransactionRepository
    private val accountRepository: AccountRepository
    private val budgetManager = BudgetManager(application)
    private val budgetNotifier = BudgetNotifier(application)

    val allTransactions: Flow<List<Transaction>>
    val allCategories: Flow<List<Category>>
    val allRecurringTransactions: Flow<List<RecurringTransaction>>
    val allAccounts: Flow<List<Account>>
    val accountBalances: Flow<List<AccountBalance>>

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
        accountBalances = combine(allAccounts, allTransactions) { accounts, transactions ->
            accounts.map { account ->
                var balance = account.initialBalance
                transactions.forEach { tx ->
                    when {
                        tx.type == TransactionType.INCOME && tx.accountId == account.id -> balance += tx.amount
                        tx.type == TransactionType.EXPENSE && tx.accountId == account.id -> balance -= tx.amount
                        tx.type == TransactionType.TRANSFER && tx.accountId == account.id -> balance -= tx.amount
                        tx.type == TransactionType.TRANSFER && tx.toAccountId == account.id -> balance += tx.amount
                    }
                }
                AccountBalance(account, balance)
            }
        }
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

    fun insertTransaction(transaction: Transaction) = viewModelScope.launch {
        transactionRepository.insertTransaction(transaction)
        if (transaction.type == TransactionType.EXPENSE) {
            checkBudgetAfterExpense()
        }
    }

    private suspend fun checkBudgetAfterExpense() {
        val budget = budgetManager.effectiveBudget(previousMonthExpense())
        if (budget <= 0) return
        val now = Calendar.getInstance()
        val start = monthStart(now.get(Calendar.YEAR), now.get(Calendar.MONTH))
        val end = monthEnd(now.get(Calendar.YEAR), now.get(Calendar.MONTH))
        val expense = transactionRepository.getTotalAmountByTypeAndDateRangeOnce(
            TransactionType.EXPENSE, start, end
        )
        budgetNotifier.checkAndNotify(expense, budget)
    }

    private suspend fun previousMonthExpense(): Double {
        val now = Calendar.getInstance()
        val year: Int
        val month: Int
        if (now.get(Calendar.MONTH) == 0) {
            year = now.get(Calendar.YEAR) - 1
            month = 11
        } else {
            year = now.get(Calendar.YEAR)
            month = now.get(Calendar.MONTH) - 1
        }
        return transactionRepository.getTotalAmountByTypeAndDateRangeOnce(
            TransactionType.EXPENSE, monthStart(year, month), monthEnd(year, month)
        )
    }

    private fun monthStart(year: Int, month: Int): Long {
        val cal = Calendar.getInstance()
        cal.set(year, month, 1, 0, 0, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    private fun monthEnd(year: Int, month: Int): Long {
        val cal = Calendar.getInstance()
        cal.set(year, month, cal.getActualMaximum(Calendar.DAY_OF_MONTH), 23, 59, 59)
        cal.set(Calendar.MILLISECOND, 999)
        return cal.timeInMillis
    }

    // 账户
    fun insertAccount(account: Account) = viewModelScope.launch {
        accountRepository.insertAccount(account)
    }

    fun updateAccount(account: Account) = viewModelScope.launch {
        accountRepository.updateAccount(account)
    }

    fun deleteAccount(account: Account) = viewModelScope.launch {
        accountRepository.deleteAccount(account)
    }

    suspend fun getAccountsOnce(): List<Account> = accountRepository.getAccountsOnce()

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
        val accounts = accountRepository.getAccountsOnce()
        CsvUtils.exportToCsv(transactions, categories, accounts, outputStream)
    }

    suspend fun importFromCsv(inputStream: InputStream): CsvUtils.ImportResult = withContext(Dispatchers.IO) {
        val categories = categoryRepository.allCategories.first()
        val accounts = accountRepository.getAccountsOnce()
        val result = CsvUtils.importFromCsv(inputStream, categories, accounts)
        for (transaction in result.transactions) {
            transactionRepository.insertTransaction(transaction)
        }
        result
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
