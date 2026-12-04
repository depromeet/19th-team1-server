package com.depromeet.checkout.core.common

import org.junit.jupiter.api.Test
import java.time.Instant
import kotlin.test.assertEquals

class KoreanDayTest {
    @Test
    fun `하루는 한국 시간 자정에 시작한다`() {
        val now = Instant.parse("2026-12-12T03:00:00Z") // 한국 12/12 12:00

        assertEquals(Instant.parse("2026-12-11T15:00:00Z"), KoreanDay.start(now))
    }

    @Test
    fun `UTC 로는 전날이어도 한국 시간 자정이 지났으면 새 날이다`() {
        val now = Instant.parse("2026-12-11T15:00:00Z") // 한국 12/12 00:00

        assertEquals(Instant.parse("2026-12-11T15:00:00Z"), KoreanDay.start(now))
    }

    @Test
    fun `한국 시간 자정 직전은 앞 날에 속한다`() {
        val now = Instant.parse("2026-12-11T14:59:59.999Z") // 한국 12/11 23:59:59.999

        assertEquals(Instant.parse("2026-12-10T15:00:00Z"), KoreanDay.start(now))
    }

    @Test
    fun `다음 날 시작은 다음 한국 시간 자정이다`() {
        val now = Instant.parse("2026-12-12T03:00:00Z")

        assertEquals(Instant.parse("2026-12-12T15:00:00Z"), KoreanDay.nextStart(now))
    }

    @Test
    fun `자정 정각의 다음 날 시작은 하루 뒤다`() {
        val now = Instant.parse("2026-12-11T15:00:00Z")

        assertEquals(Instant.parse("2026-12-12T15:00:00Z"), KoreanDay.nextStart(now))
    }
}
