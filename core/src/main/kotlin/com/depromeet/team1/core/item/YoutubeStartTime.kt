package com.depromeet.team1.core.item

import java.net.URI

/** 유튜브 공유 링크의 시작 시점(t=90, t=1m30s)을 초로 읽는다. 없거나 읽을 수 없으면 null. */
object YoutubeStartTime {
    private val pattern = Regex("""^(?:(\d+)h)?(?:(\d+)m)?(?:(\d+)s?)?$""")

    fun parse(url: String): Int? {
        val query = runCatching { URI(url).rawQuery }.getOrNull() ?: return null
        val value =
            query.split("&").map { it.split("=", limit = 2) }.firstOrNull { it[0] == "t" }?.getOrNull(1) ?: return null
        val match = pattern.matchEntire(value) ?: return null
        val (h, m, s) = match.destructured
        if (h.isEmpty() && m.isEmpty() && s.isEmpty()) return null
        return (h.toIntOrNull() ?: 0) * 3600 + (m.toIntOrNull() ?: 0) * 60 + (s.toIntOrNull() ?: 0)
    }
}
