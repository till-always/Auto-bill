package com.autoledger.app.data

/** 账户类型 */
enum class AccountType { BANK, ALIPAY, WECHAT, CASH, OTHER }

/** 分类方向（分类只分收入/支出两类） */
enum class Direction { EXPENSE, INCOME }

/** 交易类型 */
enum class TxnType { EXPENSE, INCOME, TRANSFER }

/** 交易来源 */
enum class TxnSource { NOTIFY, A11Y, MANUAL }

fun Direction.toTxnType(): TxnType = when (this) {
    Direction.EXPENSE -> TxnType.EXPENSE
    Direction.INCOME -> TxnType.INCOME
}

fun TxnType.directionOrNull(): Direction? = when (this) {
    TxnType.EXPENSE -> Direction.EXPENSE
    TxnType.INCOME -> Direction.INCOME
    TxnType.TRANSFER -> null
}

fun AccountType.label(): String = when (this) {
    AccountType.BANK -> "银行卡"
    AccountType.ALIPAY -> "支付宝"
    AccountType.WECHAT -> "微信"
    AccountType.CASH -> "现金"
    AccountType.OTHER -> "其他"
}

fun AccountType.emoji(): String = when (this) {
    AccountType.BANK -> "🏦"
    AccountType.ALIPAY -> "💠"
    AccountType.WECHAT -> "💬"
    AccountType.CASH -> "💵"
    AccountType.OTHER -> "📇"
}

fun TxnSource.label(): String = when (this) {
    TxnSource.NOTIFY -> "通知"
    TxnSource.A11Y -> "识别"
    TxnSource.MANUAL -> "手动"
}
