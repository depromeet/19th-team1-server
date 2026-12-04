package com.depromeet.checkout.core.item

import com.depromeet.checkout.core.job.JobReason
import com.depromeet.checkout.core.job.JobType
import com.depromeet.checkout.core.job.ProcessingJob
import com.depromeet.checkout.core.job.ProcessingJobRepository

/**
 * 벡터 작업 [job] 이 정리 중인 저장물 [item] 의 정리를 마무리하는가. 마무리하는 작업은 끝날 때 저장물을 정리 완료 · 정리 실패로 바꾸고,
 * 외부 AI 로 보낼 수 없어 건너뛰면 정리 전으로 둔다([EmbedJobHandler], [pauseForExternalAiWithdrawal]). 두 경로가 이 함수 하나를 쓴다.
 *
 * 처음 정리 · 다시 정리(INITIAL · RETRY)의 벡터 작업은 마무리한다. 메모 변경 · 재분류의 벡터 작업은 같은 저장물에 진행 중인 정리 작업이
 * 없을 때만 마무리한다. 진행 중인 정리 작업이 있으면 그 작업이 마무리하고, 없으면 정리의 벡터 작업이 대기 중인 이 작업에 막혀
 * 생기지 않은 것이라 이 작업이 마무리하지 않으면 정리 중에서 멈춘다.
 */
internal fun embedFinishesProcessing(
    job: ProcessingJob,
    item: SavedItem,
    jobRepository: ProcessingJobRepository,
): Boolean {
    require(job.jobType == JobType.EMBED) { "벡터 작업이 아니다: ${job.jobType}" }
    if (item.processStatus != ProcessStatus.PROCESSING) return false
    if (job.reason == JobReason.INITIAL || job.reason == JobReason.RETRY) return true
    return !jobRepository.existsActiveAnalyze(item.id!!)
}
