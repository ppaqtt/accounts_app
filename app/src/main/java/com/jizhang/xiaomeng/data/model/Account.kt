package com.jizhang.xiaomeng.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class AccountType(val displayName: String, val isLiability: Boolean = false) {
    CASH("现金"),
    BANK_CARD("银行卡"),
    ALIPAY("支付宝"),
    WECHAT("微信"),
    CREDIT_CARD("信用卡", true),
    OTHER("其他")
}

@Entity(tableName = "accounts")
data class Account(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: AccountType = AccountType.CASH,
    val initialBalance: Double = 0.0,
    val icon: String = "account_balance_wallet",
    val color: String = "#2196F3",
    val isArchived: Boolean = false,
    val sortOrder: Int = 0
)

data class AccountBalance(
    val account: Account,
    val balance: Double
)
