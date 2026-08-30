package com.autoledger.app.capture

import com.autoledger.app.data.TxnEntity
import com.autoledger.app.data.TxnSource
import com.autoledger.app.data.TxnType

/**
 * 无障碍识别结果 <-> 通知记录 的匹配逻辑（纯 Kotlin，可单元测试）。
 * 支付成功页出现时，从近窗口内同来源、同金额、未回填的自动支出记录中取最新一条。
 */
object TxnMatcher {

    const val MATCH_WINDOW_MS: Long = 15 * 60_000L
    /** 允许页面时间略早于记录时间的容差（通知可能晚到） */
    const val FUTURE_TOLERANCE_MS: Long = 60_000L

    fun match(
        candidates: List<TxnEntity>,
        pkg: String,
        amountCents: Long,
        atTs: Long,
        windowMs: Long = MATCH_WINDOW_MS,
    ): TxnEntity? = candidates
        .asSequence()
        .filter {
            it.sourcePackage == pkg &&
                it.amountCents == amountCents &&
                it.source == TxnSource.NOTIFY &&
                !it.enriched &&
                it.type == TxnType.EXPENSE &&
                it.ts in (atTs - windowMs)..(atTs + FUTURE_TOLERANCE_MS)
        }
        .maxByOrNull { it.ts }
}
