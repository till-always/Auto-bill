package com.autoledger.app.data

import android.content.Context
import android.util.Log
import androidx.room.withTransaction
import com.autoledger.app.capture.NotificationParser
import com.autoledger.app.capture.ParsedPayment
import com.autoledger.app.capture.TxnMatcher
import com.autoledger.app.rules.Categorizer
import com.autoledger.app.rules.RuleWithCategory
import kotlinx.coroutines.flow.Flow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 记账仓库：余额引擎 + 自动捕获落库 + 无障碍回填 + 预置数据 + CSV 导出。
 *
 * 余额规则：
 *  支出 -> 账户减；收入 -> 账户加；转账 -> 转出减、转入加（不计入收支统计）。
 *  修改/删除交易时先回滚旧影响再应用新影响；账户余额可随时手动修改对齐。
 */
class LedgerRepository(private val db: AppDatabase) {

    companion object {
        private const val TAG = "AutoLedger"
    }

    private val accountDao = db.accountDao()
    private val categoryDao = db.categoryDao()
    private val txnDao = db.txnDao()
    private val ruleDao = db.ruleDao()
    private val ruleQueryDao = db.ruleQueryDao()

    // ---------- 观察流 ----------
    fun observeAccounts(): Flow<List<AccountEntity>> = accountDao.observeAll()
    fun observeCategories(): Flow<List<CategoryEntity>> = categoryDao.observeAll()
    fun observeRules(): Flow<List<RuleEntity>> = ruleDao.observeAll()
    fun observeRecentTxns(limit: Int = 10): Flow<List<TxnEntity>> = txnDao.observeRecent(limit)
    fun observeTxnsBetween(from: Long, to: Long): Flow<List<TxnEntity>> = txnDao.observeBetween(from, to)

    // ---------- 余额引擎 ----------
    /** 一笔交易对各账户余额的影响 */
    private fun effectsOf(t: TxnEntity): List<Pair<Long, Long>> = when (t.type) {
        TxnType.EXPENSE -> listOf(t.accountId to -t.amountCents)
        TxnType.INCOME -> listOf(t.accountId to +t.amountCents)
        TxnType.TRANSFER -> {
            val to = t.toAccountId
            if (to == null || to == t.accountId || t.accountId == 0L) emptyList()
            else listOf(t.accountId to -t.amountCents, to to +t.amountCents)
        }
    }

    suspend fun addTxn(txn: TxnEntity): Long = db.withTransaction {
        val id = txnDao.insert(txn)
        effectsOf(txn).forEach { (acc, delta) -> accountDao.addBalance(acc, delta) }
        id
    }

    suspend fun updateTxn(txn: TxnEntity): Unit = db.withTransaction {
        val old = txnDao.byId(txn.id) ?: return@withTransaction
        effectsOf(old).forEach { (acc, delta) -> accountDao.addBalance(acc, -delta) }
        effectsOf(txn).forEach { (acc, delta) -> accountDao.addBalance(acc, delta) }
        txnDao.update(txn)
    }

    suspend fun deleteTxn(id: Long): Unit = db.withTransaction {
        val old = txnDao.byId(id) ?: return@withTransaction
        effectsOf(old).forEach { (acc, delta) -> accountDao.addBalance(acc, -delta) }
        txnDao.deleteById(id)
    }

    // ---------- 账户 ----------
    suspend fun addAccount(name: String, type: AccountType, last4: String?, balanceCents: Long): Long =
        accountDao.insert(AccountEntity(name = name, type = type, last4 = last4, balanceCents = balanceCents))

    suspend fun updateAccount(account: AccountEntity) = accountDao.update(account)

    /** 有交易记录的账户不允许删除；返回是否删除成功 */
    suspend fun deleteAccount(id: Long): Boolean {
        if (txnDao.countForAccount(id) > 0) return false
        val account = accountDao.byId(id) ?: return false
        accountDao.delete(account)
        return true
    }

    /** 手动对齐余额 */
    suspend fun adjustBalance(accountId: Long, newBalanceCents: Long) =
        accountDao.setBalance(accountId, newBalanceCents)

    // ---------- 分类与规则 ----------
    suspend fun addCategory(name: String, direction: Direction, icon: String): Long {
        val order = categoryDao.allOnce().count { it.direction == direction }
        return categoryDao.insert(CategoryEntity(name = name, direction = direction, icon = icon, sortOrder = order))
    }

    suspend fun deleteCategory(id: Long): Unit = db.withTransaction {
        ruleDao.deleteForCategory(id)
        categoryDao.clearCategoryRefs(id)
        val c = categoryDao.allOnce().firstOrNull { it.id == id } ?: return@withTransaction
        categoryDao.delete(c)
    }

    suspend fun addRule(keyword: String, categoryId: Long) {
        ruleDao.insert(RuleEntity(keyword = keyword.trim(), categoryId = categoryId))
    }

    suspend fun deleteRule(id: Long) = ruleDao.deleteById(id)

    // ---------- 自动捕获：通知 ----------
    /**
     * 收到解析成功的支付通知 -> 落库。
     * 去重窗口 ±90 秒内同来源同金额的自动记录视为重复。
     * 返回新记录 id；重复时返回 null。
     */
    suspend fun recordAutoCapture(parsed: ParsedPayment, ts: Long): Long? = db.withTransaction {
        val dup = txnDao.countAutoLike(parsed.pkg, parsed.amountCents, ts - 90_000, ts + 90_000)
        if (dup > 0) {
            Log.i(TAG, "通知去重跳过: ${parsed.pkg} 金额=${parsed.amountCents}")
            return@withTransaction null
        }

        val account = resolveAccount(parsed.pkg, parsed.payMethodHint)
        val rules = ruleQueryDao.allWithDirection()
        val text = listOfNotNull(parsed.merchant, parsed.raw).joinToString(" ")
        val categoryId = Categorizer.pick(text, parsed.direction, rules)

        val txn = TxnEntity(
            type = parsed.direction.toTxnType(),
            amountCents = parsed.amountCents,
            accountId = account.id,
            categoryId = categoryId,
            ts = ts,
            source = TxnSource.NOTIFY,
            sourcePackage = parsed.pkg,
            merchant = parsed.merchant,
        )
        val id = txnDao.insert(txn)
        accountDao.addBalance(account.id, if (parsed.direction == Direction.EXPENSE) -parsed.amountCents else parsed.amountCents)
        Log.i(TAG, "通知记账: ${account.name} ${parsed.direction} ${parsed.amountCents}分 商户=${parsed.merchant} 原文=${parsed.raw.take(60)}")
        id
    }

    // ---------- 自动捕获：支付页识别回填 ----------
    /**
     * 无障碍服务识别到「支付成功页/账单页」：
     *  1) 窗口内能匹配到通知记录 -> 回填真实账户/商户并重新分类；
     *  2) 匹配不到 -> 支付成功页兜底直接建账（微信/支付宝在前台时往往不发系统通知，
     *     无障碍是主通道；识别不到付款方式则先记到渠道默认账户，用户可后补）。
     *  「账单详情页」仅用于回填匹配，不兜底建账（避免用户翻历史账单时误记）。
     * 返回是否产生了变更。
     */
    suspend fun enrichFromPage(
        pkg: String,
        amountCents: Long,
        payMethod: String?,
        merchant: String?,
        pageTs: Long,
        isSuccessPage: Boolean = true,
    ): Boolean = db.withTransaction {
        val now = System.currentTimeMillis()
        val candidates = txnDao.unenrichedExpenses(
            pkg, amountCents, now - TxnMatcher.MATCH_WINDOW_MS, now + TxnMatcher.FUTURE_TOLERANCE_MS,
        )
        val target = TxnMatcher.match(candidates, pkg, amountCents, now)
        val rules = ruleQueryDao.allWithDirection()

        if (target != null) {
            val newAccount = payMethod?.let { resolveAccountOrNull(pkg, it) } ?: accountDao.byId(target.accountId)
            if (newAccount == null) return@withTransaction false
            if (newAccount.id != target.accountId) {
                accountDao.addBalance(target.accountId, +target.amountCents)
                accountDao.addBalance(newAccount.id, -target.amountCents)
            }
            val text = listOfNotNull(merchant, target.merchant, target.note).joinToString(" ")
            val categoryId = Categorizer.pick(text, Direction.EXPENSE, rules) ?: target.categoryId
            txnDao.update(
                target.copy(
                    accountId = newAccount.id,
                    merchant = merchant ?: target.merchant,
                    categoryId = categoryId,
                    enriched = true,
                )
            )
            Log.i(TAG, "页面回填账单 #${target.id}: ${newAccount.name} 金额=$amountCents 商户=$merchant 方式=$payMethod")
            true
        } else if (isSuccessPage && amountCents > 0) {
            // 通知缺失时的兜底建账（与通知共用去重窗口，不会重复）
            if (txnDao.countAutoLike(pkg, amountCents, now - 90_000, now + 90_000) > 0) {
                Log.i(TAG, "成功页兜底跳过：去重窗口内已有同源同额记录")
                return@withTransaction false
            }
            val account = payMethod?.let { resolveAccountOrNull(pkg, it) } ?: defaultChannelAccount(pkg)
            val categoryId = Categorizer.pick(merchant, Direction.EXPENSE, rules)
            txnDao.insert(
                TxnEntity(
                    type = TxnType.EXPENSE,
                    amountCents = amountCents,
                    accountId = account.id,
                    categoryId = categoryId,
                    ts = now,
                    source = TxnSource.A11Y,
                    sourcePackage = pkg,
                    merchant = merchant,
                    enriched = true,
                )
            )
            accountDao.addBalance(account.id, -amountCents)
            Log.i(TAG, "成功页兜底建账: ${account.name} 金额=$amountCents 商户=$merchant 方式=$payMethod")
            true
        } else {
            Log.i(TAG, "页面未产生记录: 成功页=$isSuccessPage 金额=$amountCents 方式=$payMethod")
            false
        }
    }

    // ---------- 支付方式 -> 账户 ----------
    private val bankPairs = listOf(
        "工商银行" to "工商", "建设银行" to "建行", "农业银行" to "农行", "中国银行" to "中行",
        "交通银行" to "交行", "招商银行" to "招行", "邮储银行" to "邮储", "中信银行" to "中信",
        "浦发银行" to "浦发", "民生银行" to "民生", "兴业银行" to "兴业", "光大银行" to "光大",
        "平安银行" to "平安", "华夏银行" to "华夏", "广发银行" to "广发",
    )
    private val last4Regex = Regex("尾号\\s*(\\d{4})")

    /** 根据支付方式线索找到对应账户；找不到精确匹配则回退到渠道默认账户 */
    private suspend fun resolveAccount(pkg: String, payMethod: String?): AccountEntity =
        resolveAccountOrNull(pkg, payMethod) ?: defaultChannelAccount(pkg)

    private suspend fun resolveAccountOrNull(pkg: String, payMethod: String?): AccountEntity? {
        if (payMethod.isNullOrBlank()) return null
        val accounts = accountDao.allOnce()

        // 1) 银行卡尾号
        val l4 = last4Regex.find(payMethod)?.groupValues?.get(1)
        if (l4 != null) {
            accountDao.byLast4(l4)?.let { return it }
            accounts.firstOrNull { it.type == AccountType.BANK }?.let { return it }
        }
        // 2) 余额宝 / 零钱通 / 零钱 / 余额
        when {
            payMethod.contains("余额宝") -> accounts.firstOrNull { it.name.contains("余额宝") }?.let { return it }
            payMethod.contains("零钱通") -> accounts.firstOrNull { it.name.contains("零钱通") }?.let { return it }
            payMethod.contains("零钱") -> accounts.firstOrNull { it.type == AccountType.WECHAT }?.let { return it }
            payMethod.contains("余额") -> accounts.firstOrNull { it.type == AccountType.ALIPAY }?.let { return it }
        }
        // 3) 银行名
        for ((full, short) in bankPairs) {
            if (payMethod.contains(full) || payMethod.contains(short)) {
                accounts.firstOrNull { it.type == AccountType.BANK && (it.name.contains(full) || it.name.contains(short)) }
                    ?.let { return it }
                accounts.firstOrNull { it.type == AccountType.BANK }?.let { return it }
            }
        }
        return null
    }

    /** 渠道默认账户；不存在则自动创建 */
    private suspend fun defaultChannelAccount(pkg: String): AccountEntity {
        val type = if (pkg == NotificationParser.PKG_ALIPAY) AccountType.ALIPAY else AccountType.WECHAT
        return accountDao.firstByType(type)
            ?: run {
                val name = if (pkg == NotificationParser.PKG_ALIPAY) "支付宝余额" else "微信零钱"
                accountDao.insert(AccountEntity(name = name, type = type, balanceCents = 0))
                accountDao.firstByType(type)!!
            }
    }

    // ---------- 预置数据 ----------
    suspend fun ensureSeeded() {
        if (categoryDao.count() > 0) return
        val expense = listOf(
            "餐饮" to "🍜", "交通" to "🚌", "购物" to "🛒", "日用" to "🧴", "娱乐" to "🎮",
            "医疗" to "💊", "教育" to "📚", "居住" to "🏠", "通讯" to "📱", "人情" to "🎁", "其他" to "📦",
        )
        val income = listOf(
            "工资" to "💰", "红包" to "🧧", "退款" to "↩️", "理财" to "📈", "其他" to "🪙",
        )
        val expenseIds = LinkedHashMap<String, Long>()
        expense.forEachIndexed { i, (name, icon) ->
            expenseIds[name] = categoryDao.insert(CategoryEntity(name = name, direction = Direction.EXPENSE, icon = icon, sortOrder = i))
        }
        val incomeIds = LinkedHashMap<String, Long>()
        income.forEachIndexed { i, (name, icon) ->
            incomeIds[name] = categoryDao.insert(CategoryEntity(name = name, direction = Direction.INCOME, icon = icon, sortOrder = i))
        }

        val rulesTo = listOf(
            "美团" to "餐饮", "饿了么" to "餐饮", "肯德基" to "餐饮", "麦当劳" to "餐饮", "星巴克" to "餐饮",
            "瑞幸" to "餐饮", "喜茶" to "餐饮", "蜜雪" to "餐饮", "外卖" to "餐饮", "餐厅" to "餐饮", "奶茶" to "餐饮",
            "滴滴" to "交通", "高德" to "交通", "出租" to "交通", "地铁" to "交通", "公交" to "交通",
            "加油" to "交通", "停车" to "交通", "铁路" to "交通", "机票" to "交通",
            "淘宝" to "购物", "天猫" to "购物", "京东" to "购物", "拼多多" to "购物", "唯品会" to "购物", "抖音商城" to "购物",
            "超市" to "日用", "便利店" to "日用",
            "电影" to "娱乐", "影院" to "娱乐", "游戏" to "娱乐", "视频会员" to "娱乐", "音乐" to "娱乐",
            "医院" to "医疗", "药店" to "医疗", "药房" to "医疗", "挂号" to "医疗",
            "学费" to "教育", "培训" to "教育", "图书" to "教育", "课程" to "教育",
            "房租" to "居住", "物业" to "居住", "水费" to "居住", "电费" to "居住", "燃气" to "居住", "宽带" to "居住",
            "话费" to "通讯", "中国移动" to "通讯", "中国联通" to "通讯", "中国电信" to "通讯",
        )
        rulesTo.forEach { (kw, cat) -> expenseIds[cat]?.let { ruleDao.insert(RuleEntity(keyword = kw, categoryId = it)) } }

        val incomeRules = listOf(
            "工资" to "工资", "奖金" to "工资", "退款" to "退款", "退货" to "退款",
            "红包" to "红包", "收益" to "理财", "利息" to "理财", "分红" to "理财",
        )
        incomeRules.forEach { (kw, cat) -> incomeIds[cat]?.let { ruleDao.insert(RuleEntity(keyword = kw, categoryId = it)) } }

        if (accountDao.count() == 0) {
            accountDao.insert(AccountEntity(name = "微信零钱", type = AccountType.WECHAT, balanceCents = 0, sortOrder = 0))
            accountDao.insert(AccountEntity(name = "支付宝余额", type = AccountType.ALIPAY, balanceCents = 0, sortOrder = 1))
        }
    }

    // ---------- 导出 ----------
    suspend fun exportCsv(context: Context): File {
        val txns = txnDao.allOnce()
        val accounts = accountDao.allOnce().associateBy { it.id }
        val categories = categoryDao.allOnce().associateBy { it.id }

        val sb = StringBuilder("\uFEFF")
        sb.append("时间,类型,金额,账户,转入账户,分类,商户,备注,来源\n")
        val df = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        for (t in txns) {
            val type = when (t.type) {
                TxnType.EXPENSE -> "支出"
                TxnType.INCOME -> "收入"
                TxnType.TRANSFER -> "转账"
            }
            val account = accounts[t.accountId]?.name ?: ""
            val toAccount = t.toAccountId?.let { accounts[it]?.name } ?: ""
            val category = t.categoryId?.let { categories[it]?.name } ?: ""
            val src = when (t.source) {
                TxnSource.NOTIFY -> "自动(通知)"
                TxnSource.A11Y -> "自动(识别)"
                TxnSource.MANUAL -> "手动"
            }
            sb.append(df.format(Date(t.ts))).append(',')
                .append(type).append(',')
                .append(String.format(Locale.US, "%.2f", t.amountCents / 100.0)).append(',')
                .append(csv(account)).append(',')
                .append(csv(toAccount)).append(',')
                .append(csv(category)).append(',')
                .append(csv(t.merchant ?: "")).append(',')
                .append(csv(t.note ?: "")).append(',')
                .append(src).append('\n')
        }
        val dir = File(context.getExternalFilesDir(null) ?: context.filesDir, "export").apply { mkdirs() }
        val name = "自动记账导出_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".csv"
        return File(dir, name).apply { writeText(sb.toString(), Charsets.UTF_8) }
    }

    private fun csv(v: String): String = if (v.contains(',') || v.contains('"') || v.contains('\n')) {
        "\"" + v.replace("\"", "\"\"") + "\""
    } else v
}
