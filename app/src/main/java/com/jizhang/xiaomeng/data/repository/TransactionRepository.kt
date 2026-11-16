package com.jizhang.xiaomeng.data.repository

import com.jizhang.xiaomeng.data.dao.TransactionDao
import com.jizhang.xiaomeng.data.model.Transaction
import com.jizhang.xiaomeng.data.model.TransactionType
import kotlinx.coroutines.flow.Flow
import java.util.Calendar

class TransactionRepository(private val transactionDao: TransactionDao) {
    val allTransactions: Flow<List<Transaction>> = transactionDao.getAllTransactions()

    fun getTransactionsByType(type: TransactionType): Flow<List<Transaction>> {
        return transactionDao.getTransactionsByType(type)
    }

    fun getTransactionsByMonth(year: Int, month: Int): Flow<List<Transaction>> {
        val calendar = Calendar.getInstance()
        calendar.set(year, month, 1, 0, 0, 0)
        val startDate = calendar.timeInMillis

        calendar.set(year, month, calendar.getActualMaximum(Calendar.DAY_OF_MONTH), 23, 59, 59)
        val endDate = calendar.timeInMillis

        return transactionDao.getTransactionsByDateRange(startDate, endDate)
    }

    suspend fun getTransactionById(id: Long): Transaction? {
        return transactionDao.getTransactionById(id)
    }

    suspend fun getAllTransactionsOnce(): List<Transaction> {
        return transactionDao.getAllTransactionsOnce()
    }

    suspend fun insertTransaction(transaction: Transaction): Long {
        return transactionDao.insertTransaction(transaction)
    }

    suspend fun insertTransactions(transactions: List<Transaction>): List<Long> {
        return transactionDao.insertTransactions(transactions)
    }

    suspend fun updateTransaction(transaction: Transaction) {
        transactionDao.updateTransaction(transaction)
    }

    suspend fun deleteTransaction(transaction: Transaction) {
        transactionDao.deleteTransaction(transaction)
    }

    suspend fun deleteTransactionsByIds(ids: List<Long>) {
        transactionDao.deleteTransactionsByIds(ids)
    }

    fun getTotalAmountByTypeAndMonth(type: TransactionType, year: Int, month: Int): Flow<Double?> {
        val calendar = Calendar.getInstance()
        calendar.set(year, month, 1, 0, 0, 0)
        val startDate = calendar.timeInMillis

        calendar.set(year, month, calendar.getActualMaximum(Calendar.DAY_OF_MONTH), 23, 59, 59)
        val endDate = calendar.timeInMillis

        return transactionDao.getTotalAmountByTypeAndDateRange(type, startDate, endDate)
    }

    fun getCategorySummaryByTypeAndMonth(type: TransactionType, year: Int, month: Int): Flow<List<com.jizhang.xiaomeng.data.dao.CategorySummary>> {
        val calendar = Calendar.getInstance()
        calendar.set(year, month, 1, 0, 0, 0)
        val startDate = calendar.timeInMillis

        calendar.set(year, month, calendar.getActualMaximum(Calendar.DAY_OF_MONTH), 23, 59, 59)
        val endDate = calendar.timeInMillis

        return transactionDao.getCategorySummaryByTypeAndDateRange(type, startDate, endDate)
    }

    fun getTransactionsByYear(year: Int): Flow<List<Transaction>> {
        val calendar = Calendar.getInstance()
        calendar.set(year, 0, 1, 0, 0, 0)
        val startDate = calendar.timeInMillis

        calendar.set(year, 11, 31, 23, 59, 59)
        val endDate = calendar.timeInMillis

        return transactionDao.getTransactionsByDateRange(startDate, endDate)
    }

    fun getTotalAmountByTypeAndYear(type: TransactionType, year: Int): Flow<Double?> {
        val calendar = Calendar.getInstance()
        calendar.set(year, 0, 1, 0, 0, 0)
        val startDate = calendar.timeInMillis

        calendar.set(year, 11, 31, 23, 59, 59)
        val endDate = calendar.timeInMillis

        return transactionDao.getTotalAmountByTypeAndDateRange(type, startDate, endDate)
    }

    fun getCategorySummaryByTypeAndYear(type: TransactionType, year: Int): Flow<List<com.jizhang.xiaomeng.data.dao.CategorySummary>> {
        val calendar = Calendar.getInstance()
        calendar.set(year, 0, 1, 0, 0, 0)
        val startDate = calendar.timeInMillis

        calendar.set(year, 11, 31, 23, 59, 59)
        val endDate = calendar.timeInMillis

        return transactionDao.getCategorySummaryByTypeAndDateRange(type, startDate, endDate)
    }
}
