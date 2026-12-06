package com.jizhang.xiaomeng.ui.utils

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.jizhang.xiaomeng.JiZhangBenApplication
import com.jizhang.xiaomeng.data.model.Transaction
import com.jizhang.xiaomeng.data.model.TransactionType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Date

class RecurringTransactionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == "com.jizhang.xiaomeng.ACTION_CHECK_RECURRING") {
            val app = context.applicationContext as JiZhangBenApplication
            val repository = app.recurringTransactionRepository
            val transactionRepository = app.transactionRepository
            val accountRepository = app.accountRepository

            val today = Calendar.getInstance().get(Calendar.DAY_OF_MONTH)

            CoroutineScope(Dispatchers.IO).launch {
                val defaultAccountId = accountRepository.getAccountsOnce().firstOrNull()?.id
                // 获取今天需要执行的周期性账单
                repository.getRecurringTransactionsByDay(today).collect { list ->
                    list.filter { it.isEnabled }.forEach { recurring ->
                        // 创建一笔新的交易记录
                        val transaction = Transaction(
                            amount = recurring.amount,
                            type = recurring.type,
                            categoryId = recurring.categoryId,
                            note = recurring.note.ifEmpty { "周期性账单" },
                            date = Date(),
                            accountId = defaultAccountId
                        )
                        transactionRepository.insertTransaction(transaction)
                    }
                }
            }
        }
    }
}
