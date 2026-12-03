package com.depromeet.team1.core.item

import com.depromeet.team1.core.common.error.AppException
import com.depromeet.team1.core.common.error.CommonError
import org.springframework.stereotype.Service

/**
 * 컬렉션 · 저장물 상세 API(spec `be/api-collection.md`).
 *
 * 조회(S-1 · S-2 · S-3 · S-8)는 외부 AI 로 보내지 않아 약관 동의를 검사하지 않는다(spec 공통 규칙, PRD COMMON-03).
 */
@Service
class ItemService(private val savedItemRepository: SavedItemRepository) {
    /** S-1 현황 카드. */
    fun summary(memberId: Long): ItemCollectionSummary =
        savedItemRepository.findCollectionSummary(memberId, RECENT_SIZE, UNCONFIRMED_THUMBNAIL_SIZE)

    /** S-2 목록. [cursor] 가 없으면 첫 페이지이고, 첫 페이지에만 개수를 준다. */
    fun list(memberId: Long, filter: ItemFilter, cursor: String?, size: Int): ItemCardPage {
        if (size !in 1..PAGE_MAX) throw AppException(CommonError.INVALID_INPUT, "size=$size")
        val after = cursor?.let { ItemCursor.parse(it) }
        val cards = savedItemRepository.findCards(memberId, filter, after, size + 1)
        val items = cards.take(size)
        return ItemCardPage(
            count = if (after == null) savedItemRepository.countCards(memberId, filter) else null,
            items = items,
            nextCursor = if (cards.size > size) items.last().let { ItemCursor(it.savedAt, it.itemId) } else null,
        )
    }

    /** S-3 저장물 상세. 정리 상태와 관계없이 준다. 조회 기록은 남기지 않는다(S-11). */
    fun detail(memberId: Long, itemId: Long): ItemDetail {
        val item = savedItemRepository.findById(itemId)
            ?.takeIf { it.memberId == memberId && it.deletedAt == null }
            ?: throw AppException(ItemError.ITEM_NOT_FOUND, "memberId=$memberId itemId=$itemId")
        return ItemDetail.of(item)
    }

    /** S-8 고를 수 있는 카테고리. 고정 목록을 정해진 순서로 준다. */
    fun categories(): List<Category> = Category.entries

    companion object {
        const val RECENT_SIZE = 4
        const val UNCONFIRMED_THUMBNAIL_SIZE = 2
        const val PAGE_MAX = 50
    }
}
