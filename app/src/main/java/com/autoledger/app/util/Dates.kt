package com.autoledger.app.util

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.Locale

/**
 * 日期工具。仅使用 Java 8 的 java.time API（Android 8.0 原生支持，无需脱糖）。
 */
object Dates {

    private val zone: ZoneId get() = ZoneId.systemDefault()
    private val weekdays = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

    fun monthRange(ym: YearMonth): LongRange {
        val start = ym.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val end = ym.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1
        return start..end
    }

    fun monthLabel(ym: YearMonth): String = "${ym.year}年${ym.monthValue}月"

    fun shortMonthLabel(ym: YearMonth): String = "${ym.monthValue}月"

    fun localDate(ts: Long): LocalDate = Instant.ofEpochMilli(ts).atZone(zone).toLocalDate()

    fun dayLabel(ts: Long): String {
        val d = localDate(ts)
        return "${d.monthValue}月${d.dayOfMonth}日"
    }

    fun weekdayLabel(ts: Long): String {
        val v = localDate(ts).dayOfWeek.value
        return weekdays[v - 1]
    }

    fun timeLabel(ts: Long): String {
        val t = Instant.ofEpochMilli(ts).atZone(zone).toLocalTime()
        return String.format(Locale.US, "%02d:%02d", t.hour, t.minute)
    }

    fun dateTimeLabel(ts: Long): String = "${dayLabel(ts)} ${timeLabel(ts)}"
}
