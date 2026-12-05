package com.depromeet.checkout.infra.storage.postgresql.job

import com.depromeet.checkout.core.item.CollectLevel
import com.depromeet.checkout.core.item.Platform
import com.depromeet.checkout.core.item.SavedItem
import com.depromeet.checkout.core.item.SavedItemRepository
import com.depromeet.checkout.core.job.JobReason
import com.depromeet.checkout.core.job.JobType
import com.depromeet.checkout.core.job.ProcessingJob
import com.depromeet.checkout.core.job.ProcessingJobRepository
import com.depromeet.checkout.infra.storage.postgresql.StorageTest
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.time.Instant
import kotlin.test.assertEquals

/** 다시 정리(I-3) 작업 조회: 오늘 다시 정리 요청 수, 마지막으로 실패한 처음 정리 · 다시 정리 작업(정리 · 벡터)이 끝난 시각. 다시 정리 작업은 `ANALYZE` · `RETRY` 다. */
class JpaProcessingJobRetryTest : StorageTest() {
    @Autowired
    private lateinit var jobRepository: ProcessingJobRepository

    @Autowired
    private lateinit var savedItemRepository: SavedItemRepository

    private var sequence = 0

    @Test
    fun `오늘 다시 정리 요청 수는 끝난 작업과 지운 저장물까지 그 회원 것만 센다`() {
        val first = item()
        val deleted = item()
        failed(create(first, JobReason.RETRY), NOW)
        create(first, JobReason.RETRY)
        create(deleted, JobReason.RETRY)
        savedItemRepository.delete(deleted, NOW)
        create(item(), JobReason.RETRY, at = TODAY_START.minusSeconds(1))
        create(item(), JobReason.INITIAL)
        create(item(), JobReason.CATEGORY_CHANGED)
        create(item(memberId = OTHER_MEMBER), JobReason.RETRY)

        val count = jobRepository.countRetrySince(MEMBER, TODAY_START)

        assertEquals(3, count)
    }

    @Test
    fun `저장물마다 마지막으로 실패한 처음 정리 · 다시 정리 작업이 끝난 시각을 준다`() {
        val retried = item()
        val once = item()
        failed(create(retried, JobReason.INITIAL), EARLIER)
        failed(create(retried, JobReason.RETRY), NOW)
        failed(create(once, JobReason.INITIAL), EARLIER)

        val failedAt = jobRepository.findLatestProcessingFailedAt(listOf(retried, once))

        assertEquals(mapOf(retried to NOW, once to EARLIER), failedAt)
    }

    @Test
    fun `정리를 마무리할 벡터 작업의 실패도 실패한 시각이다`() {
        val itemId = item()
        failed(create(itemId, JobReason.INITIAL), EARLIER)
        failed(create(itemId, JobReason.INITIAL, type = JobType.EMBED), NOW)

        assertEquals(mapOf(itemId to NOW), jobRepository.findLatestProcessingFailedAt(listOf(itemId)))
    }

    @Test
    fun `메모 변경 벡터 작업의 실패는 보지 않는다`() {
        val itemId = item()
        failed(create(itemId, JobReason.MEMO_CHANGED, type = JobType.EMBED), NOW)

        assertEquals(emptyMap(), jobRepository.findLatestProcessingFailedAt(listOf(itemId)))
    }

    @Test
    fun `실패하지 않은 작업과 재분류 작업의 실패는 보지 않는다`() {
        val running = item()
        val reclassifyFailed = item()
        create(running, JobReason.INITIAL)
        failed(create(reclassifyFailed, JobReason.CATEGORY_CHANGED), NOW)

        assertEquals(emptyMap(), jobRepository.findLatestProcessingFailedAt(listOf(running, reclassifyFailed)))
    }

    @Test
    fun `저장물을 하나도 주지 않으면 실패한 시각도 없다`() {
        assertEquals(emptyMap(), jobRepository.findLatestProcessingFailedAt(emptyList()))
    }

    private fun create(
        savedItemId: Long,
        reason: JobReason,
        at: Instant = NOW,
        type: JobType = JobType.ANALYZE,
    ): ProcessingJob = jobRepository.create(ProcessingJob.create(savedItemId, type, reason, at))!!

    private fun failed(job: ProcessingJob, at: Instant) {
        jobRepository.failUnfinished(job.id!!, "TEST", null, at)
    }

    private fun item(memberId: Long = MEMBER): Long {
        val number = ++sequence
        return savedItemRepository.insert(
            SavedItem.create(
                memberId = memberId,
                originalUrl = "https://blog.example.com/retry/$number",
                normalizedUrl = "https://blog.example.com/retry/$number",
                normalizedUrlHash = number.toString(16).padStart(64, '0'),
                platform = Platform.BLOG,
                collectLevel = CollectLevel.AUTO,
                memo = null,
                now = NOW,
            ),
        ).id
    }

    companion object {
        private const val MEMBER = 1L
        private const val OTHER_MEMBER = 2L

        /** [NOW](2026-11-21T03:00Z)의 한국 시간 하루 시작. */
        private val TODAY_START: Instant = Instant.parse("2026-11-20T15:00:00Z")
        private val EARLIER: Instant = Instant.parse("2026-11-20T01:00:00Z")
    }
}
