package com.jizhang.xiaomeng.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.jizhang.xiaomeng.data.dao.AccountDao
import com.jizhang.xiaomeng.data.dao.CategoryDao
import com.jizhang.xiaomeng.data.dao.RecurringTransactionDao
import com.jizhang.xiaomeng.data.dao.TransactionDao
import com.jizhang.xiaomeng.data.model.Account
import com.jizhang.xiaomeng.data.model.AccountType
import com.jizhang.xiaomeng.data.model.Category
import com.jizhang.xiaomeng.data.model.RecurringTransaction
import com.jizhang.xiaomeng.data.model.Transaction
import com.jizhang.xiaomeng.data.model.TransactionType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [Transaction::class, Category::class, RecurringTransaction::class, Account::class],
    version = 3,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun transactionDao(): TransactionDao
    abstract fun categoryDao(): CategoryDao
    abstract fun recurringTransactionDao(): RecurringTransactionDao
    abstract fun accountDao(): AccountDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `accountId` INTEGER")
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `toAccountId` INTEGER")
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `currency` TEXT NOT NULL DEFAULT 'CNY'")
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `originalAmount` REAL")
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `exchangeRate` REAL NOT NULL DEFAULT 1.0")

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `accounts` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                            "`name` TEXT NOT NULL, `type` TEXT NOT NULL, `initialBalance` REAL NOT NULL, " +
                            "`icon` TEXT NOT NULL, `color` TEXT NOT NULL, `isArchived` INTEGER NOT NULL, " +
                            "`sortOrder` INTEGER NOT NULL)"
                )

                db.execSQL(
                    "INSERT INTO `accounts` (`name`,`type`,`initialBalance`,`icon`,`color`,`isArchived`,`sortOrder`) " +
                            "SELECT '现金','CASH',0,'payments','#4CAF50',0,0 WHERE NOT EXISTS (SELECT 1 FROM `accounts`)"
                )
                db.execSQL(
                    "INSERT INTO `accounts` (`name`,`type`,`initialBalance`,`icon`,`color`,`isArchived`,`sortOrder`) " +
                            "SELECT '支付宝','ALIPAY',0,'account_balance_wallet','#2196F3',0,1 WHERE NOT EXISTS (SELECT 1 FROM `accounts` WHERE `name`='支付宝')"
                )
                db.execSQL(
                    "INSERT INTO `accounts` (`name`,`type`,`initialBalance`,`icon`,`color`,`isArchived`,`sortOrder`) " +
                            "SELECT '微信','WECHAT',0,'phone_android','#4CAF50',0,2 WHERE NOT EXISTS (SELECT 1 FROM `accounts` WHERE `name`='微信')"
                )
                db.execSQL(
                    "INSERT INTO `accounts` (`name`,`type`,`initialBalance`,`icon`,`color`,`isArchived`,`sortOrder`) " +
                            "SELECT '银行卡','BANK_CARD',0,'account_balance','#FF9800',0,3 WHERE NOT EXISTS (SELECT 1 FROM `accounts` WHERE `name`='银行卡')"
                )
                db.execSQL(
                    "INSERT INTO `accounts` (`name`,`type`,`initialBalance`,`icon`,`color`,`isArchived`,`sortOrder`) " +
                            "SELECT '信用卡','CREDIT_CARD',0,'credit_card','#F44336',0,4 WHERE NOT EXISTS (SELECT 1 FROM `accounts` WHERE `name`='信用卡')"
                )

                db.execSQL(
                    "INSERT INTO `categories` (`name`,`icon`,`type`,`isDefault`) " +
                            "SELECT '转账','swap_horiz','TRANSFER',1 WHERE NOT EXISTS (SELECT 1 FROM `categories` WHERE `type`='TRANSFER')"
                )
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "jizhangben_database"
                )
                    .addMigrations(MIGRATION_2_3)
                    .addCallback(DatabaseCallback())
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }

        private class DatabaseCallback : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                CoroutineScope(Dispatchers.IO).launch {
                    INSTANCE?.let { database ->
                        prepopulateCategories(database.categoryDao())
                        prepopulateAccounts(database.accountDao())
                    }
                }
            }
        }

        private suspend fun prepopulateAccounts(dao: AccountDao) {
            if (dao.getAccountsOnce().isNotEmpty()) return
            val accounts = listOf(
                Account(name = "现金", type = AccountType.CASH, icon = "payments", color = "#4CAF50", sortOrder = 0),
                Account(name = "支付宝", type = AccountType.ALIPAY, icon = "account_balance_wallet", color = "#2196F3", sortOrder = 1),
                Account(name = "微信", type = AccountType.WECHAT, icon = "phone_android", color = "#4CAF50", sortOrder = 2),
                Account(name = "银行卡", type = AccountType.BANK_CARD, icon = "account_balance", color = "#FF9800", sortOrder = 3),
                Account(name = "信用卡", type = AccountType.CREDIT_CARD, icon = "credit_card", color = "#F44336", sortOrder = 4)
            )
            accounts.forEach { dao.insertAccount(it) }
        }

        private suspend fun prepopulateCategories(dao: CategoryDao) {
            val expenseCategories = listOf(
                Category(name = "餐饮", icon = "restaurant", type = TransactionType.EXPENSE, isDefault = true),
                Category(name = "交通", icon = "directions_car", type = TransactionType.EXPENSE, isDefault = true),
                Category(name = "购物", icon = "shopping_bag", type = TransactionType.EXPENSE, isDefault = true),
                Category(name = "娱乐", icon = "movie", type = TransactionType.EXPENSE, isDefault = true),
                Category(name = "居住", icon = "home", type = TransactionType.EXPENSE, isDefault = true),
                Category(name = "医疗", icon = "medical_services", type = TransactionType.EXPENSE, isDefault = true),
                Category(name = "教育", icon = "school", type = TransactionType.EXPENSE, isDefault = true),
                Category(name = "通讯", icon = "phone_android", type = TransactionType.EXPENSE, isDefault = true),
                Category(name = "服饰", icon = "checkroom", type = TransactionType.EXPENSE, isDefault = true),
                Category(name = "其他", icon = "more_horiz", type = TransactionType.EXPENSE, isDefault = true)
            )

            val incomeCategories = listOf(
                Category(name = "工资", icon = "account_balance_wallet", type = TransactionType.INCOME, isDefault = true),
                Category(name = "奖金", icon = "card_giftcard", type = TransactionType.INCOME, isDefault = true),
                Category(name = "投资", icon = "trending_up", type = TransactionType.INCOME, isDefault = true),
                Category(name = "兼职", icon = "work", type = TransactionType.INCOME, isDefault = true),
                Category(name = "其他", icon = "more_horiz", type = TransactionType.INCOME, isDefault = true)
            )

            val transferCategory = Category(
                name = "转账",
                icon = "swap_horiz",
                type = TransactionType.TRANSFER,
                isDefault = true
            )

            (expenseCategories + incomeCategories + transferCategory).forEach {
                dao.insertCategory(it)
            }
        }
    }
}
