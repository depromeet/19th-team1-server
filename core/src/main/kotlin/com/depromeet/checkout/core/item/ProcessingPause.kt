package com.depromeet.checkout.core.item

import com.depromeet.checkout.core.job.JobReason
import com.depromeet.checkout.core.job.JobType
import com.depromeet.checkout.core.job.ProcessingJob
import com.depromeet.checkout.core.job.ProcessingJobRepository
import com.depromeet.checkout.core.member.MemberConsentService
import java.time.Instant

/**
 * 외부 AI 로 보낼 수 없어 분석 · 임베딩을 건너뛴 작업을 완료하는 트랜잭션에서 부른다([ProcessingJobRepository.complete] 뒤).
 *
 * - 처음 정리 흐름(정리 전 · 정리 중)의 저장물만 다룬다. 정리가 끝났거나 실패한 저장물(메모 수정 · 재분류로 다시 만드는 작업)은 그대로 둔다.
 * - 정리 중이던 저장물은 정리 전으로 되돌린다. 철회 때 정리 중이던 저장물은 정리 전으로 보인다(PRD COMMON-03).
 * - 회원 행을 잠그고 동의를 다시 확인해, 그사이 다시 동의했으면 처음 정리 작업을 넣고 그 ID 를 돌려준다(커밋 뒤 발행된다).
 *   다시 동의가 이 확인보다 늦으면 동의 기록이 잠금을 기다렸다가, 정리 전이 된 저장물을 이어 가기([ItemService.resumePendingItems])가 넣는다.
 *   다시 정리 횟수에 세지 않도록 이어 가기와 같은 처음 정리(INITIAL)로 넣는다.
 */
internal fun pauseForExternalAiWithdrawal(
    savedItemId: Long,
    itemRepository: SavedItemRepository,
    jobRepository: ProcessingJobRepository,
    consentService: MemberConsentService,
    now: Instant,
): Long? {
    val item = itemRepository.findById(savedItemId)?.takeIf { it.deletedAt == null } ?: return null
    if (item.processStatus != ProcessStatus.PENDING && item.processStatus != ProcessStatus.PROCESSING) return null
    val allowed = consentService.canSendToExternalAiLocked(item.memberId)
    if (item.processStatus == ProcessStatus.PROCESSING) {
        itemRepository.updateProcessStatus(savedItemId, ProcessStatus.PENDING, null, now)
    }
    if (!allowed) return null
    return jobRepository.create(ProcessingJob.create(savedItemId, JobType.ANALYZE, JobReason.INITIAL, now))?.id
}
