package com.depromeet.checkout.core.item

import com.depromeet.checkout.core.common.FixedClock
import com.depromeet.checkout.core.common.error.AppException
import com.depromeet.checkout.core.job.FakeProcessingJobRepository
import com.depromeet.checkout.core.job.JobFailure
import com.depromeet.checkout.core.job.JobReason
import com.depromeet.checkout.core.job.JobType
import com.depromeet.checkout.core.job.ProcessingJob
import com.depromeet.checkout.core.llm.EmbeddingTask
import com.depromeet.checkout.core.llm.FakeEmbeddingClient
import com.depromeet.checkout.core.llm.FakeLlmClient
import com.depromeet.checkout.core.llm.FakeLlmUsageRepository
import com.depromeet.checkout.core.llm.LlmError
import com.depromeet.checkout.core.llm.LlmPurpose
import com.depromeet.checkout.core.llm.LlmService
import com.depromeet.checkout.core.llm.LlmUsageSettings
import com.depromeet.checkout.core.member.FakeMemberRepository
import com.depromeet.checkout.core.member.MemberConsentService
import com.depromeet.checkout.core.member.TermsAction
import com.depromeet.checkout.core.member.TermsAgreement
import com.depromeet.checkout.core.member.TermsType
import com.depromeet.checkout.core.member.agreedMember
import com.depromeet.checkout.core.member.aiTransferWithdrawnMember
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import org.junit.jupiter.api.assertThrows
import java.time.Instant
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EmbedJobHandlerTest {
    private val clock = FixedClock(Instant.parse("2026-12-04T03:00:00Z"))
    private val items = FakeSavedItemRepository()
    private val jobs = FakeProcessingJobRepository()
    private val embeddingClient = FakeEmbeddingClient(vectorOf = { floatArrayOf(0.6f, 0.8f) })
    private val usages = FakeLlmUsageRepository()
    private val llmService = LlmService(
        FakeLlmClient(),
        embeddingClient,
        usages,
        LlmUsageSettings(memberDailyTokenLimit = 1_000_000, globalDailyTokenLimit = 10_000_000),
        clock,
    )
    private val members = FakeMemberRepository().apply {
        save(agreedMember(id = MEMBER))
        save(aiTransferWithdrawnMember(id = WITHDRAWN_MEMBER))
    }
    private val handler = EmbedJobHandler(items, jobs, llmService, MemberConsentService(members), clock)

    @Test
    fun `제목 · 요약 · 주제어 · 메모로 벡터를 만든다`() {
        val item = analyzedItem(summary = "성수동 카페 소개", memo = "주말에 가 볼 곳")
        items.replaceKeywords(item.id!!, listOf("성수동", "카페"), clock.instant())

        handler.handle(jobFor(item))

        val request = embeddingClient.requests.single()
        assertEquals(EmbeddingTask.DOCUMENT, request.task)
        assertEquals("제목", request.title)
        assertEquals("성수동 카페 소개\n주제어: 성수동, 카페\n메모: 주말에 가 볼 곳", request.text)
    }

    @Test
    fun `외부 AI 전송 동의를 철회한 회원이면 벡터 없이 건너뛰고 처음 정리 중이던 저장물을 정리 전으로 되돌린다`() {
        val item = analyzedItem(summary = "요약", memo = "메모", memberId = WITHDRAWN_MEMBER)

        val next = handler.handle(jobFor(item)).save()

        assertNull(next)
        assertTrue(embeddingClient.requests.isEmpty())
        assertTrue(usages.all().isEmpty())
        assertNull(items.findEmbedding(item.id!!))
        val saved = items.findById(item.id)!!
        assertEquals(ProcessStatus.PENDING, saved.processStatus)
        assertNull(saved.failCode)
    }

    @Test
    fun `철회로 건너뛴 벡터 작업을 완료하기 전에 다시 동의했으면 정리 중으로 둔 채 같은 벡터 작업을 다시 넣는다`() {
        val item = analyzedItem(summary = "요약", memberId = WITHDRAWN_MEMBER)
        val job = jobFor(item)
        val result = handler.handle(job)
        // 이어 가기(ItemService.resumePendingItems)는 이 저장물이 정리 중이라 찾지 않는다.
        reagree(WITHDRAWN_MEMBER)
        completeJob(job)

        val nextJobId = result.save()

        val next = jobs.findById(nextJobId!!)!!
        assertEquals(item.id, next.savedItemId)
        assertEquals(JobType.EMBED, next.jobType)
        assertEquals(JobReason.INITIAL, next.reason)
        assertEquals(ProcessStatus.PROCESSING, items.findById(item.id!!)!!.processStatus)
    }

    @Test
    fun `다시 정리 중에 메모 벡터 작업을 철회로 건너뛰고 다시 동의해도 정리 전으로 되돌리지 않는다`() {
        // 정리가 끝난 저장물에 메모를 바꾸고(EMBED 대기) 바로 다시 정리를 눌러 분석이 진행 중이다.
        val item = items.put(
            savedItem(
                memberId = WITHDRAWN_MEMBER,
                processStatus = ProcessStatus.PROCESSING,
                summary = "요약",
                memo = "메모",
            ),
        )
        val memoJob = jobFor(item, JobReason.MEMO_CHANGED)
        val retry = jobs.create(ProcessingJob.create(item.id!!, JobType.ANALYZE, JobReason.RETRY, clock.instant()))!!
        val result = handler.handle(memoJob)
        reagree(WITHDRAWN_MEMBER)
        completeJob(memoJob)

        result.save()

        // 진행 중인 다시 정리가 벡터를 다시 만들고 정리 완료로 바꾸도록 정리 중에 둔다.
        assertEquals(ProcessStatus.PROCESSING, items.findById(item.id)!!.processStatus)
        assertEquals(listOf(retry.id), jobs.all().filter { it.jobType == JobType.ANALYZE }.map { it.id })
    }

    @Test
    fun `철회 상태에서 메모를 바꿔 만드는 벡터 작업은 건너뛰고 화면 상태를 바꾸지 않는다`() {
        val item = items.put(
            savedItem(memberId = WITHDRAWN_MEMBER, processStatus = ProcessStatus.DONE, summary = "요약", memo = "메모"),
        )

        val next = handler.handle(jobFor(item, JobReason.MEMO_CHANGED)).save()

        assertNull(next)
        assertTrue(embeddingClient.requests.isEmpty())
        assertEquals(ProcessStatus.DONE, items.findById(item.id!!)!!.processStatus)
        assertEquals(1, jobs.all().size)
    }

    @Test
    fun `벡터를 저장하고 처음 정리 중인 저장물은 정리 완료가 된다`() {
        val item = analyzedItem(summary = "요약", version = 1)

        val next = handler.handle(jobFor(item)).save()

        assertNull(next)
        val embedding = items.findEmbedding(item.id!!)!!
        assertContentEquals(floatArrayOf(0.6f, 0.8f), embedding.vector)
        assertEquals(item.memberId, embedding.memberId)
        assertEquals(1, embedding.savedItemVersion)
        assertEquals(FakeEmbeddingClient.MODEL, embedding.embeddingModel)
        assertEquals(ProcessStatus.DONE, items.findById(item.id)!!.processStatus)
    }

    @Test
    fun `메모만 있으면 메모로 벡터를 만든다`() {
        val item = analyzedItem(summary = null, memo = "친구가 추천한 맛집")

        handler.handle(jobFor(item)).save()

        assertEquals("메모: 친구가 추천한 맛집", embeddingClient.requests.single().text)
        assertTrue(items.findEmbedding(item.id!!) != null)
    }

    @Test
    fun `요약도 메모도 없으면 벡터 없이 정리 완료가 된다`() {
        val item = analyzedItem(summary = null, memo = null)
        items.replaceKeywords(item.id!!, listOf("주제어"), clock.instant())

        handler.handle(jobFor(item)).save()

        assertTrue(embeddingClient.requests.isEmpty())
        assertNull(items.findEmbedding(item.id))
        assertEquals(ProcessStatus.DONE, items.findById(item.id)!!.processStatus)
    }

    @Test
    fun `메모를 바꿔 만든 벡터는 화면 상태를 바꾸지 않는다`() {
        val item = items.put(savedItem(processStatus = ProcessStatus.FAILED, summary = null, memo = "메모"))

        handler.handle(jobFor(item, JobReason.MEMO_CHANGED)).save()

        assertTrue(items.findEmbedding(item.id!!) != null)
        assertEquals(ProcessStatus.FAILED, items.findById(item.id)!!.processStatus)
    }

    @Test
    fun `사용량을 작업 번호로 기록한다`() {
        val item = analyzedItem(summary = "요약")
        val job = jobFor(item)

        handler.handle(job)

        val usage = usages.all().single()
        assertEquals(LlmPurpose.EMBED, usage.purpose)
        assertEquals(job.id, usage.processingJobId)
    }

    @Test
    fun `지워진 저장물이면 부르지 않고 ITEM_DELETED 로 끝낸다`() {
        val item = items.put(savedItem(summary = "요약", deletedAt = clock.instant()))

        val failure = assertThrows<JobFailure> { handler.handle(jobFor(item)) }

        assertEquals(EmbedJobHandler.ERROR_ITEM_DELETED, failure.errorCode)
        assertFalse(failure.retryable)
        assertTrue(embeddingClient.requests.isEmpty())
    }

    @Test
    fun `저장 전에 지워졌으면 벡터를 저장하지 않는다`() {
        val item = analyzedItem(summary = "요약")
        val result = handler.handle(jobFor(item))
        items.delete(item.id!!, clock.instant())

        val failure = assertThrows<JobFailure> { result.save() }

        assertEquals(EmbedJobHandler.ERROR_ITEM_DELETED, failure.errorCode)
        assertNull(items.findEmbedding(item.id))
    }

    @Test
    fun `사용량 상한에 걸리면 다시 시도하지 않는 실패다`() {
        val item = analyzedItem(summary = "요약")
        embeddingClient.failWith = AppException(LlmError.LLM_LIMIT_EXCEEDED)

        val failure = assertThrows<JobFailure> { handler.handle(jobFor(item)) }

        assertEquals(LlmError.LLM_LIMIT_EXCEEDED.name, failure.errorCode)
        assertFalse(failure.retryable)
    }

    @Test
    fun `임베딩 연결 실패는 다시 시도할 실패다`() {
        val item = analyzedItem(summary = "요약")
        embeddingClient.failWith = AppException(LlmError.LLM_UNAVAILABLE)

        val failure = assertThrows<JobFailure> { handler.handle(jobFor(item)) }

        assertTrue(failure.retryable)
    }

    @Test
    fun `처음 정리의 벡터 만들기가 실패로 끝나면 정리 실패가 된다`() {
        val limited = analyzedItem(summary = "요약")
        val broken = analyzedItem(summary = "요약")

        handler.onFailed(jobFor(limited), JobFailure(LlmError.LLM_LIMIT_EXCEEDED.name, retryable = false))
        handler.onFailed(jobFor(broken), JobFailure(LlmError.LLM_UNAVAILABLE.name, retryable = true))

        assertEquals(ItemFailReason.DAILY_LIMIT, items.findById(limited.id!!)!!.failCode)
        assertEquals(ProcessStatus.FAILED, items.findById(broken.id!!)!!.processStatus)
        assertEquals(ItemFailReason.TEMPORARY, items.findById(broken.id)!!.failCode)
    }

    /**
     * 정리 중인 저장물에서 벡터 작업이 끝날 때의 화면 상태. 사유 × 같은 저장물에 진행 중인 정리 작업 × 결과의 모든 조합이다.
     * 정리 중으로 남기는 칸은 진행 중인 정리 작업이 있을 때뿐이고, 그 작업(처음 정리 · 다시 정리)이 정리 완료 · 실패를 정한다.
     * 정리 중인 저장물에는 재분류를 요청할 수 없어서, 진행 중인 정리 작업은 처음 정리 · 다시 정리다.
     */
    @TestFactory
    fun `정리 중인 저장물의 벡터 작업이 끝날 때의 화면 상태`(): List<DynamicTest> {
        data class Case(
            val reason: JobReason,
            val analyzeActive: Boolean,
            val succeeds: Boolean,
            val expected: ProcessStatus,
        )
        val cases = listOf(
            Case(JobReason.INITIAL, analyzeActive = false, succeeds = true, expected = ProcessStatus.DONE),
            Case(JobReason.INITIAL, analyzeActive = false, succeeds = false, expected = ProcessStatus.FAILED),
            Case(JobReason.INITIAL, analyzeActive = true, succeeds = true, expected = ProcessStatus.DONE),
            Case(JobReason.INITIAL, analyzeActive = true, succeeds = false, expected = ProcessStatus.FAILED),
            Case(JobReason.RETRY, analyzeActive = false, succeeds = true, expected = ProcessStatus.DONE),
            Case(JobReason.RETRY, analyzeActive = false, succeeds = false, expected = ProcessStatus.FAILED),
            Case(JobReason.RETRY, analyzeActive = true, succeeds = true, expected = ProcessStatus.DONE),
            Case(JobReason.RETRY, analyzeActive = true, succeeds = false, expected = ProcessStatus.FAILED),
            Case(JobReason.MEMO_CHANGED, analyzeActive = false, succeeds = true, expected = ProcessStatus.DONE),
            Case(JobReason.MEMO_CHANGED, analyzeActive = false, succeeds = false, expected = ProcessStatus.FAILED),
            Case(JobReason.MEMO_CHANGED, analyzeActive = true, succeeds = true, expected = ProcessStatus.PROCESSING),
            Case(JobReason.MEMO_CHANGED, analyzeActive = true, succeeds = false, expected = ProcessStatus.PROCESSING),
            Case(JobReason.CATEGORY_CHANGED, analyzeActive = false, succeeds = true, expected = ProcessStatus.DONE),
            Case(JobReason.CATEGORY_CHANGED, analyzeActive = false, succeeds = false, expected = ProcessStatus.FAILED),
            Case(
                JobReason.CATEGORY_CHANGED,
                analyzeActive = true,
                succeeds = true,
                expected = ProcessStatus.PROCESSING,
            ),
            Case(
                JobReason.CATEGORY_CHANGED,
                analyzeActive = true,
                succeeds = false,
                expected = ProcessStatus.PROCESSING,
            ),
        )
        return cases.map { case ->
            val analyze = if (case.analyzeActive) "진행 중인 정리 작업 있음" else "진행 중인 정리 작업 없음"
            val result = if (case.succeeds) "성공" else "실패"
            DynamicTest.dynamicTest("${case.reason} · $analyze · $result → ${case.expected}") {
                val item = analyzedItem(summary = "요약", memo = "메모")
                if (case.analyzeActive) {
                    jobs.create(ProcessingJob.create(item.id!!, JobType.ANALYZE, JobReason.RETRY, clock.instant()))
                }
                val job = jobFor(item, case.reason)

                if (case.succeeds) {
                    handler.handle(job).save()
                } else {
                    handler.onFailed(job, JobFailure(LlmError.LLM_UNAVAILABLE.name, retryable = true))
                }

                assertEquals(case.expected, items.findById(item.id!!)!!.processStatus)
            }
        }
    }

    @Test
    fun `다시 정리의 벡터 작업이 대기 중인 메모 벡터 작업에 막혀도 메모 벡터 작업이 정리 완료로 끝낸다`() {
        // 정리 완료 저장물에 메모를 바꿔 벡터 작업이 대기 중일 때 다시 정리가 먼저 끝나, 다시 정리의 벡터 작업이 생기지 않았다.
        val item = analyzedItem(summary = "요약", memo = "메모")
        val memoJob = jobFor(item, JobReason.MEMO_CHANGED)
        val retry = jobs.create(ProcessingJob.create(item.id!!, JobType.ANALYZE, JobReason.RETRY, clock.instant()))!!
        completeJob(retry)
        assertNull(jobs.create(ProcessingJob.create(item.id, JobType.EMBED, JobReason.RETRY, clock.instant())))

        handler.handle(memoJob).save()

        assertEquals(ProcessStatus.DONE, items.findById(item.id)!!.processStatus)
    }

    @Test
    fun `정리가 끝난 저장물의 벡터 만들기가 실패해도 화면 상태는 그대로다`() {
        val item = items.put(savedItem(processStatus = ProcessStatus.DONE, summary = "요약"))

        handler.onFailed(
            jobFor(item, JobReason.MEMO_CHANGED),
            JobFailure(LlmError.LLM_UNAVAILABLE.name, retryable = true),
        )

        assertEquals(ProcessStatus.DONE, items.findById(item.id!!)!!.processStatus)
    }

    private fun analyzedItem(
        summary: String?,
        memo: String? = null,
        version: Long = 1,
        memberId: Long = MEMBER,
    ): SavedItem = items.put(
        savedItem(
            memberId = memberId,
            processStatus = ProcessStatus.PROCESSING,
            summary = summary,
            memo = memo,
            version = version,
        ),
    )

    private fun jobFor(item: SavedItem, reason: JobReason = JobReason.INITIAL): ProcessingJob =
        jobs.create(ProcessingJob.create(item.id!!, JobType.EMBED, reason, clock.instant()))!!

    private fun completeJob(job: ProcessingJob) {
        val attempt = jobs.start(job.id!!, clock.instant(), clock.instant())!!
        jobs.complete(job.id, attempt, clock.instant())
    }

    private fun reagree(memberId: Long) {
        val agreed =
            TermsAgreement(
                TermsType.AI_TRANSFER,
                TermsType.AI_TRANSFER.currentVersion,
                TermsAction.AGREED,
                clock.instant(),
            )
        members.appendTermsAgreements(memberId, listOf(agreed), clock.instant())
    }

    companion object {
        /** 저장물 픽스처의 기본 회원. 모든 약관에 동의했다. */
        private const val MEMBER = 1L
        private const val WITHDRAWN_MEMBER = 2L
    }
}
