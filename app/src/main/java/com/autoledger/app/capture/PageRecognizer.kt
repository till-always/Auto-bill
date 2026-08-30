package com.autoledger.app.capture

/**
 * 支付页识别（纯 Kotlin，可单元测试）。
 * 从无障碍服务抓取到的页面文本序列中识别：
 *  - 是否为「支付成功页」或「账单详情页」
 *  - 金额（大字金额行，如 "¥25.00" / "-25.00"）
 *  - 支付方式（付款方式标签 / 卡尾号 / 零钱/余额宝等）
 *  - 商户名（账单页的「商品/商家」行）
 */
object PageRecognizer {

    private val successMarkers = listOf("支付成功", "付款成功", "支付完成", "付款完成", "购买成功")
    private val billMarkers = listOf("账单详情", "交易详情", "账单明细")
    private val billLabels = listOf("商品", "商品说明", "商家", "商户", "对方名称", "收款方", "交易对象")
    private val successLabels = listOf("收款方", "收款方全称", "商户全称", "商家")

    private val amountLine = Regex("^[\\-–—]?[¥￥]\\s*([\\d,]+(?:\\.\\d{1,2})?)元?$")
    private val amountNegative = Regex("^[\\-–—]\\s*([\\d,]+(?:\\.\\d{1,2})?)元?$")
    private val amountAny = Regex("[¥￥]\\s*([\\d,]+(?:\\.\\d{1,2})?)")
    private val bareAmount = Regex("^([\\d,]+\\.\\d{2})$")
    private val numericLike = Regex("^[\\-–—]?[¥￥]?\\s*[\\d,]+(?:\\.\\d{1,2})?元?$")

    private fun isTextCandidate(s: String?): Boolean =
        !s.isNullOrEmpty() && s.length <= 40 &&
            !s.contains("¥") && !s.contains("￥") &&
            !numericLike.matches(s) && !billLabels.contains(s)

    data class Snapshot(
        val amountCents: Long,
        val payMethod: String?,
        val merchant: String?,
        /** 是否为「支付成功页」（真实付款刚发生的强信号，可兜底建账） */
        val isSuccessPage: Boolean,
        /** 是否为「账单详情页」（可能只是用户在翻历史，仅用于回填，不建账） */
        val isBillDetail: Boolean,
    )

    fun recognize(texts: List<String>): Snapshot? {
        if (texts.isEmpty()) return null
        var hitSuccess = false
        var hitBill = false
        for (t in texts) {
            if (hitSuccess && hitBill) break
            if (!hitSuccess && successMarkers.any { t.contains(it) }) hitSuccess = true
            if (!hitBill && billMarkers.any { t.contains(it) }) hitBill = true
        }
        if (!hitSuccess && !hitBill) return null

        val amountCents = extractAmount(texts) ?: return null
        val payMethod = extractPayMethod(texts)
        val merchant = extractMerchant(texts, if (hitBill) billLabels else successLabels)
        return Snapshot(amountCents, payMethod, merchant, hitSuccess, hitBill)
    }

    /** 优先取「整行就是金额」的文本（支付页大字金额），否则取任意 ¥ 金额，最后支持裸小数行 */
    private fun extractAmount(texts: List<String>): Long? {
        for (t in texts) {
            val line = t.trim()
            amountLine.find(line)?.let { return NotificationParser.toCents(it.groupValues[1]) }
            amountNegative.find(line)?.let { return NotificationParser.toCents(it.groupValues[1]) }
        }
        for (t in texts) {
            amountAny.find(t)?.let { return NotificationParser.toCents(it.groupValues[1]) }
        }
        // 支付宝成功页大字金额可能不带 ¥，如单独一行 "25.00"
        for (t in texts) {
            bareAmount.find(t.trim())?.let { return NotificationParser.toCents(it.groupValues[1]) }
        }
        return null
    }

    private val inlinePayMethod = Regex("(?:付款方式|支付方式|支付渠道)[：:]\\s*(.+)$")

    /**
     * 支付方式：优先「付款方式：xxx」标签（行内或相邻节点，原文返回，
     * 由仓库层的归属逻辑解析尾号/银行名/零钱/余额宝），最后整页通用识别兜底。
     */
    private fun extractPayMethod(texts: List<String>): String? {
        val labels = listOf("付款方式", "支付方式", "支付渠道")
        for (i in texts.indices) {
            val t = texts[i].trim()
            if (labels.none { t.contains(it) }) continue
            // 1) 标签与值在同一节点："付款方式：零钱"
            val inline = inlinePayMethod.find(t)?.groupValues?.get(1)?.trim().orEmpty()
            if (inline.isNotEmpty() && !labels.any { inline.startsWith(it) } &&
                inline.length <= 30 && !inline.contains("¥") && !inline.contains("￥")
            ) return inline
            // 2) 值在相邻节点
            for (j in i + 1..minOf(texts.lastIndex, i + 2)) {
                val next = texts[j].trim()
                if (next.isEmpty() || labels.any { next.contains(it) }) continue
                if (next.length <= 20 && isTextCandidate(next)) return next
                NotificationParser.findPayMethod(next)?.let { return it }
                break
            }
        }
        // 3) 整页兜底（尾号/零钱通/零钱/余额宝/余额/银行卡等）
        return NotificationParser.findPayMethod(texts.joinToString(" "))
    }

    /** 账单页/成功页的商户名：标签（商品/商家/收款方...）的相邻文本 */
    private fun extractMerchant(texts: List<String>, labels: List<String>): String? {
        for (i in texts.indices) {
            val t = texts[i].trim()
            if (t in labels) {
                val next = texts.getOrNull(i + 1)?.trim()
                if (isTextCandidate(next)) return next
                val prev = texts.getOrNull(i - 1)?.trim()
                if (isTextCandidate(prev)) return prev
            }
        }
        return null
    }
}
