package com.jizhang.xiaomeng.data.repository

import com.jizhang.xiaomeng.data.dao.AccountDao
import com.jizhang.xiaomeng.data.dao.TransactionDao
import com.jizhang.xiaomeng.data.model.Account
import kotlinx.coroutines.flow.Flow

class AccountRepository(
    private val accountDao: AccountDao,
    private val transactionDao: TransactionDao
) {
    val allAccounts: Flow<List<Account>> = accountDao.getAllAccounts()

    suspend fun getAccountById(id: Long): Account? = accountDao.getAccountById(id)

    suspend fun insertAccount(account: Account): Long = accountDao.insertAccount(account)

    suspend fun updateAccount(account: Account) = accountDao.updateAccount(account)

    /**
     * 删除账户时保留历史账单，仅解除账户关联，避免误删账目。
     */
    suspend fun deleteAccount(account: Account) {
        transactionDao.clearAccount(account.id)
        transactionDao.clearToAccount(account.id)
        accountDao.deleteAccount(account)
    }
}
