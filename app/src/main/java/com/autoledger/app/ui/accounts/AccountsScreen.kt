package com.autoledger.app.ui.accounts

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.autoledger.app.data.AccountEntity
import com.autoledger.app.data.AccountType
import com.autoledger.app.data.LedgerRepository
import com.autoledger.app.data.label
import com.autoledger.app.util.Money
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccountsScreen(repo: LedgerRepository) {
    val accounts by repo.observeAccounts().collectAsState(initial = emptyList())
    var editing by remember { mutableStateOf<AccountEntity?>(null) }
    var adding by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var toast by remember { mutableStateOf<String?>(null) }

    toast?.let { msg ->
        android.widget.Toast.makeText(androidx.compose.ui.platform.LocalContext.current, msg, android.widget.Toast.LENGTH_LONG).show()
        toast = null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("账户", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            TextButton(onClick = { adding = true }) { Text("＋ 添加") }
        }
        Spacer(Modifier.height(8.dp))

        accounts.forEach { acc ->
            AccountCard(acc) { editing = acc }
            Spacer(Modifier.height(10.dp))
        }

        Spacer(Modifier.height(8.dp))
        Text(
            "提示：点击账户可修改余额对齐；添加银行卡时填写尾号 4 位，支付成功页识别到该卡时会自动归属到这张卡。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(80.dp))
    }

    if (adding) {
        AccountDialog(repo, null, onDismiss = { adding = false }, onToast = { toast = it })
    }
    editing?.let { acc ->
        AccountDialog(repo, acc, onDismiss = { editing = null }, onToast = { toast = it })
    }
}

@Composable
private fun AccountCard(account: AccountEntity, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(44.dp),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Text(account.type.emojiCompat(), style = MaterialTheme.typography.titleLarge)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(account.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                Text(
                    buildString {
                        append(account.type.label())
                        account.last4?.let { append(" · 尾号").append(it) }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                "¥" + Money.fmt(account.balanceCents),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

private fun AccountType.emojiCompat(): String = when (this) {
    AccountType.BANK -> "🏦"
    AccountType.ALIPAY -> "💠"
    AccountType.WECHAT -> "💬"
    AccountType.CASH -> "💵"
    AccountType.OTHER -> "📇"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccountDialog(
    repo: LedgerRepository,
    existing: AccountEntity?,
    onDismiss: () -> Unit,
    onToast: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var type by remember { mutableStateOf(existing?.type ?: AccountType.BANK) }
    var last4 by remember { mutableStateOf(existing?.last4.orEmpty()) }
    var balance by remember { mutableStateOf(existing?.let { Money.fmt(it.balanceCents) } ?: "0.00") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "添加账户" else "编辑账户") },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; error = null },
                    label = { Text("名称（如：招行储蓄卡）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AccountType.entries.forEach { t ->
                        FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t.label()) })
                    }
                }
                if (type == AccountType.BANK) {
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = last4,
                        onValueChange = { v -> last4 = v.filter { it.isDigit() }.take(4) },
                        label = { Text("卡尾号 4 位（用于自动匹配，可选）") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = balance,
                    onValueChange = { balance = it; error = null },
                    label = { Text(if (existing == null) "初始余额" else "当前余额（手动对齐）") },
                    singleLine = true,
                    prefix = { Text("¥") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                error?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val cents = Money.parseToCents(balance) ?: -1L
                if (name.isBlank()) {
                    error = "请填写名称"
                    return@Button
                }
                if (cents < 0) {
                    error = "余额格式不正确"
                    return@Button
                }
                scope.launch {
                    if (existing == null) {
                        repo.addAccount(name.trim(), type, last4.takeIf { it.length == 4 }, cents)
                    } else {
                        repo.updateAccount(
                            existing.copy(
                                name = name.trim(),
                                type = type,
                                last4 = last4.takeIf { it.length == 4 },
                                balanceCents = cents,
                            )
                        )
                    }
                    onDismiss()
                }
            }) { Text("保存") }
        },
        dismissButton = {
            Row {
                if (existing != null) {
                    TextButton(onClick = {
                        scope.launch {
                            val ok = repo.deleteAccount(existing.id)
                            if (!ok) onToast("该账户存在交易记录，请先处理相关账单")
                            onDismiss()
                        }
                    }) { Text("删除", color = MaterialTheme.colorScheme.error) }
                }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        },
    )
}
