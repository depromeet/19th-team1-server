package com.depromeet.team1.core.item

import java.time.Instant

/** 저장물 상세(S-3, 조회 모델). 정리 상태와 관계없이 만든다. */
data class ItemDetail(
    val itemId: Long,
    val title: String?,
    val thumbnailUrl: String?,
    val platform: Platform,
    val savedAt: Instant,
    /** 원문 보기로 여는 주소. 유튜브 시작 시점을 붙인 값이다. */
    val originalUrl: String,
    val confirmed: Boolean,
    val bookmarked: Boolean,
    val memo: String?,
    val category: Category?,
    val processStatus: ProcessStatus,
    val failReason: ItemFailReason?,
    val retry: ItemRetryState,
    val linkOnly: Boolean,
    val reclassify: ItemReclassifyState,
) {
    companion object {
        fun of(item: SavedItem): ItemDetail {
            val failReason = when (item.processStatus) {
                // 원인이 기록되지 않은 정리 실패는 일시적 오류로 본다.
                ProcessStatus.FAILED -> item.failCode ?: ItemFailReason.TEMPORARY
                else -> null
            }
            return ItemDetail(
                itemId = checkNotNull(item.id) { "저장한 저장물만 상세를 만든다" },
                title = item.title,
                thumbnailUrl = item.ogImageUrl,
                platform = item.platform,
                savedAt = item.createdAt,
                originalUrl = OriginalUrl.withStart(item.originalUrl, item.platform, item.videoStartSeconds),
                confirmed = item.confirmedAt != null,
                bookmarked = item.bookmarkedAt != null,
                memo = item.memo,
                category = item.category,
                processStatus = item.processStatus,
                failReason = failReason,
                retry = ItemRetryState.of(failReason),
                linkOnly = isLinkOnly(item.processStatus, item.collectLevel),
                reclassify = ItemReclassifyState.of(item.processStatus, item.category),
            )
        }
    }
}
