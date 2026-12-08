package com.weiweian.weather.ui

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object WeatherPresentation {
    fun emoji(code: String): String {
        val numeric = code.toIntOrNull() ?: return "◌"
        return when (numeric) {
            100, 150 -> "☀️"
            101, 102, 103, 151, 152, 153 -> "🌤️"
            104 -> "☁️"
            in 302..304, in 386..399 -> "⛈️"
            in 300..308, in 310..318, in 350..351 -> "🌦️"
            in 400..499 -> "❄️"
            in 500..515 -> "🌫️"
            900 -> "🔥"
            901 -> "🧊"
            else -> "☁️"
        }
    }

    fun compassToChinese(compass: String): String = when (compass.lowercase()) {
        "n" -> "北风"
        "nne" -> "北东北风"
        "ne" -> "东北风"
        "ene" -> "东东北风"
        "e" -> "东风"
        "ese" -> "东东南风"
        "se" -> "东南风"
        "sse" -> "南东南风"
        "s" -> "南风"
        "ssw" -> "南西南风"
        "sw" -> "西南风"
        "wsw" -> "西西南风"
        "w" -> "西风"
        "wnw" -> "西西北风"
        "nw" -> "西北风"
        "nnw" -> "北西北风"
        else -> "风向不定"
    }

    fun timeOnly(isoTime: String?): String {
        if (isoTime.isNullOrBlank()) return "--:--"
        val tIndex = isoTime.indexOf('T')
        if (tIndex >= 0 && isoTime.length >= tIndex + 6) {
            return isoTime.substring(tIndex + 1, tIndex + 6)
        }
        return isoTime.takeLast(5)
    }

    fun dayAndDate(isoTime: String, index: Int): String {
        if (index == 0) return "今天"
        val date = parseDate(isoTime) ?: return isoTime.take(10)
        return SimpleDateFormat("E\nMM/dd", Locale.CHINA).format(date)
    }

    fun compactDate(isoTime: String): String {
        val date = parseDate(isoTime) ?: return isoTime.take(10)
        return SimpleDateFormat("MM/dd", Locale.CHINA).format(date)
    }

    fun nowDescription(): String {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return when (hour) {
            in 5..8 -> "早安，新一天的天气在这里"
            in 9..11 -> "上午好，出门前看一眼天空"
            in 12..13 -> "午间好，注意天气变化"
            in 14..17 -> "下午好，愿你从容出行"
            in 18..22 -> "晚上好，夜里的风也为你看着"
            else -> "夜深了，也别忘了明天的天气"
        }
    }

    private fun parseDate(isoTime: String): Date? {
        val value = isoTime.take(10)
        return runCatching {
            SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(value)
        }.getOrNull()
    }
}
