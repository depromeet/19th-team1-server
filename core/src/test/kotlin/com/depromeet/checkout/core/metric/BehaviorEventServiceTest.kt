package com.depromeet.checkout.core.metric

import com.depromeet.checkout.core.common.FixedClock
import org.junit.jupiter.api.Test
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BehaviorEventServiceTest {
    private val repository = FakeBehaviorEventRepository()
    private val service = BehaviorEventService(repository, FixedClock(NOW))

    @Test
    fun `이벤트를 지금 시각으로 저장한다`() {
        service.record(BehaviorEventName.ITEM_VIEWED, MEMBER, mapOf("entryPath" to "COLLECTION"))

        assertEquals(
            listOf(BehaviorEvent(BehaviorEventName.ITEM_VIEWED, MEMBER, mapOf("entryPath" to "COLLECTION"), NOW)),
            repository.all(),
        )
    }

    @Test
    fun `저장에 실패해도 예외를 던지지 않는다`() {
        repository.failing = true

        service.record(BehaviorEventName.ITEM_VIEWED, MEMBER, mapOf("entryPath" to "COLLECTION"))

        assertTrue(repository.all().isEmpty())
    }

    companion object {
        private const val MEMBER = 1L
        private val NOW = Instant.parse("2026-12-04T00:00:00Z")
    }
}
