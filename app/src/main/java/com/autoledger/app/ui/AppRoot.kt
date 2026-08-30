package com.autoledger.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.autoledger.app.data.LedgerRepository
import com.autoledger.app.data.TxnEntity
import com.autoledger.app.ui.accounts.AccountsScreen
import com.autoledger.app.ui.edit.EditTxnSheet
import com.autoledger.app.ui.overview.OverviewScreen
import com.autoledger.app.ui.settings.SettingsScreen
import com.autoledger.app.ui.stats.StatsScreen
import com.autoledger.app.ui.txns.TxnsScreen

/** 编辑页打开目标：新建 或 编辑已有记录 */
sealed interface EditTarget {
    data object New : EditTarget
    data class Existing(val txn: TxnEntity) : EditTarget
}

private data class Tab(val label: String, val icon: ImageVector)

@Composable
fun AppRoot(repo: LedgerRepository) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var editTarget by remember { mutableStateOf<EditTarget?>(null) }

    val tabs = remember {
        listOf(
            Tab("总览", Icons.Filled.Home),
            Tab("明细", Icons.AutoMirrored.Filled.ReceiptLong),
            Tab("账户", Icons.Filled.AccountBalanceWallet),
            Tab("统计", Icons.Filled.PieChart),
            Tab("设置", Icons.Filled.Settings),
        )
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { index, t ->
                    NavigationBarItem(
                        selected = tab == index,
                        onClick = { tab = index },
                        icon = { Icon(t.icon, contentDescription = t.label) },
                        label = { Text(t.label) },
                    )
                }
            }
        },
        floatingActionButton = {
            if (tab == 0 || tab == 1) {
                ExtendedFloatingActionButton(
                    onClick = { editTarget = EditTarget.New },
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text("记一笔") },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                )
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding)) {
            when (tab) {
                0 -> OverviewScreen(repo, onEdit = { editTarget = EditTarget.Existing(it) })
                1 -> TxnsScreen(repo, onEdit = { editTarget = EditTarget.Existing(it) })
                2 -> AccountsScreen(repo)
                3 -> StatsScreen(repo)
                else -> SettingsScreen(repo)
            }
        }
    }

    editTarget?.let { target ->
        EditTxnSheet(repo, target, onDismiss = { editTarget = null })
    }
}
