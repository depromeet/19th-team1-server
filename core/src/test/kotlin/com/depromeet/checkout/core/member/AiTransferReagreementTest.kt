package com.depromeet.checkout.core.member

import com.depromeet.checkout.core.item.FakeSavedItemRepository
import com.depromeet.checkout.core.item.ProcessStatus
import com.depromeet.checkout.core.item.itemService
import com.depromeet.checkout.core.item.savedItem
import com.depromeet.checkout.core.job.FakeJobQueue
import com.depromeet.checkout.core.job.FakeProcessingJobRepository
import com.depromeet.checkout.core.job.JobReason
import com.depromeet.checkout.core.job.JobType
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

/** 외부 AI 전송에 다시 동의하면 철회로 정리 전에 멈춘 저장물을 이어서 정리한다(PRD COMMON-03). */
class AiTransferReagreementTest {
    private val members = FakeMemberRepository()
    private val items = FakeSavedItemRepository()
    private val jobs = FakeProcessingJobRepository()
    private val queue = FakeJobQueue()
    private val authService =
        authService(members, itemService(items = items, members = members, jobs = jobs, queue = queue))

    @Test
    fun `철회한 뒤 외부 AI 전송에 다시 동의하면 정리 전 저장물을 이어서 정리한다`() {
        val memberId = members.save(aiTransferWithdrawnMember()).id!!
        val itemId = items.put(savedItem(memberId = memberId, processStatus = ProcessStatus.PENDING)).id!!

        authService.agreeToTerms(memberId, setOf(TermsType.AI_TRANSFER))

        val job = jobs.all().single()
        assertEquals(itemId, job.savedItemId)
        assertEquals(JobType.ANALYZE, job.jobType)
        assertEquals(JobReason.INITIAL, job.reason)
        assertEquals(listOf(job.id), queue.published)
    }

    @Test
    fun `이미 외부 AI 로 보낼 수 있던 회원의 동의는 정리를 다시 넣지 않는다`() {
        val memberId = members.save(agreedMember()).id!!
        items.put(savedItem(memberId = memberId, processStatus = ProcessStatus.PENDING))

        authService.agreeToTerms(memberId, setOf(TermsType.AI_TRANSFER))

        assertEquals(emptyList(), jobs.all())
    }

    @Test
    fun `철회 상태에서 외부 AI 전송이 아닌 약관에만 동의하면 정리를 다시 넣지 않는다`() {
        val memberId = members.save(aiTransferWithdrawnMember()).id!!
        items.put(savedItem(memberId = memberId, processStatus = ProcessStatus.PENDING))

        authService.agreeToTerms(memberId, setOf(TermsType.SERVICE))

        assertEquals(emptyList(), jobs.all())
    }
}
