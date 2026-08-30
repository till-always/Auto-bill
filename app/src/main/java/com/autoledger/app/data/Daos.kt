package com.autoledger.app.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao {

    @Query("SELECT * FROM accounts ORDER BY sortOrder, id")
    fun observeAll(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts ORDER BY sortOrder, id")
    suspend fun allOnce(): List<AccountEntity>

    @Query("SELECT * FROM accounts WHERE id = :id")
    suspend fun byId(id: Long): AccountEntity?

    @Query("SELECT * FROM accounts WHERE type = :type ORDER BY sortOrder, id LIMIT 1")
    suspend fun firstByType(type: AccountType): AccountEntity?

    @Query("SELECT * FROM accounts WHERE last4 = :last4 ORDER BY sortOrder, id LIMIT 1")
    suspend fun byLast4(last4: String): AccountEntity?

    @Query("SELECT COUNT(*) FROM accounts")
    suspend fun count(): Int

    @Insert
    suspend fun insert(account: AccountEntity): Long

    @Update
    suspend fun update(account: AccountEntity)

    @Delete
    suspend fun delete(account: AccountEntity)

    @Query("UPDATE accounts SET balanceCents = balanceCents + :delta WHERE id = :id")
    suspend fun addBalance(id: Long, delta: Long)

    @Query("UPDATE accounts SET balanceCents = :balance WHERE id = :id")
    suspend fun setBalance(id: Long, balance: Long)
}

@Dao
interface CategoryDao {

    @Query("SELECT * FROM categories ORDER BY direction, sortOrder, id")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY direction, sortOrder, id")
    suspend fun allOnce(): List<CategoryEntity>

    @Query("SELECT COUNT(*) FROM categories")
    suspend fun count(): Int

    @Insert
    suspend fun insert(category: CategoryEntity): Long

    @Update
    suspend fun update(category: CategoryEntity)

    @Delete
    suspend fun delete(category: CategoryEntity)

    @Query("UPDATE txns SET categoryId = NULL WHERE categoryId = :categoryId")
    suspend fun clearCategoryRefs(categoryId: Long)
}

@Dao
interface TxnDao {

    @Query("SELECT * FROM txns ORDER BY ts DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<TxnEntity>>

    @Query("SELECT * FROM txns WHERE ts BETWEEN :from AND :to ORDER BY ts DESC")
    fun observeBetween(from: Long, to: Long): Flow<List<TxnEntity>>

    @Query("SELECT * FROM txns WHERE id = :id")
    suspend fun byId(id: Long): TxnEntity?

    @Query("SELECT COUNT(*) FROM txns WHERE accountId = :accountId OR toAccountId = :accountId")
    suspend fun countForAccount(accountId: Long): Int

    /** 去重：同来源 + 同金额 + 时间窗内已存在自动记录 */
    @Query(
        "SELECT COUNT(*) FROM txns WHERE source IN ('NOTIFY','A11Y') " +
            "AND sourcePackage = :pkg AND amountCents = :amountCents AND ts BETWEEN :from AND :to"
    )
    suspend fun countAutoLike(pkg: String, amountCents: Long, from: Long, to: Long): Int

    /** 无障碍回填候选：同来源、同金额、未富集的支出记录 */
    @Query(
        "SELECT * FROM txns WHERE source = 'NOTIFY' AND sourcePackage = :pkg " +
            "AND amountCents = :amountCents AND enriched = 0 AND type = 'EXPENSE' " +
            "AND ts BETWEEN :from AND :to ORDER BY ts DESC"
    )
    suspend fun unenrichedExpenses(pkg: String, amountCents: Long, from: Long, to: Long): List<TxnEntity>

    @Insert
    suspend fun insert(txn: TxnEntity): Long

    @Update
    suspend fun update(txn: TxnEntity)

    @Query("DELETE FROM txns WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT * FROM txns ORDER BY ts")
    suspend fun allOnce(): List<TxnEntity>
}

@Dao
interface RuleDao {

    @Query("SELECT * FROM rules ORDER BY id")
    fun observeAll(): Flow<List<RuleEntity>>

    @Insert
    suspend fun insert(rule: RuleEntity): Long

    @Query("DELETE FROM rules WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM rules WHERE categoryId = :categoryId")
    suspend fun deleteForCategory(categoryId: Long)
}
