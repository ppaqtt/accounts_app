package com.jizhang.xiaomeng.ui.utils

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

class BudgetManager(context: Context) {
    private val prefs = context.getSharedPreferences("budget_prefs", Context.MODE_PRIVATE)

    val monthlyBudgetState = mutableStateOf(prefs.getFloat("monthly_budget", 0.0f).toDouble())
    val carryOverState = mutableStateOf(prefs.getBoolean("carry_over", false))

    var monthlyBudget: Double
        get() = monthlyBudgetState.value
        set(value) {
            monthlyBudgetState.value = value
            prefs.edit().putFloat("monthly_budget", value.toFloat()).apply()
        }

    /** 是否把上月节余结转到本月预算 */
    var carryOverEnabled: Boolean
        get() = carryOverState.value
        set(value) {
            carryOverState.value = value
            prefs.edit().putBoolean("carry_over", value).apply()
        }

    /** 上月结余 = 上月预算 - 上月支出，最低为 0 */
    fun carryOverAmount(previousMonthExpense: Double): Double {
        if (!carryOverEnabled || monthlyBudget <= 0) return 0.0
        return (monthlyBudget - previousMonthExpense).coerceAtLeast(0.0)
    }

    /** 本月实际可用预算（基础预算 + 上月结转） */
    fun effectiveBudget(previousMonthExpense: Double = 0.0): Double {
        if (monthlyBudget <= 0) return 0.0
        return monthlyBudget + carryOverAmount(previousMonthExpense)
    }

    fun getBudgetProgress(expense: Double, previousMonthExpense: Double = 0.0): Pair<Double, Boolean> {
        val budget = effectiveBudget(previousMonthExpense)
        if (budget <= 0) return Pair(0.0, false)
        val progress = (expense / budget).coerceIn(0.0, 1.0)
        val isOverBudget = expense > budget
        return Pair(progress, isOverBudget)
    }
}

val LocalBudgetManager = compositionLocalOf<BudgetManager> {
    error("No BudgetManager provided")
}

@Composable
fun ProvideBudgetManager(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val budgetManager = remember { BudgetManager(context) }
    CompositionLocalProvider(LocalBudgetManager provides budgetManager) {
        content()
    }
}
