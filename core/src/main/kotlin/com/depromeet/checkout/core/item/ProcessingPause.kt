package com.depromeet.checkout.core.item

import com.depromeet.checkout.core.job.JobReason
import com.depromeet.checkout.core.job.JobType
import com.depromeet.checkout.core.job.ProcessingJob
import com.depromeet.checkout.core.job.ProcessingJobRepository
import com.depromeet.checkout.core.member.MemberConsentService
import java.time.Instant

/**
 * 외부 AI 로 보낼 수 없어 분석 · 벡터를 건너뛴 [job] 을 완료하는 트랜잭션에서 부른다([ProcessingJobRepository.complete] 뒤).
 * 무엇을 할지는 저장물 상태가 아니라 건너뛴 작업의 종류와 사유로 정한다. 같은 저장물에 다른 작업이 진행 중일 수 있기 때문이다.
 *
 * 회원 행을 잠그고 동의를 다시 확인한다. 약관 동의 기록(회원 행 UPDATE)이 이 잠금을 기다리므로, 다시 동의가 먼저 커밋되면 여기서
 * 다시 넣고, 늦으면 정리 전으로 둔 저장물을 이어 가기([ItemService.resumePendingItems])가 넣는다.
 *
 * - 그사이 다시 동의했으면 저장물 상태는 두고 같은 일을 다시 넣어 그 ID 를 돌려준다(커밋 뒤 발행된다). 정리 작업은 다시 정리 횟수에
 *   세지 않도록 이어 가기와 같은 처음 정리(INITIAL)로 넣고, 시작할 때 정리 중이 된다. 벡터 작업은 같은 사유로 넣는다.
 *   진행 중인 같은 종류의 작업이 있어 넣지 못하면 그 작업이 마무리한다.
 * - 철회가 이어지면 처음 정리 · 다시 정리(INITIAL · RETRY) 흐름의 저장물만 정리 전으로 둔다. 철회 때 정리 중이던 저장물은
 *   정리 전으로 보이고(PRD COMMON-03), 다시 정리를 요청한 정리 실패 · 완료 저장물도 다시 동의하면 이어 간다.
 *   메모 수정 · 재분류로 만든 작업은 화면 상태를 바꾸지 않는다.
 */
internal fun pauseForExternalAiWithdrawal(
    job: ProcessingJob,
    itemRepository: SavedItemRepository,
    jobRepository: ProcessingJobRepository,
    consentService: MemberConsentService,
    now: Instant,
): Long? {
    val item = itemRepository.findById(job.savedItemId)?.takeIf { it.deletedAt == null } ?: return null
    if (consentService.canSendToExternalAiLocked(item.memberId)) {
        val reason = if (job.jobType == JobType.ANALYZE) JobReason.INITIAL else job.reason
        return jobRepository.create(ProcessingJob.create(job.savedItemId, job.jobType, reason, now))?.id
    }
    val firstProcessing = job.reason == JobReason.INITIAL || job.reason == JobReason.RETRY
    val pause = when (job.jobType) {
        // 정리 작업은 시작할 때 철회 상태면 상태를 바꾸지 않으므로, 다시 정리 대상이던 정리 실패 · 완료 저장물도 정리 전으로 둔다.
        JobType.ANALYZE -> firstProcessing && item.processStatus != ProcessStatus.PENDING
        // 벡터 작업은 처음 정리 흐름에서 정리 중인 저장물만. 정리가 끝난 저장물의 벡터는 화면 상태와 무관하다.
        JobType.EMBED -> firstProcessing && item.processStatus == ProcessStatus.PROCESSING
    }
    if (pause) itemRepository.updateProcessStatus(job.savedItemId, ProcessStatus.PENDING, null, now)
    return null
}
