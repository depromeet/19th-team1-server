package com.depromeet.checkout.core.item

import com.depromeet.checkout.core.common.FixedClock
import com.depromeet.checkout.core.job.FakeJobQueue
import com.depromeet.checkout.core.job.FakeProcessingJobRepository
import com.depromeet.checkout.core.job.JobReason
import com.depromeet.checkout.core.job.JobType
import com.depromeet.checkout.core.job.ProcessingJob
import org.junit.jupiter.api.Test
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** 저장물을 정리 작업에 다시 넣기와, 다시 동의했을 때 정리 전 저장물 이어 가기(PRD COMMON-03). */
class ItemProcessingResumeTest {
    private val items = FakeSavedItemRepository()
    private val jobs = FakeProcessingJobRepository()
    private val queue = FakeJobQueue()
    private val service = itemService(items = items, jobs = jobs, queue = queue, clock = FixedClock(NOW))

    @Test
    fun `정리 작업을 만들어 발행한다`() {
        val itemId = items.put(savedItem(memberId = MEMBER_ID, processStatus = ProcessStatus.FAILED)).id!!

        val jobId = service.enqueueAnalyze(itemId, JobReason.RETRY)

        val job = jobs.findById(jobId!!)!!
        assertEquals(itemId, job.savedItemId)
        assertEquals(JobType.ANALYZE, job.jobType)
        assertEquals(JobReason.RETRY, job.reason)
        assertEquals(listOf(jobId), queue.published)
    }

    @Test
    fun `진행 중인 정리 작업이 있으면 만들지도 발행하지도 않는다`() {
        val itemId = items.put(savedItem(memberId = MEMBER_ID, processStatus = ProcessStatus.PENDING)).id!!
        jobs.create(ProcessingJob.create(itemId, JobType.ANALYZE, JobReason.INITIAL, NOW))

        val jobId = service.enqueueAnalyze(itemId, JobReason.INITIAL)

        assertNull(jobId)
        assertEquals(1, jobs.all().size)
        assertEquals(emptyList(), queue.published)
    }

    @Test
    fun `이어 가기는 회원의 지우지 않은 정리 전 저장물마다 처음 정리 작업을 넣는다`() {
        val pending = listOf(1, 2).map {
            items.put(
                savedItem(
                    memberId = MEMBER_ID,
                    originalUrl = "https://a.example.com/$it",
                    processStatus = ProcessStatus.PENDING,
                ),
            ).id!!
        }
        ProcessStatus.entries.filter { it != ProcessStatus.PENDING }.forEach {
            items.put(savedItem(memberId = MEMBER_ID, originalUrl = "https://b.example.com/$it", processStatus = it))
        }
        items.put(
            savedItem(
                memberId = MEMBER_ID,
                originalUrl = "https://c.example.com",
                processStatus = ProcessStatus.PENDING,
                deletedAt = NOW,
            ),
        )
        items.put(
            savedItem(
                memberId = OTHER_ID,
                originalUrl = "https://d.example.com",
                processStatus = ProcessStatus.PENDING,
            ),
        )

        val resumed = service.resumePendingItems(MEMBER_ID)

        assertEquals(2, resumed)
        assertEquals(pending, jobs.all().map { it.savedItemId })
        assertEquals(listOf(JobReason.INITIAL), jobs.all().map { it.reason }.distinct())
        assertEquals(jobs.all().map { it.id }, queue.published)
    }

    @Test
    fun `이어 가기는 이미 정리 작업이 진행 중인 저장물을 세지 않는다`() {
        val itemId = items.put(savedItem(memberId = MEMBER_ID, processStatus = ProcessStatus.PENDING)).id!!
        jobs.create(ProcessingJob.create(itemId, JobType.ANALYZE, JobReason.INITIAL, NOW))

        val resumed = service.resumePendingItems(MEMBER_ID)

        assertEquals(0, resumed)
        assertEquals(emptyList(), queue.published)
    }

    companion object {
        private val NOW = Instant.parse("2026-12-12T03:00:00Z")
        private const val MEMBER_ID = 1L
        private const val OTHER_ID = 2L
    }
}
