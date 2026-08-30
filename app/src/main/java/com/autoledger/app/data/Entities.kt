package com.autoledger.app.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: AccountType,
    /** 银行卡尾号 4 位，用于自动匹配支付页识别结果；非银行卡为 null */
    val last4: String? = null,
    /** 当前余额（分）。交易会自动增减；支持手动修改对齐 */
    val balanceCents: Long = 0,
    val sortOrder: Int = 0,
)

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val direction: Direction,
    /** 展示用 emoji */
    val icon: String = "📦",
    val sortOrder: Int = 0,
)

@Entity(
    tableName = "txns",
    indices = [
        Index("ts"),
        Index("sourcePackage", "amountCents", "enriched"),
    ],
)
data class TxnEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: TxnType,
    /** 金额（分），恒为正数 */
    val amountCents: Long,
    /** 支出=付款账户；收入=收款账户；转账=转出账户 */
    val accountId: Long,
    /** 仅转账使用：转入账户 */
    val toAccountId: Long? = null,
    /** 转账无分类 */
    val categoryId: Long? = null,
    val ts: Long,
    val source: TxnSource,
    /** 自动捕获来源：com.tencent.mm / com.eg.android.AlipayGphone */
    val sourcePackage: String? = null,
    val merchant: String? = null,
    val note: String? = null,
    /** 无障碍服务是否已用支付页信息回填过（用于匹配窗口判断） */
    val enriched: Boolean = false,
)

@Entity(tableName = "rules")
data class RuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** 关键词，匹配商户名/备注/原始通知文本 */
    val keyword: String,
    val categoryId: Long,
)
