package com.depromeet.checkout.core.item

import com.depromeet.checkout.core.common.error.AppException
import com.depromeet.checkout.core.job.JobFailure
import com.depromeet.checkout.core.job.JobHandler
import com.depromeet.checkout.core.job.JobReason
import com.depromeet.checkout.core.job.JobResult
import com.depromeet.checkout.core.job.JobType
import com.depromeet.checkout.core.job.ProcessingJob
import com.depromeet.checkout.core.job.ProcessingJobRepository
import com.depromeet.checkout.core.llm.EmbeddingRequest
import com.depromeet.checkout.core.llm.EmbeddingTask
import com.depromeet.checkout.core.llm.LlmError
import com.depromeet.checkout.core.llm.LlmService
import com.depromeet.checkout.core.member.MemberConsentService
import org.slf4j.LoggerFactory
import java.time.Clock

/**
 * EMBED 작업: 실행할 때의 저장물로 검색 벡터를 만들어 저장한다. 벡터는 제목 + 요약 + 주제어 + 메모로 만들고,
 * 요약도 메모도 없으면 만들지 않는다.
 *
 * 정리 중인 저장물은 벡터를 저장하는 트랜잭션에서 정리 완료로 바꾸고, 벡터를 끝내 만들지 못하면 정리 실패로 바꾼다([decidesScreenStatus]).
 * 벡터를 만들 재료가 없으면 벡터 없이 완료가 된다. 정리 중이 아닌 저장물(메모 변경 등)의 화면 상태는 바꾸지 않는다.
 *
 * 외부 AI 로 보낼 수 없는 회원([MemberConsentService.canSendToExternalAi])이면 임베딩 호출 없이 작업만 끝낸다. 처음 정리 중이던 저장물은
 * 정리 전(PENDING)으로 되돌리고, 그사이 다시 동의했으면 처음 정리 작업을 다시 넣는다([pauseForExternalAiWithdrawal]).
 * 정리가 끝난 저장물(메모 변경 등)은 그대로 둔다.
 */
class EmbedJobHandler(
    private val itemRepository: SavedItemRepository,
    private val jobRepository: ProcessingJobRepository,
    private val llmService: LlmService,
    private val consentService: MemberConsentService,
    private val clock: Clock,
) : JobHandler {
    override val jobType = JobType.EMBED

    override fun handle(job: ProcessingJob): JobResult {
        val item = itemRepository.findById(job.savedItemId)?.takeIf { it.deletedAt == null }
            ?: throw JobFailure(ERROR_ITEM_DELETED, retryable = false)
        if (!consentService.canSendToExternalAi(item.memberId)) {
            log.info("외부 AI 로 보낼 수 없는 회원이라 벡터 만들기를 건너뛴다: jobId={}, savedItemId={}", job.id, item.id)
            return JobResult {
                pauseForExternalAiWithdrawal(job, itemRepository, jobRepository, consentService, clock.instant())
            }
        }
        val text = documentText(item, itemRepository.findKeywords(item.id!!).map { it.keyword })

        val embedding = text?.let { embed(job, item, it) }
        return JobResult {
            val now = clock.instant()
            val current = itemRepository.findById(item.id)?.takeIf { it.deletedAt == null }
                ?: throw JobFailure(ERROR_ITEM_DELETED, retryable = false)
            embedding?.let { itemRepository.saveEmbedding(it) }
            if (decidesScreenStatus(job, current)) {
                itemRepository.updateProcessStatus(item.id, ProcessStatus.DONE, null, now)
            }
            null
        }
    }

    /** 정리를 마무리할 벡터 작업이 끝내 실패하면 정리 실패로 끝낸다. 그대로 두면 정리 중에서 멈추기 때문이다. */
    override fun onFailed(job: ProcessingJob, failure: JobFailure) {
        if (failure.errorCode == ERROR_ITEM_DELETED) return
        val item = itemRepository.findById(job.savedItemId) ?: return
        if (!decidesScreenStatus(job, item)) return
        val reason = if (failure.errorCode == LlmError.LLM_LIMIT_EXCEEDED.name) {
            ItemFailReason.DAILY_LIMIT
        } else {
            ItemFailReason.TEMPORARY
        }
        itemRepository.updateProcessStatus(item.id!!, ProcessStatus.FAILED, reason, clock.instant())
    }

    private fun embed(job: ProcessingJob, item: SavedItem, text: String): SavedItemEmbedding {
        val response = try {
            llmService.embed(
                memberId = item.memberId,
                request = EmbeddingRequest(EmbeddingTask.DOCUMENT, text, title = item.title),
                processingJobId = job.id,
            )
        } catch (e: AppException) {
            val code = e.errorCode as? LlmError ?: throw e
            throw JobFailure(code.name, retryable = code != LlmError.LLM_LIMIT_EXCEEDED, cause = e)
        }
        return SavedItemEmbedding(
            savedItemId = item.id!!,
            memberId = item.memberId,
            vector = response.vector,
            embeddingModel = response.model,
            savedItemVersion = item.version,
            createdAt = clock.instant(),
        )
    }

    /**
     * 이 벡터 작업이 정리 중인 저장물의 정리 완료 · 실패를 정하는가. 처음 정리 · 다시 정리(INITIAL · RETRY)의 벡터 작업은 정한다.
     * 메모 변경 · 재분류의 벡터 작업은 같은 저장물에 진행 중인 정리 작업이 없을 때만 정한다. 진행 중인 정리 작업이 있으면 그 작업이 정하고,
     * 없으면 정리의 벡터 작업이 대기 중인 이 작업에 막혀 생기지 않았던 것이라 이 작업이 정하지 않으면 정리 중에서 멈춘다.
     */
    private fun decidesScreenStatus(job: ProcessingJob, item: SavedItem): Boolean {
        if (item.processStatus != ProcessStatus.PROCESSING) return false
        if (job.reason == JobReason.INITIAL || job.reason == JobReason.RETRY) return true
        return !jobRepository.existsActiveAnalyze(item.id!!)
    }

    companion object {
        private val log = LoggerFactory.getLogger(EmbedJobHandler::class.java)

        const val ERROR_ITEM_DELETED = "ITEM_DELETED"

        /** 벡터로 만들 본문. 제목은 따로 넘긴다. 요약도 메모도 없으면 null 이다(실험에서 내용 없는 저장물이 검색을 흐렸다). */
        fun documentText(item: SavedItem, keywords: List<String>): String? {
            val summary = item.summary?.takeIf { it.isNotBlank() }
            val memo = item.memo?.takeIf { it.isNotBlank() }
            if (summary == null && memo == null) return null
            return listOfNotNull(
                summary,
                keywords.takeIf { it.isNotEmpty() }?.joinToString(", ")?.let { "주제어: $it" },
                memo?.let { "메모: $it" },
            ).joinToString("\n")
        }
    }
}
