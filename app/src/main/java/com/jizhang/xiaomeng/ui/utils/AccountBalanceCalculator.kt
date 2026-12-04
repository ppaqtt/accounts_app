package com.jizhang.xiaomeng.ui.utils

import com.jizhang.xiaomeng.data.model.Account
import com.jizhang.xiaomeng.data.model.AccountType
import com.jizhang.xiaomeng.data.model.Transaction
import com.jizhang.xiaomeng.data.model.TransactionType
import java.util.Calendar

data class AccountBalance(
    val account: Account,
    val balance: Double
) {
    val isLiability: Boolean get() = account.type.isLiability

    /** 信用卡等负债账户待还金额 */
    val outstanding: Double
        get() = if (isLiability) (-balance).coerceAtLeast(0.0) else 0.0

    /** 信用卡可用额度 */
    val availableCredit: Double
        get() = if (isLiability && account.creditLimit > 0) {
            (account.creditLimit - outstanding).coerceAtLeast(0.0)
        } else 0.0
}

data class BalanceSummary(
    val totalAssets: Double,
    val totalLiabilities: Double,
    val netWorth: Double,
    val balances: List<AccountBalance>
)

data class NetWorthPoint(
    val year: Int,
    val month: Int,
    val netWorth: Double
) {
    val label: String get() = "${month + 1}月"
}

object AccountBalanceCalculator {

    fun calculate(accounts: List<Account>, transactions: List<Transaction>): BalanceSummary {
        val balanceMap = accounts.associate { account ->
            account.id to initialValue(account)
        }.toMutableMap()

        transactions.forEach { transaction ->
            val amount = transaction.amount
            when (transaction.type) {
                TransactionType.EXPENSE -> {
                    transaction.accountId?.let { id ->
                        if (balanceMap.containsKey(id)) balanceMap[id] = balanceMap.getValue(id) - amount
                    }
                }
                TransactionType.INCOME -> {
                    transaction.accountId?.let { id ->
                        if (balanceMap.containsKey(id)) balanceMap[id] = balanceMap.getValue(id) + amount
                    }
                }
                TransactionType.TRANSFER -> {
                    transaction.accountId?.let { fromId ->
                        if (balanceMap.containsKey(fromId)) balanceMap[fromId] = balanceMap.getValue(fromId) - amount
                    }
                    transaction.toAccountId?.let { toId ->
                        if (balanceMap.containsKey(toId)) balanceMap[toId] = balanceMap.getValue(toId) + amount
                    }
                }
            }
        }

        val balances = accounts.map { AccountBalance(it, balanceMap[it.id] ?: initialValue(it)) }
        val totalAssets = balances.filter { !it.isLiability }.sumOf { it.balance }
        val totalLiabilities = balances.filter { it.isLiability }.sumOf { it.outstanding }
        return BalanceSummary(
            totalAssets = totalAssets,
            totalLiabilities = totalLiabilities,
            netWorth = totalAssets - totalLiabilities,
            balances = balances
        )
    }

    private fun initialValue(account: Account): Double =
        if (account.type == AccountType.CREDIT_CARD) -account.initialBalance else account.initialBalance

    /**
     * 最近 [months] 个月的月末净资产，用于趋势曲线。
     * 转账只在账户之间流动，不影响净资产。
     */
    fun netWorthSeries(
        accounts: List<Account>,
        transactions: List<Transaction>,
        months: Int = 6
    ): List<NetWorthPoint> {
        val base = accounts.sumOf { initialValue(it) }
        val now = Calendar.getInstance()
        val points = mutableListOf<NetWorthPoint>()

        for (offset in months - 1 downTo 0) {
            val calendar = Calendar.getInstance().apply {
                time = now.time
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                add(Calendar.MONTH, -offset)
                set(
                    Calendar.DAY_OF_MONTH,
                    getActualMaximum(Calendar.DAY_OF_MONTH)
                )
                set(Calendar.HOUR_OF_DAY, 23)
                set(Calendar.MINUTE, 59)
                set(Calendar.SECOND, 59)
            }
            val endTime = calendar.timeInMillis
            val flow = transactions
                .filter { it.date.time <= endTime }
                .sumOf { transaction ->
                    when (transaction.type) {
                        TransactionType.INCOME -> transaction.amount
                        TransactionType.EXPENSE -> -transaction.amount
                        TransactionType.TRANSFER -> 0.0
                    }
                }
            points.add(
                NetWorthPoint(
                    year = calendar.get(Calendar.YEAR),
                    month = calendar.get(Calendar.MONTH),
                    netWorth = base + flow
                )
            )
        }
        return points
    }
}
