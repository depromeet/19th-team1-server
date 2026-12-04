package com.depromeet.checkout.core.chat

import org.junit.jupiter.api.Test
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ChatDailyLimitTest {
    @Test
    fun `하루는 한국 시간 자정에 시작한다`() {
        // 한국 시간 2026-12-12 09:00
        val now = Instant.parse("2026-12-12T00:00:00Z")

        assertEquals(Instant.parse("2026-12-11T15:00:00Z"), ChatDailyLimit.dayStart(now))
    }

    @Test
    fun `다시 채워지는 시각은 다음 한국 시간 자정이다`() {
        // 한국 시간 2026-12-12 23:59
        val now = Instant.parse("2026-12-12T14:59:00Z")

        val limit = ChatDailyLimit.of(used = 5, now = now)

        assertEquals(Instant.parse("2026-12-12T15:00:00Z"), limit.resetAt)
        assertEquals(5, limit.used)
        assertEquals(ChatDailyLimit.LIMIT, limit.limit)
    }

    @Test
    fun `한국 시간 자정이 지나면 다음 날로 센다`() {
        val now = Instant.parse("2026-12-12T15:00:00Z")

        assertEquals(now, ChatDailyLimit.dayStart(now))
        assertEquals(Instant.parse("2026-12-13T15:00:00Z"), ChatDailyLimit.of(0, now).resetAt)
    }

    @Test
    fun `쓴 질문 수가 한도에 이르면 더 물을 수 없다`() {
        val now = Instant.parse("2026-12-12T00:00:00Z")

        assertTrue(ChatDailyLimit.of(ChatDailyLimit.LIMIT - 1, now).canAsk())
        assertFalse(ChatDailyLimit.of(ChatDailyLimit.LIMIT, now).canAsk())
    }
}
