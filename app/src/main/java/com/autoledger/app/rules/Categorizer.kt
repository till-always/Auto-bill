package com.autoledger.app.rules

import com.autoledger.app.data.Direction

/** 规则 + 目标分类方向（DAO 联表投影） */
data class RuleWithCategory(
    val ruleId: Long,
    val keyword: String,
    val categoryId: Long,
    val direction: Direction,
)

/**
 * 自动分类：按「关键词包含」匹配商户名/备注/通知原文。
 * 规则按 id 顺序（即用户配置顺序）取第一个命中项。
 */
object Categorizer {

    fun pick(text: String?, direction: Direction, rules: List<RuleWithCategory>): Long? {
        if (text.isNullOrBlank()) return null
        val t = text.trim()
        return rules.firstOrNull { rule ->
            rule.direction == direction && rule.keyword.isNotBlank() && t.contains(rule.keyword, ignoreCase = true)
        }?.categoryId
    }
}
