package com.autoledger.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.autoledger.app.data.AccountEntity
import com.autoledger.app.data.CategoryEntity
import com.autoledger.app.data.TxnEntity
import com.autoledger.app.data.TxnType
import com.autoledger.app.util.Dates
import com.autoledger.app.util.Money

/** 一笔交易在列表中的展示信息 */
data class TxnLabel(
    val title: String,
    val subtitle: String,
    val icon: String,
    val amountText: String,
    val isIncome: Boolean,
)

fun resolveTxnLabel(
    txn: TxnEntity,
    accounts: List<AccountEntity>,
    categories: List<CategoryEntity>,
): TxnLabel {
    fun accName(id: Long?): String = accounts.firstOrNull { it.id == id }?.name ?: "账户"
    return when (txn.type) {
        TxnType.EXPENSE -> {
            val cat = categories.firstOrNull { it.id == txn.categoryId }
            TxnLabel(
                title = cat?.name ?: txn.merchant?.takeIf { it.isNotBlank() } ?: "支出",
                subtitle = buildString {
                    append(accName(txn.accountId))
                    if (!txn.merchant.isNullOrBlank() && cat != null) append(" · ").append(txn.merchant)
                },
                icon = cat?.icon ?: "💸",
                amountText = "-" + Money.fmt(txn.amountCents),
                isIncome = false,
            )
        }
        TxnType.INCOME -> {
            val cat = categories.firstOrNull { it.id == txn.categoryId }
            TxnLabel(
                title = cat?.name ?: txn.merchant?.takeIf { it.isNotBlank() } ?: "收入",
                subtitle = accName(txn.accountId),
                icon = cat?.icon ?: "💰",
                amountText = "+" + Money.fmt(txn.amountCents),
                isIncome = true,
            )
        }
        TxnType.TRANSFER -> TxnLabel(
            title = "转账",
            subtitle = accName(txn.accountId) + " → " + accName(txn.toAccountId),
            icon = "🔄",
            amountText = Money.fmt(txn.amountCents),
            isIncome = false,
        )
    }
}

@Composable
fun TxnRow(txn: TxnEntity, accounts: List<AccountEntity>, categories: List<CategoryEntity>, onClick: () -> Unit) {
    val label = resolveTxnLabel(txn, accounts, categories)
    val amountColor = when {
        txn.type == TxnType.INCOME -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Text(label.icon, style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(label.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (label.subtitle.isNotBlank()) {
                Text(
                    label.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(label.amountText, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = amountColor)
            Text(
                Dates.timeLabel(txn.ts),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun DayHeader(text: String, expense: Long, income: Long) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        if (expense > 0) Text("支 " + Money.fmt(expense), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (expense > 0 && income > 0) Spacer(Modifier.width(10.dp))
        if (income > 0) Text("收 +" + Money.fmt(income), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
fun SectionCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
    ) {
        Column { content() }
    }
}

@Composable
fun EmptyHint(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 32.dp, horizontal = 24.dp),
    )
}

@Composable
fun LabeledDivider() = HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

@Composable
fun KeyValueRow(key: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(key, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}
