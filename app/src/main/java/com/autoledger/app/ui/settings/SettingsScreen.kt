package com.autoledger.app.ui.settings

import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.core.app.NotificationManagerCompat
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.autoledger.app.capture.ParsedPayment
import com.autoledger.app.data.CategoryEntity
import com.autoledger.app.data.Direction
import com.autoledger.app.data.LedgerRepository
import com.autoledger.app.data.TxnSource
import com.autoledger.app.data.label
import com.autoledger.app.ui.common.SectionCard
import kotlinx.coroutines.launch
import java.time.YearMonth

private val iconChoices =
    listOf("🍜", "🚌", "🛒", "🧴", "🎮", "💊", "📚", "🏠", "📱", "🎁", "📦", "💰", "🧧", "↩️", "📈", "🪙", "🐱", "✈️", "⚽", "🎬")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(repo: LedgerRepository) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    // 回到前台时刷新权限状态
    var refreshTick by remember { mutableStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notifyOn = remember(refreshTick) {
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
    }
    val a11yOn = remember(refreshTick) {
        Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?.contains(context.packageName + "/") == true
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
    ) {
        Text("设置", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))

        // ---------- 权限 ----------
        Text("自动记账权限", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        PermissionCard(
            title = "① 通知使用权",
            desc = "监听微信/支付宝的收付款通知，自动生成账单。",
            enabled = notifyOn,
            buttonText = if (notifyOn) "已开启" else "去开启",
            onClick = {
                runCatching {
                    context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                }
            },
        )
        Spacer(Modifier.height(8.dp))
        PermissionCard(
            title = "② 无障碍·支付识别",
            desc = "读取支付成功页，自动识别用哪张卡/余额付款，并把账单归到对应账户。",
            enabled = a11yOn,
            buttonText = if (a11yOn) "已开启" else "去开启",
            onClick = {
                runCatching {
                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
            },
        )
        Spacer(Modifier.height(8.dp))
        TutorialCard()
        Spacer(Modifier.height(8.dp))
        DiagnosticsCard(repo)
        Spacer(Modifier.height(16.dp))

        // ---------- 分类管理 ----------
        Text("分类管理", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        CategoryManager(repo)
        Spacer(Modifier.height(16.dp))

        // ---------- 规则管理 ----------
        Text("自动分类规则", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        RuleManager(repo)
        Spacer(Modifier.height(16.dp))

        // ---------- 导出 ----------
        Text("数据", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        SectionCard {
            Column(Modifier.padding(16.dp)) {
                Button(onClick = {
                    scope.launch {
                        runCatching {
                            val file = repo.exportCsv(context)
                            val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/csv"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(send, "分享导出文件"))
                            Toast.makeText(context, "已导出：" + file.name, Toast.LENGTH_LONG).show()
                        }.onFailure {
                            Toast.makeText(context, "导出失败：" + it.message, Toast.LENGTH_LONG).show()
                        }
                    }
                }) { Text("导出全部账单（CSV）") }
                Spacer(Modifier.height(6.dp))
                Text(
                    "账单仅保存在本机，本应用没有申请网络权限，数据不会上传到任何服务器。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(16.dp))

        Text(
            "自动记账 v1.0 · 完全离线 · 通知监听 + 支付页识别双通道自动记账",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(80.dp))
    }
}

@Composable
private fun PermissionCard(title: String, desc: String, enabled: Boolean, buttonText: String, onClick: () -> Unit) {
    SectionCard {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = CircleShape,
                color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.size(12.dp),
            ) {}
            Spacer(Modifier.size(10.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                Text(
                    desc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = onClick) { Text(buttonText) }
        }
    }
}

@Composable
private fun DiagnosticsCard(repo: LedgerRepository) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var expanded by remember { mutableStateOf(false) }

    SectionCard {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "诊断（自动记账没生效时看这里）",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
            )
            Icon(
                if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                contentDescription = null,
            )
        }
        if (expanded) {
            Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
                Text(
                    "第 1 步：点下方按钮插入一条测试账单，到「明细」页确认能看到（验证记账功能本身正常）；\n" +
                        "第 2 步：真实付款一笔，看是否自动出现账单。注意：支付时留在微信/支付宝的「支付成功」页面 2 秒以上，识别更可靠；\n" +
                        "第 3 步：仍不生效时，检查下方电池优化与自启动设置。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        scope.launch {
                            runCatching {
                                val id = repo.recordAutoCapture(
                                    ParsedPayment(
                                        pkg = "com.tencent.mm",
                                        direction = Direction.EXPENSE,
                                        amountCents = 888,
                                        merchant = "测试商户",
                                        payMethodHint = null,
                                        raw = "这是一条测试通知，可在明细中删除",
                                    ),
                                    System.currentTimeMillis(),
                                )
                                Toast.makeText(
                                    context,
                                    if (id != null) "测试账单已插入（¥8.88），请到「明细」查看" else "已存在重复记录，未插入",
                                    Toast.LENGTH_LONG,
                                ).show()
                            }.onFailure {
                                Toast.makeText(context, "插入失败：" + it.message, Toast.LENGTH_LONG).show()
                            }
                        }
                    }) { Text("插入测试账单") }

                    val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
                    val ignoring = pm.isIgnoringBatteryOptimizations(context.packageName)
                    TextButton(onClick = {
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                        }
                    }) {
                        Text(
                            if (ignoring) "电池优化：已豁免" else "电池优化：未豁免，去设置",
                            color = if (ignoring) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TutorialCard() {
    var expanded by remember { mutableStateOf(false) }
    SectionCard {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "让微信/支付宝推送交易通知（重要）",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
            )
            Icon(
                if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                contentDescription = null,
            )
        }
        if (expanded) {
            Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
                Text(
                    "微信：\n" +
                        "1. 系统设置中允许微信「通知」；\n" +
                        "2. 打开微信「服务通知」会话（支付后聊天列表会出现），进入后点右上角，确认未开启免打扰；\n" +
                        "3. 「我 → 服务 → 钱包 → 消息通知」保持接收扣款/收款通知。\n\n" +
                        "支付宝：\n" +
                        "1. 系统设置中允许支付宝「通知」；\n" +
                        "2. 支付宝「我的 → 设置 → 通用 → 系统通知」开启；\n" +
                        "3. 在「消息」中确认未屏蔽资金变动类提醒。\n\n" +
                        "如果开关是灰色的（Android 13+ 侧载应用常见）：\n" +
                        "系统设置 → 应用管理 → 自动记账 → 右上角菜单 → 「允许受限设置」，然后回来重新开启。\n\n" +
                        "后台保活（国产 ROM 很重要）：\n" +
                        "1. 把「自动记账」加入电池优化白名单（见上方「诊断」）；\n" +
                        "2. 在最近任务里下拉/锁定本应用；\n" +
                        "3. 系统设置中允许「自启动」。\n\n" +
                        "注：不同版本入口略有差异。支付时请停留在「支付成功」页 2 秒以上，识别更可靠。\n" +
                        "通知/页面文案改版导致解析失效时，更新 NotificationParser.kt / PageRecognizer.kt 即可。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryManager(repo: LedgerRepository) {
    val categories by repo.observeCategories().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var expanded by remember { mutableStateOf(true) }
    var adding by remember { mutableStateOf(false) }

    SectionCard {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("分类（${categories.size}）", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = { adding = true }) { Text("＋ 添加") }
        }
        if (expanded) {
            categories.groupBy { it.direction }.forEach { (dir, list) ->
                Text(
                    if (dir == Direction.EXPENSE) "支出" else "收入",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                FlowRow(
                    modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    list.forEach { c ->
                        FilterChip(
                            selected = false,
                            onClick = { scope.launch { repo.deleteCategory(c.id) } },
                            label = { Text(c.icon + c.name) },
                        )
                    }
                }
            }
            Text(
                "点击分类可删除（交易会保留并标记为未分类）",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp),
            )
        }
    }

    if (adding) {
        CategoryDialog(repo, categories, onDismiss = { adding = false })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryDialog(repo: LedgerRepository, categories: List<CategoryEntity>, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var direction by remember { mutableStateOf(Direction.EXPENSE) }
    var icon by remember { mutableStateOf(iconChoices.first()) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("添加分类") },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; error = null },
                    label = { Text("分类名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = direction == Direction.EXPENSE, onClick = { direction = Direction.EXPENSE }, label = { Text("支出") })
                    FilterChip(selected = direction == Direction.INCOME, onClick = { direction = Direction.INCOME }, label = { Text("收入") })
                }
                Spacer(Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    iconChoices.forEach { e ->
                        FilterChip(selected = icon == e, onClick = { icon = e }, label = { Text(e) })
                    }
                }
                error?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (name.isBlank()) {
                    error = "请填写名称"
                    return@TextButton
                }
                scope.launch {
                    repo.addCategory(name.trim(), direction, icon)
                    onDismiss()
                }
            }) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun RuleManager(repo: LedgerRepository) {
    val rules by repo.observeRules().collectAsState(initial = emptyList())
    val categories by repo.observeCategories().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var expanded by remember { mutableStateOf(true) }
    var adding by remember { mutableStateOf(false) }

    SectionCard {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("规则（${rules.size}）", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = { adding = true }) { Text("＋ 添加") }
        }
        if (expanded) {
            rules.forEach { r ->
                val cat = categories.firstOrNull { it.id == r.categoryId }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "「${r.keyword}」→ ${cat?.icon.orEmpty()}${cat?.name ?: "已删除分类"}",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { scope.launch { repo.deleteRule(r.id) } }) {
                        Icon(Icons.Filled.Delete, contentDescription = "删除规则", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Text(
                "包含关键词的账单将自动归入对应分类（匹配商户/备注/通知原文）",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp),
            )
        }
    }

    if (adding) {
        RuleDialog(repo, categories, onDismiss = { adding = false })
    }
}

@Composable
private fun RuleDialog(repo: LedgerRepository, categories: List<CategoryEntity>, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var keyword by remember { mutableStateOf("") }
    var categoryId by remember { mutableStateOf<Long?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("添加规则") },
        text = {
            Column {
                OutlinedTextField(
                    value = keyword,
                    onValueChange = { keyword = it; error = null },
                    label = { Text("关键词（如：瑞幸）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { menuOpen = true }) {
                        Text(categoryId?.let { id ->
                            val c = categories.firstOrNull { it.id == id }
                            "分类：${c?.icon.orEmpty()}${c?.name ?: ""}"
                        } ?: "选择分类")
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        categories.forEach { c ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        (if (c.direction == Direction.EXPENSE) "支出 " else "收入 ") +
                                            c.icon + c.name
                                    )
                                },
                                onClick = { categoryId = c.id; menuOpen = false },
                            )
                        }
                    }
                }
                error?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (keyword.isBlank()) {
                    error = "请填写关键词"
                    return@TextButton
                }
                if (categoryId == null) {
                    error = "请选择分类"
                    return@TextButton
                }
                scope.launch {
                    repo.addRule(keyword, categoryId!!)
                    onDismiss()
                }
            }) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}
