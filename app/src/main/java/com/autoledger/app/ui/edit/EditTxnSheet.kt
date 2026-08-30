package com.autoledger.app.ui.edit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.autoledger.app.data.LedgerRepository
import com.autoledger.app.data.TxnEntity
import com.autoledger.app.data.TxnSource
import com.autoledger.app.data.TxnType
import com.autoledger.app.ui.EditTarget
import com.autoledger.app.util.Money
import kotlinx.coroutines.launch

/**
 * 记一笔 / 编辑账单。
 * 支持：支出 / 收入 / 转账（转出账户 -> 转入账户），分类、账户、商户、备注。
 * 保存时由仓库层自动完成对应账户余额的增减。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditTxnSheet(repo: LedgerRepository, target: EditTarget, onDismiss: () -> Unit) {
    val accounts by repo.observeAccounts().collectAsState(initial = emptyList())
    val categories by repo.observeCategories().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    val existing = (target as? EditTarget.Existing)?.txn

    var type by remember { mutableStateOf(existing?.type ?: TxnType.EXPENSE) }
    var amountText by remember { mutableStateOf(existing?.let { Money.fmt(it.amountCents) } ?: "") }
    var categoryId by remember { mutableStateOf(existing?.categoryId) }
    var accountId by remember { mutableStateOf<Long?>(existing?.accountId) }
    var toAccountId by remember { mutableStateOf<Long?>(existing?.toAccountId) }
    var merchant by remember { mutableStateOf(existing?.merchant.orEmpty()) }
    var note by remember { mutableStateOf(existing?.note.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    // 账户列表加载后补默认值
    LaunchedEffect(accounts, type) {
        if (accountId == null) accountId = accounts.firstOrNull()?.id
        if (toAccountId == null) toAccountId = accounts.lastOrNull()?.id
    }

    val directionCats = categories.filter {
        it.direction == (if (type == TxnType.INCOME) com.autoledger.app.data.Direction.INCOME else com.autoledger.app.data.Direction.EXPENSE)
    }
    LaunchedEffect(type, categories) {
        if (categoryId != null && directionCats.none { it.id == categoryId }) categoryId = null
    }

    fun save() {
        val amount = Money.parseToCents(amountText)
        when {
            amount == null || amount <= 0 -> error = "请输入正确的金额"
            accountId == null -> error = "请选择账户"
            type == TxnType.TRANSFER && toAccountId == null -> error = "请选择转入账户"
            type == TxnType.TRANSFER && toAccountId == accountId -> error = "转出与转入账户不能相同"
            else -> {
                val txn = TxnEntity(
                    id = existing?.id ?: 0,
                    type = type,
                    amountCents = amount,
                    accountId = accountId!!,
                    toAccountId = if (type == TxnType.TRANSFER) toAccountId else null,
                    categoryId = if (type == TxnType.TRANSFER) null else categoryId,
                    ts = existing?.ts ?: System.currentTimeMillis(),
                    source = existing?.source ?: TxnSource.MANUAL,
                    sourcePackage = existing?.sourcePackage,
                    merchant = merchant.trim().ifBlank { null },
                    note = note.trim().ifBlank { null },
                    enriched = existing?.enriched ?: false,
                )
                scope.launch {
                    if (existing == null) repo.addTxn(txn) else repo.updateTxn(txn)
                    onDismiss()
                }
            }
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(TxnType.EXPENSE to "支出", TxnType.INCOME to "收入", TxnType.TRANSFER to "转账").forEach { (t, label) ->
                    FilterChip(
                        selected = type == t,
                        onClick = { type = t; error = null },
                        label = { Text(label) },
                    )
                }
            }
            Spacer(Modifier.height(12.dp))

            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it; error = null },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("金额") },
                prefix = { Text("¥") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            Spacer(Modifier.height(12.dp))

            if (type != TxnType.TRANSFER) {
                Text("分类", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    directionCats.forEach { c ->
                        FilterChip(
                            selected = categoryId == c.id,
                            onClick = { categoryId = if (categoryId == c.id) null else c.id },
                            label = { Text(c.icon + c.name) },
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            if (type == TxnType.TRANSFER) {
                Text("转出账户", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    accounts.forEach { a ->
                        FilterChip(selected = accountId == a.id, onClick = { accountId = a.id }, label = { Text(a.name) })
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text("转入账户", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    accounts.forEach { a ->
                        FilterChip(selected = toAccountId == a.id, onClick = { toAccountId = a.id }, label = { Text(a.name) })
                    }
                }
            } else {
                Text("账户", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    accounts.forEach { a ->
                        FilterChip(selected = accountId == a.id, onClick = { accountId = a.id }, label = { Text(a.name) })
                    }
                }
            }
            Spacer(Modifier.height(12.dp))

            OutlinedTextField(
                value = merchant,
                onValueChange = { merchant = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("商户（可选）") },
                singleLine = true,
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("备注（可选）") },
                singleLine = true,
            )

            error?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (existing != null) {
                    TextButton(onClick = { confirmDelete = true }) {
                        Text("删除", color = MaterialTheme.colorScheme.error)
                    }
                }
                Spacer(Modifier.weight(1f))
                Button(onClick = { save() }) { Text("保存") }
            }
        }
    }

    if (confirmDelete && existing != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("删除这条记录？") },
            text = { Text("删除后将回滚对应的账户余额变动。") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        repo.deleteTxn(existing.id)
                        confirmDelete = false
                        onDismiss()
                    }
                }) { Text("删除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("取消") } },
        )
    }
}
