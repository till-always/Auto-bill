package com.autoledger.app

import com.autoledger.app.capture.TxnMatcher
import com.autoledger.app.data.TxnEntity
import com.autoledger.app.data.TxnSource
import com.autoledger.app.data.TxnType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TxnMatcherTest {

    private val pkg = "com.tencent.mm"
    private val now = 1_000_000_000_000L

    private fun txn(
        id: Long,
        amount: Long,
        ts: Long,
        enriched: Boolean = false,
        type: TxnType = TxnType.EXPENSE,
        source: TxnSource = TxnSource.NOTIFY,
    ) = TxnEntity(
        id = id, type = type, amountCents = amount,
        accountId = 1, ts = ts, source = source, sourcePackage = pkg, enriched = enriched,
    )

    @Test
    fun `matches latest unenriched within window`() {
        val candidates = listOf(
            txn(1, 2500, now - 10 * 60_000),
            txn(2, 2500, now - 60_000),
        )
        val m = TxnMatcher.match(candidates, pkg, 2500, now)!!
        assertEquals(2L, m.id)
    }

    @Test
    fun `skips enriched`() {
        val candidates = listOf(txn(1, 2500, now - 60_000, enriched = true))
        assertNull(TxnMatcher.match(candidates, pkg, 2500, now))
    }

    @Test
    fun `skips different amount`() {
        val candidates = listOf(txn(1, 2600, now - 60_000))
        assertNull(TxnMatcher.match(candidates, pkg, 2500, now))
    }

    @Test
    fun `skips outside window`() {
        val candidates = listOf(txn(1, 2500, now - 16 * 60_000))
        assertNull(TxnMatcher.match(candidates, pkg, 2500, now))
    }

    @Test
    fun `skips income and manual`() {
        val candidates = listOf(
            txn(1, 2500, now - 60_000, type = TxnType.INCOME),
            txn(2, 2500, now - 60_000, source = TxnSource.MANUAL),
        )
        assertNull(TxnMatcher.match(candidates, pkg, 2500, now))
    }

    @Test
    fun `different package skipped`() {
        val candidates = listOf(txn(1, 2500, now - 60_000).copy(sourcePackage = "com.eg.android.AlipayGphone"))
        assertNull(TxnMatcher.match(candidates, pkg, 2500, now))
    }
}
