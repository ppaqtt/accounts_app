package com.jizhang.xiaomeng

import android.app.Application
import com.jizhang.xiaomeng.data.db.AppDatabase
import com.jizhang.xiaomeng.data.repository.AccountRepository
import com.jizhang.xiaomeng.data.repository.CategoryRepository
import com.jizhang.xiaomeng.data.repository.RecurringTransactionRepository
import com.jizhang.xiaomeng.data.repository.TransactionRepository
import com.jizhang.xiaomeng.ui.utils.AutoBackupManager
import com.jizhang.xiaomeng.ui.utils.QuickAddShortcut
import com.jizhang.xiaomeng.ui.utils.RecurringTransactionReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class JiZhangBenApplication : Application() {
    // 使用 getter 而不是 lazy：从备份恢复后数据库实例会被重置，需要重新打开。
    val database: AppDatabase
        get() = AppDatabase.getDatabase(this)
    val transactionRepository: TransactionRepository
        get() = TransactionRepository(database.transactionDao())
    val categoryRepository: CategoryRepository
        get() = CategoryRepository(database.categoryDao())
    val recurringTransactionRepository: RecurringTransactionRepository
        get() = RecurringTransactionRepository(database.recurringTransactionDao())
    val accountRepository: AccountRepository
        get() = AccountRepository(database.accountDao(), database.transactionDao())
}
