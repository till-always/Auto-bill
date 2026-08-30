package com.autoledger.app.capture

import com.autoledger.app.data.Direction

/**
 * 解析结果：一笔收/支事件。
 */
data class ParsedPayment(
    val pkg: String,
    val direction: Direction,
    val amountCents: Long,
    /** 商户名（若通知文本中带出） */
    val merchant: String? = null,
    /** 支付方式线索：零钱/零钱通/余额宝/余额/银行卡尾号XXXX/银行名 */
    val payMethodHint: String? = null,
    val raw: String,
)

/**
 * 微信/支付宝交易通知解析（纯 Kotlin，可单元测试）。
 *
 * 设计原则：
 *  - 只处理微信「微信支付/微信红包/微信收款助手」、支付宝「支付宝」标题的通知，
 *    避免把普通聊天消息里的金额误当交易；
 *  - 提现/转入余额宝/转入零钱通属于自己账户间互转，直接忽略（请在 App 内手动记「转账」）；
 *  - 正则集中在本文件，微信/支付宝改版后只需更新此处。
 */
object NotificationParser {

    const val PKG_WECHAT = "com.tencent.mm"
    const val PKG_ALIPAY = "com.eg.android.AlipayGphone"

    private const val AMT = "([\\d,]+(?:\\.\\d{1,2})?)"

    private class P(val regex: Regex, val direction: Direction, val merchantGroup: Int = 0) {
        /** 金额分组：无商户组时为 1；有商户组时金额在其后 */
        val amountGroup: Int get() = if (merchantGroup == 0) 1 else merchantGroup + 1
    }

    // ---------- 微信 ----------
    private val wechatPatterns = listOf(
        // 支出：你向【XX】付款¥25.00 / 向「XX」付款25.00元 / 向XX付款¥25.00
        P(Regex("向【(.{1,30}?)】付款[¥￥]?${AMT}元?"), Direction.EXPENSE, merchantGroup = 1),
        P(Regex("向「(.{1,30}?)」付款[¥￥]?${AMT}元?"), Direction.EXPENSE, merchantGroup = 1),
        P(Regex("向(.{1,30}?)付款[¥￥]?${AMT}元?"), Direction.EXPENSE, merchantGroup = 1),
        P(Regex("已向(.{1,30}?)支付[¥￥]?${AMT}元?"), Direction.EXPENSE, merchantGroup = 1),
        P(Regex("付款金额[：:]?\\s*[¥￥]?${AMT}"), Direction.EXPENSE),
        P(Regex("已支付[¥￥]?${AMT}"), Direction.EXPENSE),
        P(Regex("已付款[¥￥]?${AMT}"), Direction.EXPENSE),
        // 收入：转账/收款/退款/红包
        P(Regex("(.{1,20}?)向你转账[¥￥]?${AMT}元?"), Direction.INCOME, merchantGroup = 1),
        P(Regex("收到一笔[¥￥]?${AMT}元?的?转账"), Direction.INCOME),
        P(Regex("收款[¥￥]?${AMT}元"), Direction.INCOME),
        P(Regex("到账[¥￥]?${AMT}元"), Direction.INCOME),
        P(Regex("入账[¥￥]?${AMT}元"), Direction.INCOME),
        P(Regex("到账金额[：:]?\\s*[¥￥]?${AMT}"), Direction.INCOME),
        P(Regex("退款[：:]?\\s*[¥￥]?${AMT}"), Direction.INCOME),
        P(Regex("已退款[¥￥]?${AMT}"), Direction.INCOME),
    )

    // ---------- 支付宝 ----------
    private val alipayPatterns = listOf(
        // 支出
        P(Regex("向(.{1,30}?)付款[¥￥]?${AMT}元?"), Direction.EXPENSE, merchantGroup = 1),
        P(Regex("在(.{1,30}?)成功支付[¥￥]?${AMT}元?"), Direction.EXPENSE, merchantGroup = 1),
        P(Regex("使用.{1,15}?支付了[¥￥]?${AMT}元?"), Direction.EXPENSE),
        P(Regex("支出[¥￥]?${AMT}元?"), Direction.EXPENSE),
        P(Regex("${AMT}元的?支出"), Direction.EXPENSE),
        P(Regex("付款金额[：:]?\\s*[¥￥]?${AMT}"), Direction.EXPENSE),
        P(Regex("支付成功[，,]?\\s*[¥￥]?${AMT}"), Direction.EXPENSE),
        P(Regex("消费[¥￥]?${AMT}元?"), Direction.EXPENSE),
        P(Regex("支付了[¥￥]?${AMT}元?"), Direction.EXPENSE),
        // 收入
        P(Regex("收款[¥￥]?${AMT}元?"), Direction.INCOME),
        P(Regex("到账[¥￥]?${AMT}元?"), Direction.INCOME),
        P(Regex("入账[¥￥]?${AMT}元?"), Direction.INCOME),
        P(Regex("收到一笔[¥￥]?${AMT}元?"), Direction.INCOME),
        P(Regex("收入[¥￥]?${AMT}元?"), Direction.INCOME),
        P(Regex("收益.{0,8}?[¥￥]?${AMT}元?"), Direction.INCOME),
        P(Regex("退款[：:]?\\s*[¥￥]?${AMT}"), Direction.INCOME),
        P(Regex("已退款[¥￥]?${AMT}"), Direction.INCOME),
    )

    /** 通知里属于自己账户互转（非收支）的关键词，忽略并提示手动记转账 */
    private val transferMarkers = listOf("提现", "转入余额宝", "转入零钱通", "零钱提现")

    fun parse(pkg: String, title: String, text: String): ParsedPayment? {
        if (pkg != PKG_WECHAT && pkg != PKG_ALIPAY) return null
        val raw = text.replace('\n', ' ').trim()
        if (raw.isEmpty() || raw.length > 500) return null
        // 自己账户互转，不记收支
        if (transferMarkers.any { raw.contains(it) }) return null

        val t = when (pkg) {
            PKG_WECHAT -> if (title.contains("微信") || raw.contains("微信支付")) raw else return null
            else -> if (title.contains("支付宝") || title.contains("Alipay", ignoreCase = true)) raw else return null
        }

        val payMethod = findPayMethod(t)
        val patterns = if (pkg == PKG_WECHAT) wechatPatterns else alipayPatterns
        for (p in patterns) {
            val m = p.regex.find(t) ?: continue
            val amount = toCents(m.groupValues[p.amountGroup]) ?: continue
            val merchant = if (p.merchantGroup > 0) {
                m.groupValues.getOrNull(p.merchantGroup)?.trim()?.takeIf { it.isNotBlank() }
            } else null
            return ParsedPayment(pkg, p.direction, amount, merchant, payMethod, raw)
        }
        return null
    }

    private val payMethodLabel = Regex("(?:付款方式|支付方式|支付渠道)[：:]\\s*(\\S{1,20})")
    private val last4 = Regex("尾号(\\d{4})")
    private val useToPay = Regex("使用(.{1,20}?)(?:向|付款|支付)")
    private val plainMethods = listOf("零钱通", "零钱", "余额宝", "余额", "储蓄卡", "信用卡", "银行卡")

    /**
     * 从文本中提取支付方式线索。优先级：
     * 标签「付款方式：xxx」> 卡尾号 > 「使用xx支付」> 常见词。
     */
    fun findPayMethod(text: String): String? {
        payMethodLabel.find(text)?.let { return it.groupValues[1].trim() }
        last4.find(text)?.let { return "银行卡尾号${it.groupValues[1]}" }
        useToPay.find(text)?.let { return it.groupValues[1].trim() }
        return plainMethods.firstOrNull { text.contains(it) }
    }

    /** "1,234.56" -> 123456 分；非法返回 null */
    fun toCents(s: String): Long? {
        val clean = s.replace(",", "")
        if (clean.isEmpty()) return null
        val dot = clean.indexOf('.')
        if (clean.count { it == '.' } > 1) return null
        val intPart = if (dot >= 0) clean.substring(0, dot) else clean
        val frac = if (dot >= 0) clean.substring(dot + 1) else ""
        if (intPart.isEmpty() || intPart.length > 9 || !intPart.all { it.isDigit() }) return null
        if (frac.isNotEmpty() && (frac.length > 2 || !frac.all { it.isDigit() })) return null
        val fen = (frac + "00").take(2)
        return intPart.toLong() * 100 + fen.toLong()
    }
}
