package com.autoledger.app

import com.autoledger.app.data.Direction
import com.autoledger.app.rules.Categorizer
import com.autoledger.app.rules.RuleWithCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CategorizerTest {

    private val rules = listOf(
        RuleWithCategory(1, "滴滴", 100, Direction.EXPENSE),
        RuleWithCategory(2, "瑞幸", 200, Direction.EXPENSE),
        RuleWithCategory(3, "工资", 300, Direction.INCOME),
    )

    @Test
    fun `matches keyword`() {
        assertEquals(100L, Categorizer.pick("滴滴出行", Direction.EXPENSE, rules))
        assertEquals(200L, Categorizer.pick("瑞幸咖啡 小程序", Direction.EXPENSE, rules))
    }

    @Test
    fun `direction filtered`() {
        assertNull(Categorizer.pick("滴滴出行", Direction.INCOME, rules))
        assertNull(Categorizer.pick("本月工资", Direction.EXPENSE, rules))
    }

    @Test
    fun `blank text returns null`() {
        assertNull(Categorizer.pick(null, Direction.EXPENSE, rules))
        assertNull(Categorizer.pick("  ", Direction.EXPENSE, rules))
    }

    @Test
    fun `no match returns null`() {
        assertNull(Categorizer.pick("某某商城", Direction.EXPENSE, rules))
    }

    @Test
    fun `first matching rule wins`() {
        val more = rules + RuleWithCategory(4, "出行", 400, Direction.EXPENSE)
        assertEquals(100L, Categorizer.pick("滴滴出行", Direction.EXPENSE, more))
    }
}
