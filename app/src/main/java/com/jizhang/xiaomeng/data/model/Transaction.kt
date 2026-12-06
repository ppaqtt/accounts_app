package com.jizhang.xiaomeng.data.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.Date

@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(
            entity = Category::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("categoryId")]
)
data class Transaction(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val amount: Double, // 本币（人民币）金额；多币种时按记账日汇率折算后的金额
    val type: TransactionType,
    val categoryId: Long,
    val note: String = "",
    val tags: String = "", // 逗号分隔的标签，如 "工作,餐饮"
    val date: Date,
    val createdAt: Date = Date(),
    val accountId: Long? = null, // 支出/收入账户；转账时为转出账户
    val toAccountId: Long? = null, // 转账时的转入账户
    val currency: String = "CNY", // 原币种代码
    val originalAmount: Double? = null, // 原币金额，本币记账为 null
    val exchangeRate: Double = 1.0 // 原币 -> 人民币 汇率
)
