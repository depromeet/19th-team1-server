package com.depromeet.team1.core.item

import com.depromeet.team1.core.common.error.AppException
import com.depromeet.team1.core.common.error.CommonError
import org.junit.jupiter.api.Test
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ItemServiceTest {
    private val repository = FakeSavedItemRepository()
    private val service = itemService(repository)

    @Test
    fun `현황은 최근 저장물 4개와 최근 미확인 저장물 2개를 준다`() {
        val ids = (0L..5).map { put(savedAt = BASE.plusSeconds(it)) }.reversed()

        val summary = service.summary(MEMBER)

        assertEquals(6, summary.totalCount)
        assertEquals(ids.subList(0, 4), summary.recent.map { it.itemId })
        assertEquals(ids.subList(0, 2), summary.latestUnconfirmed.map { it.itemId })
    }

    @Test
    fun `현황 카드에 원문 주소의 도메인으로 플랫폼 이름을 채운다`() {
        put()

        val summary = service.summary(MEMBER)

        assertEquals(listOf("example"), summary.recent.map { it.platformName })
        assertEquals(listOf("example"), summary.latestUnconfirmed.map { it.platformName })
    }

    @Test
    fun `목록 카드에 원문 주소의 도메인으로 플랫폼 이름을 채운다`() {
        put()

        val page = service.list(MEMBER, ItemFilter.ALL, cursor = null, size = 20)

        assertEquals(listOf("example"), page.items.map { it.platformName })
    }

    @Test
    fun `상세에 원문 주소의 도메인으로 플랫폼 이름을 채운다`() {
        val id = put()

        assertEquals("example", service.detail(MEMBER, id).platformName)
    }

    @Test
    fun `목록에 더 남은 카드가 있으면 다음 커서를 준다`() {
        val ids = (0L..2).map { put(savedAt = BASE.plusSeconds(it)) }.reversed()

        val page = service.list(MEMBER, ItemFilter.ALL, cursor = null, size = 2)

        assertEquals(ids.subList(0, 2), page.items.map { it.itemId })
        assertEquals(ItemCursor(BASE.plusSeconds(1), ids[1]), page.nextCursor)
    }

    @Test
    fun `마지막 페이지는 다음 커서가 없다`() {
        val ids = (0L..2).map { put(savedAt = BASE.plusSeconds(it)) }.reversed()
        val first = service.list(MEMBER, ItemFilter.ALL, cursor = null, size = 2)

        val last = service.list(MEMBER, ItemFilter.ALL, assertNotNull(first.nextCursor).encode(), size = 2)

        assertEquals(listOf(ids[2]), last.items.map { it.itemId })
        assertNull(last.nextCursor)
    }

    @Test
    fun `개수는 첫 페이지에만 준다`() {
        (0L..2).forEach { put(savedAt = BASE.plusSeconds(it)) }
        val first = service.list(MEMBER, ItemFilter.ALL, cursor = null, size = 2)

        val next = service.list(MEMBER, ItemFilter.ALL, assertNotNull(first.nextCursor).encode(), size = 2)

        assertEquals(3, first.count)
        assertNull(next.count)
    }

    @Test
    fun `목록 크기가 1에서 50 사이가 아니면 INVALID_INPUT 이다`() {
        listOf(0, 51).forEach { size ->
            val error =
                assertFailsWith<AppException> { service.list(MEMBER, ItemFilter.ALL, cursor = null, size = size) }

            assertEquals(CommonError.INVALID_INPUT, error.errorCode)
        }
    }

    @Test
    fun `서버가 만들지 않은 커서는 INVALID_INPUT 이다`() {
        val error = assertFailsWith<AppException> { service.list(MEMBER, ItemFilter.ALL, cursor = "abc", size = 20) }

        assertEquals(CommonError.INVALID_INPUT, error.errorCode)
    }

    @Test
    fun `상세는 정리가 끝나지 않은 내 저장물도 준다`() {
        val id = put(status = ProcessStatus.PENDING)

        val detail = service.detail(MEMBER, id)

        assertEquals(id, detail.itemId)
        assertEquals(ProcessStatus.PENDING, detail.processStatus)
    }

    @Test
    fun `없는 저장물의 상세는 ITEM_NOT_FOUND 다`() {
        val error = assertFailsWith<AppException> { service.detail(MEMBER, 999) }

        assertEquals(ItemError.ITEM_NOT_FOUND, error.errorCode)
    }

    @Test
    fun `다른 회원의 저장물 상세는 ITEM_NOT_FOUND 다`() {
        val id = put(memberId = OTHER_MEMBER)

        val error = assertFailsWith<AppException> { service.detail(MEMBER, id) }

        assertEquals(ItemError.ITEM_NOT_FOUND, error.errorCode)
    }

    @Test
    fun `지운 저장물의 상세는 ITEM_NOT_FOUND 다`() {
        val id = put(deletedAt = BASE)

        val error = assertFailsWith<AppException> { service.detail(MEMBER, id) }

        assertEquals(ItemError.ITEM_NOT_FOUND, error.errorCode)
    }

    @Test
    fun `카테고리 목록은 고정 8개를 정해진 순서로 준다`() {
        val categories = service.categories()

        assertEquals(
            listOf(
                Category.PLACE,
                Category.SHOPPING,
                Category.LIFESTYLE,
                Category.WORK_STUDY,
                Category.CONTENT,
                Category.DESIGN,
                Category.BENEFIT,
                Category.ETC,
            ),
            categories,
        )
    }

    private fun put(
        memberId: Long = MEMBER,
        savedAt: Instant = BASE,
        status: ProcessStatus = ProcessStatus.DONE,
        deletedAt: Instant? = null,
    ): Long = repository.put(
        savedItem(memberId = memberId, createdAt = savedAt, processStatus = status, deletedAt = deletedAt),
    ).id!!

    companion object {
        private const val MEMBER = 1L
        private const val OTHER_MEMBER = 2L
        private val BASE = Instant.parse("2026-12-01T00:00:00Z")
    }
}
