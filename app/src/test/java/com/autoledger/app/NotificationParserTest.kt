package com.autoledger.app

import com.autoledger.app.capture.NotificationParser
import com.autoledger.app.data.Direction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NotificationParserTest {

    private val wechat = NotificationParser.PKG_WECHAT
    private val alipay = NotificationParser.PKG_ALIPAY

    // ---------- 微信支出 ----------
    @Test
    fun `wechat expense with merchant brackets`() {
        val p = NotificationParser.parse(wechat, "微信支付", "你向【瑞幸咖啡】付款¥25.00")
        assertEquals(Direction.EXPENSE, p!!.direction)
        assertEquals(2500L, p.amountCents)
        assertEquals("瑞幸咖啡", p.merchant)
    }

    @Test
    fun `wechat voucher with pay method`() {
        val p = NotificationParser.parse(
            wechat, "微信支付",
            "微信支付凭证\n付款时间：2026年8月30日 12:00\n付款金额：¥25.00\n付款方式：零钱",
        )
        assertEquals(Direction.EXPENSE, p!!.direction)
        assertEquals(2500L, p.amountCents)
        assertEquals("零钱", p.payMethodHint)
    }

    @Test
    fun `wechat expense with bank card last4`() {
        val p = NotificationParser.parse(
            wechat, "微信支付",
            "你使用招商银行储蓄卡(尾号1234)向全家便利店付款¥12.50",
        )
        assertEquals(Direction.EXPENSE, p!!.direction)
        assertEquals(1250L, p.amountCents)
        assertEquals("全家便利店", p.merchant)
        assertEquals("银行卡尾号1234", p.payMethodHint)
    }

    // ---------- 微信收入 ----------
    @Test
    fun `wechat income shoukuan`() {
        val p = NotificationParser.parse(wechat, "微信支付", "微信支付收款100.00元")
        assertEquals(Direction.INCOME, p!!.direction)
        assertEquals(10000L, p.amountCents)
    }

    @Test
    fun `wechat transfer income with sender`() {
        val p = NotificationParser.parse(wechat, "微信支付", "张三向你转账¥88.00")
        assertEquals(Direction.INCOME, p!!.direction)
        assertEquals(8800L, p.amountCents)
        assertEquals("张三", p.merchant)
    }

    @Test
    fun `wechat refund income`() {
        val p = NotificationParser.parse(wechat, "微信支付", "你有一笔退款：¥39.90已原路退回")
        assertEquals(Direction.INCOME, p!!.direction)
        assertEquals(3990L, p.amountCents)
    }

    // ---------- 支付宝 ----------
    @Test
    fun `alipay expense yuebao`() {
        val p = NotificationParser.parse(alipay, "支付宝通知", "你使用余额宝支付了25.00元")
        assertEquals(Direction.EXPENSE, p!!.direction)
        assertEquals(2500L, p.amountCents)
        assertEquals("余额宝", p.payMethodHint)
    }

    @Test
    fun `alipay expense suffix pattern`() {
        val p = NotificationParser.parse(alipay, "支付宝通知", "你有一笔25.00元的支出")
        assertEquals(Direction.EXPENSE, p!!.direction)
        assertEquals(2500L, p.amountCents)
    }

    @Test
    fun `alipay expense success prefix`() {
        val p = NotificationParser.parse(alipay, "支付宝通知", "支付成功¥39.90")
        assertEquals(Direction.EXPENSE, p!!.direction)
        assertEquals(3990L, p.amountCents)
    }

    @Test
    fun `alipay income shoukuan daozhang`() {
        val p = NotificationParser.parse(alipay, "支付宝通知", "收款到账100.00元")
        assertEquals(Direction.INCOME, p!!.direction)
        assertEquals(10000L, p.amountCents)
    }

    @Test
    fun `alipay yuebao profit`() {
        val p = NotificationParser.parse(alipay, "支付宝通知", "余额宝收益已发放，收益金额2.56元")
        assertEquals(Direction.INCOME, p!!.direction)
        assertEquals(256L, p.amountCents)
    }

    // ---------- 忽略与防误报 ----------
    @Test
    fun `withdrawal is ignored`() {
        assertNull(NotificationParser.parse(wechat, "微信支付", "你的零钱已提现到银行卡，金额100.00元"))
        assertNull(NotificationParser.parse(alipay, "支付宝通知", "你已成功转入余额宝100.00元"))
    }

    @Test
    fun `wechat chat message is ignored`() {
        assertNull(NotificationParser.parse(wechat, "张三", "今天付款25元请查收"))
    }

    @Test
    fun `alipay non-system title ignored`() {
        assertNull(NotificationParser.parse(alipay, "淘宝", "订单已发货，退款25.00元"))
    }

    @Test
    fun `irrelevant package ignored`() {
        assertNull(NotificationParser.parse("com.example.app", "微信支付", "付款¥25.00"))
    }

    @Test
    fun `chat-like text without amount ignored`() {
        assertNull(NotificationParser.parse(wechat, "微信支付", "你的账单已出，点击查看"))
    }

    // ---------- 支付方式提取 ----------
    @Test
    fun `pay method label`() {
        assertEquals("余额", NotificationParser.findPayMethod("付款方式：余额"))
        assertEquals("零钱", NotificationParser.findPayMethod("支付方式:零钱"))
    }

    @Test
    fun `pay method last4 preferred`() {
        assertEquals("银行卡尾号8888", NotificationParser.findPayMethod("使用工商银行(尾号8888)支付"))
    }

    // ---------- 金额转换 ----------
    @Test
    fun `toCents`() {
        assertEquals(123456L, NotificationParser.toCents("1,234.56"))
        assertEquals(2500L, NotificationParser.toCents("25"))
        assertEquals(50L, NotificationParser.toCents("0.5"))
        assertEquals(1L, NotificationParser.toCents("0.01"))
        assertNull(NotificationParser.toCents("abc"))
        assertNull(NotificationParser.toCents(""))
        assertNull(NotificationParser.toCents("12.345"))
    }
}
