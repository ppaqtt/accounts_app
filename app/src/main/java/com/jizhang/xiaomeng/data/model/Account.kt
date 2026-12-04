package com.jizhang.xiaomeng.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.Date

enum class AccountType(
    val displayName: String,
    val icon: String,
    val isLiability: Boolean
) {
    CASH("现金", "payments", false),
    BANK_CARD("银行卡", "account_balance", false),
    CREDIT_CARD("信用卡", "credit_card", true),
    ALIPAY("支付宝", "smartphone", false),
    WECHAT("微信", "chat", false)
}

/**
 * 账户/资产。信用卡属于负债账户，initialBalance 表示初始欠款（正数）。
 * 信用卡的账单日、还款日、额度用于提醒与额度展示。
 */
@Entity(tableName = "accounts")
data class Account(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: AccountType,
    val initialBalance: Double = 0.0,
    val creditLimit: Double = 0.0,
    val billingDay: Int = 1,
    val repaymentDay: Int = 10,
    val note: String = "",
    val isDefault: Boolean = false,
    val createdAt: Date = Date()
)
