package com.autoledger.app.data

import androidx.room.Dao
import androidx.room.Query
import com.autoledger.app.rules.RuleWithCategory

@Dao
interface RuleQueryDao {
    /** 联表取出规则及其分类方向，供自动分类使用 */
    @Query(
        "SELECT r.id AS ruleId, r.keyword AS keyword, c.id AS categoryId, c.direction AS direction " +
            "FROM rules r JOIN categories c ON c.id = r.categoryId ORDER BY r.id"
    )
    suspend fun allWithDirection(): List<RuleWithCategory>
}
