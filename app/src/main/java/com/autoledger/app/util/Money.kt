package com.autoledger.app.util

import java.util.Locale

/**
 * 金额工具：内部一律以「分」(Long) 存储，避免浮点误差。
 */
object Money {

    /** 12345 -> "123.45"；-12345 -> "-123.45" */
    fun fmt(cents: Long): String {
        val sign = if (cents < 0) "-" else ""
        val abs = kotlin.math.abs(cents)
        return String.format(Locale.US, "%s%,d.%02d", sign, abs / 100, abs % 100)
    }

    /** 带 ¥ 前缀 */
    fun yuan(cents: Long): String = "¥" + fmt(cents)

    /** 收入带 +，其余带 - */
    fun signed(cents: Long): String = if (cents >= 0) "+" + fmt(cents) else fmt(cents)

    /** 用户输入 -> 分；支持 "25" / "25.5" / "1,234.56"；非法返回 null */
    fun parseToCents(input: String): Long? {
        val s = input.trim().replace(",", "").replace("¥", "").replace("￥", "").replace("元", "")
        if (s.isEmpty()) return null
        if (s.count { it == '.' } > 1) return null
        val dot = s.indexOf('.')
        val intPart = if (dot >= 0) s.substring(0, dot) else s
        val frac = if (dot >= 0) s.substring(dot + 1) else ""
        if (intPart.isEmpty() || intPart.length > 9 || !intPart.all { it.isDigit() }) return null
        if (frac.isNotEmpty() && (frac.length > 2 || !frac.all { it.isDigit() })) return null
        val fen = (frac + "00").take(2)
        return intPart.toLong() * 100 + fen.toLong()
    }
}
