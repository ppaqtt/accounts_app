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
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index("categoryId"),
        Index("bookId"),
        Index("accountId"),
        Index("toAccountId"),
        Index("externalId")
    ]
)
data class Transaction(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val amount: Double,
    val type: TransactionType,
    val categoryId: Long,
    val note: String = "",
    val tags: String = "", // 逗号分隔的标签，如 "工作,餐饮"
    val date: Date,
    val createdAt: Date = Date(),
    val bookId: String = "日常账本",
    // 资金账户；转账时 accountId 为转出账户，toAccountId 为转入账户
    val accountId: Long? = null,
    val toAccountId: Long? = null,
    // 导入账单的交易单号，用于去重
    val externalId: String? = null
)
