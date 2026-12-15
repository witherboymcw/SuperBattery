package com.witherboymcw.superbattery.screens.standby

import android.content.Context
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.style.ForegroundColorSpan
import com.witherboymcw.superbattery.R
import com.witherboymcw.superbattery.core.LocaleManager
import com.witherboymcw.superbattery.core.MetricColors
import com.witherboymcw.superbattery.core.VietnameseLunarCalendar
import java.text.DateFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

internal object CalendarFormatter {
    data class Labels(val weekday: String, val solar: CharSequence, val lunar: String)

    fun format(context: Context, cal: Calendar): Labels {
        val appLocale = LocaleManager.getAppLocale(context)
        val dayOfMonth = cal[Calendar.DAY_OF_MONTH]
        val month = cal[Calendar.MONTH] + 1
        val year = cal[Calendar.YEAR]
        val lang = appLocale.language
        val locale = if (lang == "art") Locale.ENGLISH else appLocale
        val localized = LocaleManager.getLocalizedContext(context)
        val weekday = SimpleDateFormat("EEEE", locale).format(cal.time)
        val weekdayLabel = if (lang == "vi") {
            weekday.split(' ').joinToString(" ") { it.replaceFirstChar(Char::uppercase) }
        } else weekday

        val pattern = localized.getString(R.string.standby_solar_pattern)
        val solar = SimpleDateFormat(pattern, locale).format(cal.time)
        val solarLabel = SpannableStringBuilder(solar).apply {
            for (number in DATE_NUMBER.findAll(solar)) {
                setSpan(ForegroundColorSpan(MetricColors.COLOR_AMBER), number.range.first,
                    number.range.last + 1, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE,)
            }
        }

        val (lunarDay, lunarMonth, lunarYear, isLeapMonth) =
            VietnameseLunarCalendar.fromSolar(dayOfMonth, month, year)
        val leap = if (isLeapMonth) localized.getString(R.string.standby_leap_month) else ""
        val lunarLabel = when (lang) {
            "vi" -> localized.getString(R.string.standby_lunar_format, lunarDay.toString(), lunarMonth.toString(),
                if (leap.isEmpty()) "" else " $leap", VietnameseLunarCalendar.canChiYear(lunarYear),)
            "zh" -> lunarDateStringChinese(localized, lunarDay, lunarMonth, lunarYear, leap)
            else -> lunarDateStringEnglish(localized, lunarDay, lunarMonth, lunarYear, leap)
        }
        return Labels(weekdayLabel, solarLabel, lunarLabel)
    }

    private val DATE_NUMBER = Regex("[0-9]+")
    private val stems = arrayOf("甲", "乙", "丙", "丁", "戊", "己", "庚", "辛", "壬", "癸")
    private val branches = arrayOf("子", "丑", "寅", "卯", "辰", "巳", "午", "未", "申", "酉", "戌", "亥")
    private val chineseMonths = arrayOf("正", "二", "三", "四", "五", "六", "七", "八", "九", "十", "冬", "腊")
    private val units = arrayOf("", "一", "二", "三", "四", "五", "六", "七", "八", "九", "十")

    private val heavenlyStems = arrayOf(
        "Aethel",  // Giáp
        "Elowen",  // Ất
        "Solos",   // Bính
        "Ignis",   // Đinh
        "Titan",   // Mậu
        "Gaia",    // Kỷ
        "Valiant", // Canh
        "Aureon",  // Tân
        "Oceanus", // Nhâm
        "Zephyr",   // Quý
    )

    private val earthlyBranches = arrayOf(
        "Rat",     // Tý
        "Ox",      // Sửu
        "Tiger",   // Dần
        "Cat",     // Mão
        "Dragon",  // Thìn
        "Snake",   // Tị
        "Horse",   // Ngọ
        "Goat",    // Mùi
        "Monkey",  // Thân
        "Rooster", // Dậu
        "Dog",     // Tuất
        "Pig",      // Hợi
    )

    private val englishMonths: Array<String> = DateFormatSymbols.getInstance(Locale.ENGLISH).months

    private fun lunarDateStringChinese(context: Context, lunarDay: Int, lunarMonth: Int, lunarYear: Int, leap: String): String {
        val stem = stems[Math.floorMod(lunarYear - 4, 10)]
        val branch = branches[Math.floorMod(lunarYear - 4, 12)]
        val monthName = chineseMonths[Math.floorMod(lunarMonth - 1, 12)]

        val dayString = when (lunarDay) {
            in 1..10 -> "初" + units[lunarDay]
            in 11..19 -> "十" + units[lunarDay - 10]
            20 -> "二十"
            in 21..29 -> "廿" + units[lunarDay - 20]
            30 -> "三十"
            else -> lunarDay.toString()
        }

        return context.getString(R.string.standby_lunar_format, dayString, monthName, leap, "$stem$branch")
    }

    private fun lunarDateStringEnglish(context: Context, lunarDay: Int, lunarMonth: Int, lunarYear: Int, leap: String): String {
        val stem = heavenlyStems[Math.floorMod(lunarYear - 4, 10)]
        val branch = earthlyBranches[Math.floorMod(lunarYear - 4, 12)]
        val monthString = englishMonths[Math.floorMod(lunarMonth - 1, 12)]
        return context.getString(R.string.standby_lunar_format, lunarDay.toString(), monthString,
            if (leap.isEmpty()) "" else " $leap", context.getString(R.string.lunar_year_english, stem, branch),)
    }

}
