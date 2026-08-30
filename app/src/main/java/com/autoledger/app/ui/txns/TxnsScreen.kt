package com.autoledger.app.ui.txns

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.autoledger.app.data.LedgerRepository
import com.autoledger.app.data.TxnEntity
import com.autoledger.app.data.TxnType
import com.autoledger.app.ui.common.DayHeader
import com.autoledger.app.ui.common.EmptyHint
import com.autoledger.app.ui.common.TxnRow
import com.autoledger.app.util.Dates
import com.autoledger.app.util.Money
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun TxnsScreen(repo: LedgerRepository, onEdit: (TxnEntity) -> Unit) {
    var ym by remember { mutableStateOf(YearMonth.now()) }
    val range = remember(ym) { Dates.monthRange(ym) }
    val txns by remember(ym) { repo.observeTxnsBetween(range.first, range.last) }.collectAsState(initial = emptyList())
    val accounts by repo.observeAccounts().collectAsState(initial = emptyList())
    val categories by repo.observeCategories().collectAsState(initial = emptyList())

    val monthExpense = txns.filter { it.type == TxnType.EXPENSE }.sumOf { it.amountCents }
    val monthIncome = txns.filter { it.type == TxnType.INCOME }.sumOf { it.amountCents }

    Column(Modifier.fillMaxSize()) {
        // 月份切换
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { ym = ym.minusMonths(1) }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "上个月")
            }
            Text(
                Dates.monthLabel(ym),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            IconButton(onClick = { ym = ym.plusMonths(1) }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "下个月")
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(24.dp),
        ) {
            Text(
                "支出 ¥" + Money.fmt(monthExpense),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "收入 ¥" + Money.fmt(monthIncome),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Spacer(Modifier.height(4.dp))

        if (txns.isEmpty()) {
            EmptyHint("${Dates.monthLabel(ym)} 没有记录")
        } else {
            val grouped = remember(txns) {
                txns.sortedByDescending { it.ts }.groupBy { Dates.localDate(it.ts) }
            }
            LazyColumn(Modifier.fillMaxSize()) {
                grouped.forEach { (day, list) ->
                    item(key = "day-$day") {
                        val dayExpense = list.filter { it.type == TxnType.EXPENSE }.sumOf { it.amountCents }
                        val dayIncome = list.filter { it.type == TxnType.INCOME }.sumOf { it.amountCents }
                        DayHeader(Dates.dayLabel(day.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()) + " " + weekdayOf(day), dayExpense, dayIncome)
                    }
                    items(list, key = { it.id }) { t ->
                        Surface(color = MaterialTheme.colorScheme.surface) {
                            TxnRow(t, accounts, categories) { onEdit(t) }
                        }
                    }
                }
                item { Spacer(Modifier.height(96.dp)) }
            }
        }
    }
}

private fun weekdayOf(day: LocalDate): String {
    val names = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
    return names[day.dayOfWeek.value - 1]
}
