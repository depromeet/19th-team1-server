package com.depromeet.team1.core.item

import com.depromeet.team1.core.common.FixedClock
import com.depromeet.team1.core.common.error.AppException
import com.depromeet.team1.core.common.error.CommonError
import com.depromeet.team1.core.member.AuthError
import com.depromeet.team1.core.member.FakeMemberRepository
import com.depromeet.team1.core.member.Member
import com.depromeet.team1.core.member.TermsAction
import com.depromeet.team1.core.member.TermsAgreement
import com.depromeet.team1.core.member.TermsType
import org.junit.jupiter.api.Test
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ItemServiceTest {
    private val repository = FakeSavedItemRepository()
    private val memberRepository = FakeMemberRepository()
    private val service = itemService(repository, memberRepository, clock = FixedClock(NOW))

    init {
        check(memberRepository.save(agreedMember()).id == MEMBER)
    }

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

    @Test
    fun `카테고리를 고르면 출처는 USER 가 되고 상세 정보는 비고 version 이 오른다`() {
        val id = repository.put(savedItem(memberId = MEMBER).copy(categoryData = mapOf("menu" to "국밥"))).id!!

        val chosen = service.chooseCategory(MEMBER, id, Category.PLACE)

        assertEquals(Category.PLACE, chosen)
        val item = assertNotNull(repository.findById(id))
        assertEquals(Category.PLACE, item.category)
        assertEquals(CategorySource.USER, item.categorySource)
        assertNull(item.categoryData)
        assertEquals(1, item.version)
        assertEquals(NOW, item.updatedAt)
    }

    @Test
    fun `정리 실패 저장물도 카테고리를 고를 수 있다`() {
        val id = put(status = ProcessStatus.FAILED, category = null)

        service.chooseCategory(MEMBER, id, Category.PLACE)

        assertEquals(Category.PLACE, repository.findById(id)?.category)
    }

    @Test
    fun `정리 전 · 정리 중 저장물은 카테고리를 고를 수 없다`() {
        listOf(ProcessStatus.PENDING, ProcessStatus.PROCESSING).forEach { status ->
            val id = put(status = status, category = null)

            val error = assertFailsWith<AppException> { service.chooseCategory(MEMBER, id, Category.PLACE) }

            assertEquals(ItemError.ITEM_CATEGORY_NOT_EDITABLE, error.errorCode)
            assertNull(repository.findById(id)?.category)
        }
    }

    @Test
    fun `없는 · 다른 회원의 · 지운 저장물의 카테고리는 ITEM_NOT_FOUND 다`() {
        val ids = listOf(999L, put(memberId = OTHER_MEMBER), put(deletedAt = BASE))

        ids.forEach { id ->
            val error = assertFailsWith<AppException> { service.chooseCategory(MEMBER, id, Category.PLACE) }

            assertEquals(ItemError.ITEM_NOT_FOUND, error.errorCode)
        }
    }

    @Test
    fun `지금 카테고리와 같은 값을 고르면 아무것도 바꾸지 않는다`() {
        val id = put(category = Category.CONTENT)
        val before = assertNotNull(repository.findById(id))

        val chosen = service.chooseCategory(MEMBER, id, Category.CONTENT)

        assertEquals(Category.CONTENT, chosen)
        assertEquals(before, repository.findById(id))
    }

    @Test
    fun `필수 약관 동의가 남은 회원은 카테고리를 고를 수 없다`() {
        val id = put()
        memberRepository.appendTermsAgreements(
            MEMBER,
            listOf(TermsAgreement(TermsType.PRIVACY, TermsType.PRIVACY.currentVersion, TermsAction.WITHDRAWN, NOW)),
            NOW,
        )

        val error = assertFailsWith<AppException> { service.chooseCategory(MEMBER, id, Category.PLACE) }

        assertEquals(AuthError.AUTH_TERMS_AGREEMENT_REQUIRED, error.errorCode)
        assertEquals(Category.CONTENT, repository.findById(id)?.category)
    }

    @Test
    fun `미분류 저장물의 카테고리를 고르면 재분류 버튼이 사라진다`() {
        val id = put(category = null)

        service.chooseCategory(MEMBER, id, Category.PLACE)

        assertEquals(ItemReclassifyState.HIDDEN, service.detail(MEMBER, id).reclassify)
    }

    @Test
    fun `저장물을 지우면 지금 시각으로 삭제 시각을 채우고 상세는 ITEM_NOT_FOUND 다`() {
        val id = put()

        service.delete(MEMBER, id)

        assertEquals(NOW, repository.findById(id)?.deletedAt)
        val error = assertFailsWith<AppException> { service.detail(MEMBER, id) }
        assertEquals(ItemError.ITEM_NOT_FOUND, error.errorCode)
    }

    @Test
    fun `이미 지운 내 저장물을 다시 지우면 그대로 끝난다`() {
        val id = put(deletedAt = BASE)

        service.delete(MEMBER, id)

        assertEquals(BASE, repository.findById(id)?.deletedAt)
    }

    @Test
    fun `없는 · 다른 회원의 저장물은 지울 수 없고 ITEM_NOT_FOUND 다`() {
        val other = put(memberId = OTHER_MEMBER)

        listOf(999L, other).forEach { id ->
            val error = assertFailsWith<AppException> { service.delete(MEMBER, id) }

            assertEquals(ItemError.ITEM_NOT_FOUND, error.errorCode)
        }
        assertNull(repository.findById(other)?.deletedAt)
    }

    @Test
    fun `정리 중인 저장물도 지운다`() {
        val id = put(status = ProcessStatus.PROCESSING)

        service.delete(MEMBER, id)

        assertEquals(NOW, repository.findById(id)?.deletedAt)
    }

    @Test
    fun `동의를 철회해도 저장물을 지운다`() {
        val id = put()
        memberRepository.appendTermsAgreements(
            MEMBER,
            listOf(TermsAgreement(TermsType.PRIVACY, TermsType.PRIVACY.currentVersion, TermsAction.WITHDRAWN, NOW)),
            NOW,
        )

        service.delete(MEMBER, id)

        assertEquals(NOW, repository.findById(id)?.deletedAt)
    }

    private fun put(
        memberId: Long = MEMBER,
        savedAt: Instant = BASE,
        status: ProcessStatus = ProcessStatus.DONE,
        deletedAt: Instant? = null,
        category: Category? = Category.CONTENT,
    ): Long = repository.put(
        savedItem(
            memberId = memberId,
            createdAt = savedAt,
            processStatus = status,
            deletedAt = deletedAt,
            category = category,
        ),
    ).id!!

    private fun agreedMember() = Member.create("승환", null, NOW).copy(
        termsAgreements = TermsType.entries.map { TermsAgreement(it, it.currentVersion, TermsAction.AGREED, NOW) },
    )

    companion object {
        private const val MEMBER = 1L
        private const val OTHER_MEMBER = 2L
        private val BASE = Instant.parse("2026-12-01T00:00:00Z")
        private val NOW = Instant.parse("2026-12-03T00:00:00Z")
    }
}
