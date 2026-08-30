package com.autoledger.app.ui.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.autoledger.app.data.Direction
import com.autoledger.app.data.LedgerRepository
import com.autoledger.app.data.directionOrNull
import com.autoledger.app.ui.common.EmptyHint
import com.autoledger.app.ui.common.SectionCard
import com.autoledger.app.util.Dates
import com.autoledger.app.util.Money
import java.time.YearMonth

private val periodLabels = listOf("本月", "近三月", "今年")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StatsScreen(repo: LedgerRepository) {
    val now = remember { YearMonth.now() }
    var periodIdx by remember { mutableIntStateOf(0) }
    var dirIdx by remember { mutableIntStateOf(0) }
    val direction = if (dirIdx == 0) Direction.EXPENSE else Direction.INCOME

    val thisMonth = Dates.monthRange(now)
    val periodRange = when (periodIdx) {
        0 -> thisMonth
        1 -> Dates.monthRange(now.minusMonths(2)).first..thisMonth.last
        else -> Dates.monthRange(YearMonth.of(now.year, 1)).first..thisMonth.last
    }
    val periodTxns by remember(periodRange) { repo.observeTxnsBetween(periodRange.first, periodRange.last) }
        .collectAsState(initial = emptyList())
    val categories by repo.observeCategories().collectAsState(initial = emptyList())

    // 近 6 个月趋势
    val trendMonths = remember(now) { (5 downTo 0).map { now.minusMonths(it.toLong()) } }
    val trendRange = remember(trendMonths) {
        Dates.monthRange(trendMonths.first()).first..Dates.monthRange(trendMonths.last()).last
    }
    val trendTxns by remember(trendRange) { repo.observeTxnsBetween(trendRange.first, trendRange.last) }
        .collectAsState(initial = emptyList())

    val filtered = periodTxns.filter { it.type.directionOrNull() == direction }
    val total = filtered.sumOf { it.amountCents }
    val byCategory = filtered
        .groupBy { it.categoryId }
        .map { (cid, list) ->
            val cat = categories.firstOrNull { it.id == cid }
            Triple(cat?.name ?: "未分类", cat?.icon ?: "❔", list.sumOf { it.amountCents })
        }
        .sortedByDescending { it.third }

    val trend = trendMonths.map { ym ->
        val r = Dates.monthRange(ym)
        ym to trendTxns.filter { it.type.directionOrNull() == direction && it.ts in r }.sumOf { it.amountCents }
    }
    val trendMax = trend.maxOf { it.second }.coerceAtLeast(1L)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            periodLabels.forEachIndexed { i, label ->
                FilterChip(selected = periodIdx == i, onClick = { periodIdx = i }, label = { Text(label) })
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = dirIdx == 0, onClick = { dirIdx = 0 }, label = { Text("支出") })
            FilterChip(selected = dirIdx == 1, onClick = { dirIdx = 1 }, label = { Text("收入") })
        }
        Spacer(Modifier.height(16.dp))

        // 总额
        SectionCard {
            Column(Modifier.padding(16.dp)) {
                Text(
                    "${periodLabels[periodIdx]}${if (dirIdx == 0) "支出" else "收入"}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "¥" + Money.fmt(total),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Spacer(Modifier.height(16.dp))

        // 分类排行
        Text("分类排行", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        if (byCategory.isEmpty()) {
            EmptyHint("该周期内暂无数据")
        } else {
            SectionCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    byCategory.forEach { (name, icon, amount) ->
                        val frac = if (total > 0) amount.toFloat() / total else 0f
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(icon, style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Row {
                                    Text(
                                        name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        "${(frac * 100).toInt()}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                LinearProgressIndicator(
                                    progress = { frac.coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp)),
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Text(
                                "¥" + Money.fmt(amount),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))

        // 月度趋势（近6个月）
        Text("月度趋势（近6个月）", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        SectionCard {
            Column(Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    trend.forEach { (ym, sum) ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.weight(1f),
                        ) {
                            val frac = (sum.toFloat() / trendMax).coerceIn(0.02f, 1f)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height((110.dp * frac))
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(
                                        if (sum > 0) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceVariant,
                                    ),
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                Dates.shortMonthLabel(ym),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(80.dp))
    }
}
