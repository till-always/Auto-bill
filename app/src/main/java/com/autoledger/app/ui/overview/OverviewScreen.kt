package com.autoledger.app.ui.overview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.autoledger.app.data.LedgerRepository
import com.autoledger.app.data.TxnEntity
import com.autoledger.app.data.TxnType
import com.autoledger.app.ui.common.EmptyHint
import com.autoledger.app.ui.common.SectionCard
import com.autoledger.app.ui.common.TxnRow
import com.autoledger.app.util.Dates
import com.autoledger.app.util.Money
import java.time.YearMonth

@Composable
fun OverviewScreen(repo: LedgerRepository, onEdit: (TxnEntity) -> Unit) {
    val accounts by repo.observeAccounts().collectAsState(initial = emptyList())
    val categories by repo.observeCategories().collectAsState(initial = emptyList())
    val ym = remember { YearMonth.now() }
    val range = remember(ym) { Dates.monthRange(ym) }
    val monthTxns by remember(ym) { repo.observeTxnsBetween(range.first, range.last) }.collectAsState(initial = emptyList())
    val recent by repo.observeRecentTxns(10).collectAsState(initial = emptyList())

    val totalAssets = accounts.sumOf { it.balanceCents }
    val monthExpense = monthTxns.filter { it.type == TxnType.EXPENSE }.sumOf { it.amountCents }
    val monthIncome = monthTxns.filter { it.type == TxnType.INCOME }.sumOf { it.amountCents }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
    ) {
        // 资产总览卡
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(20.dp)) {
                Text(
                    "总资产",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f),
                )
                Text(
                    "¥" + Money.fmt(totalAssets),
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                    Column {
                        Text(
                            "本月支出",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f),
                        )
                        Text(
                            "¥" + Money.fmt(monthExpense),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                    Column {
                        Text(
                            "本月收入",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f),
                        )
                        Text(
                            "¥" + Money.fmt(monthIncome),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(20.dp))
        Text("最近记录", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))

        if (recent.isEmpty()) {
            EmptyHint("还没有记录。\n用微信/支付宝付一笔款，账单会自动出现在这里；也可以点「记一笔」手动添加。")
        } else {
            SectionCard {
                recent.forEachIndexed { i, t ->
                    TxnRow(t, accounts, categories) { onEdit(t) }
                    if (i < recent.lastIndex) {
                        com.autoledger.app.ui.common.LabeledDivider()
                    }
                }
            }
        }
        Spacer(Modifier.height(80.dp))
    }
}
