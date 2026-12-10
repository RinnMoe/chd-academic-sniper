package com.chd.academicsniper.core

// 显示格式化；校方时间解析由宿主按 Asia/Shanghai 进行。
object TimeUtil {
    fun formatRange(start: String?, end: String?): String {
        val s = start?.trim().orEmpty()
        val e = end?.trim().orEmpty()
        if (s.isEmpty() && e.isEmpty()) return "待定"
        if (e.isEmpty()) return s.ifEmpty { "待定" }
        if (s.isEmpty()) return "截止至 $e"
        val sp = s.split(" ")
        val ep = e.split(" ")
        return if (sp.size == 2 && ep.size == 2 && sp[0] == ep[0]) "$s ~ ${ep[1]}" else "$s ~ $e"
    }

    /** 剩余时长的人性化展示: 用于倒计时(如 "2小时13分", "13分05秒", "1.8秒") */
    fun humanizeRemaining(remainingMs: Long): String {
        if (remainingMs <= 0) return "0 秒"
        val totalSec = remainingMs / 1000
        val days = totalSec / 86400
        val hours = (totalSec % 86400) / 3600
        val minutes = (totalSec % 3600) / 60
        val seconds = totalSec % 60
        return when {
            days > 0 -> "$days 天 $hours 小时"
            hours > 0 -> "$hours 小时 $minutes 分"
            minutes > 0 -> "$minutes 分 ${seconds.toString().padStart(2, '0')} 秒"
            remainingMs >= 1000 -> "$seconds 秒"
            else -> "${(remainingMs + 50) / 100 / 10}.${(remainingMs + 50) / 100 % 10} 秒"
        }
    }

    /**
     * 高精度倒计时格式化: 严格对齐电脑端 web/index.html 的 HH:mm:ss.SSS 格式。
     * 例如 "01:23:45.678"、"00:00:12.345"；已到期或负数显示 "00:00:00.000"。
     */
    fun formatCountdown(remainingMs: Long): String {
        if (remainingMs <= 0) return "00:00:00.000"
        val totalSec = remainingMs / 1000
        val hours = (totalSec / 3600).toString().padStart(2, '0')
        val minutes = ((totalSec % 3600) / 60).toString().padStart(2, '0')
        val seconds = (totalSec % 60).toString().padStart(2, '0')
        val millis = (remainingMs % 1000).toString().padStart(3, '0')
        return "$hours:$minutes:$seconds.$millis"
    }

}
