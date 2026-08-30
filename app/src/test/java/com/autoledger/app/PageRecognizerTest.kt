package com.autoledger.app

import com.autoledger.app.capture.PageRecognizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PageRecognizerTest {

    @Test
    fun `wechat success page`() {
        val texts = listOf("完成", "支付成功", "¥25.00", "付款方式", "零钱", "查看账单")
        val s = PageRecognizer.recognize(texts)!!
        assertEquals(2500L, s.amountCents)
        assertEquals("零钱", s.payMethod)
        assertNull(s.merchant)
        assertEquals(true, s.isSuccessPage)
        assertEquals(false, s.isBillDetail)
    }

    @Test
    fun `success page without pay method still recognized`() {
        // 关键场景：前台支付时往往无系统通知，成功页即使识别不到付款方式也要产出结果（兜底建账）
        val s = PageRecognizer.recognize(listOf("支付成功", "¥25.00", "收款方", "全家便利店", "完成"))!!
        assertEquals(2500L, s.amountCents)
        assertNull(s.payMethod)
        assertEquals("全家便利店", s.merchant)
    }

    @Test
    fun `wechat success page inline pay method`() {
        val texts = listOf("支付成功", "¥128.00", "付款方式：招商银行储蓄卡(尾号1234)", "完成")
        val s = PageRecognizer.recognize(texts)!!
        assertEquals(12800L, s.amountCents)
        assertEquals("招商银行储蓄卡(尾号1234)", s.payMethod)
    }

    @Test
    fun `alipay bill detail page`() {
        val texts = listOf(
            "账单详情", "交易成功", "商品", "瑞幸咖啡拿铁", "-25.00",
            "付款方式", "余额宝", "交易时间", "2026-08-30 12:00",
        )
        val s = PageRecognizer.recognize(texts)!!
        assertEquals(2500L, s.amountCents)
        assertEquals("余额宝", s.payMethod)
        assertEquals("瑞幸咖啡拿铁", s.merchant)
        assertEquals(false, s.isSuccessPage)
        assertEquals(true, s.isBillDetail)
    }

    @Test
    fun `alipay success page bare amount`() {
        val texts = listOf("支付成功", "39.90", "本次支付获得积分")
        val s = PageRecognizer.recognize(texts)!!
        assertEquals(3990L, s.amountCents)
    }

    @Test
    fun `irrelevant page returns null`() {
        assertNull(PageRecognizer.recognize(listOf("聊天消息", "你好", "明天见")))
        assertNull(PageRecognizer.recognize(emptyList()))
    }

    @Test
    fun `success page without amount returns null`() {
        assertNull(PageRecognizer.recognize(listOf("支付成功", "完成")))
    }
}
