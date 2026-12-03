package com.depromeet.team1.core.item

import com.depromeet.team1.core.common.KoreanDay
import com.depromeet.team1.core.common.error.AppException
import com.depromeet.team1.core.job.JobReason
import com.depromeet.team1.core.job.JobType
import com.depromeet.team1.core.job.ProcessingJob
import com.depromeet.team1.core.job.ProcessingJobRepository
import com.depromeet.team1.core.member.AuthError
import com.depromeet.team1.core.member.MemberRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant

/**
 * 저장물과 첫 정리 작업을 한 트랜잭션으로 만든다. [ItemService] 와 따로 둔 것은 작업 발행을 커밋 뒤에 하기 위해서다.
 * 같은 회원의 저장은 회원 행의 잠금(`for update`)으로 차례대로 처리해, 동시에 와도 하루 한도를 넘지 않는다.
 */
@Service
class ItemWriteService(
    private val memberRepository: MemberRepository,
    private val savedItemRepository: SavedItemRepository,
    private val jobRepository: ProcessingJobRepository,
    private val settings: ItemLimitSettings,
) {
    /** 판정 순서: 약관 동의(403) → 입력값(400) → 이미 저장한 링크(200) → 하루 한도(429) → 저장(201). */
    @Transactional
    fun save(memberId: Long, url: String?, memo: String?, now: Instant): ItemSaveOutcome {
        requireTermsAgreed(memberId)
        val link = SavedLink.of(SaveInput.extractUrl(url))
        val itemMemo = SaveInput.memo(memo)

        val used = savedItemRepository.countCreatedSince(memberId, KoreanDay.start(now)).toInt()
        savedItemRepository.findActiveByUrlHash(memberId, link.normalizedUrlHash)
            ?.let { return ItemSaveOutcome.AlreadySaved(it, used) }
        if (used >= settings.saveDaily) {
            throw AppException(ItemError.ITEM_SAVE_LIMIT_EXCEEDED, "memberId=$memberId used=$used")
        }

        val item = SavedItem.create(
            memberId = memberId,
            originalUrl = link.originalUrl,
            normalizedUrl = link.normalizedUrl,
            normalizedUrlHash = link.normalizedUrlHash,
            platform = link.platform,
            collectLevel = link.collectLevel,
            memo = itemMemo,
            now = now,
            title = link.title,
            videoStartSeconds = link.videoStartSeconds,
        )
        val itemId = when (val inserted = savedItemRepository.insert(item)) {
            is SavedItemInsertResult.Inserted -> inserted.id
            // 회원 행을 잠가 같은 회원의 저장은 겹치지 않는다. 그래도 겹쳤다면 먼저 저장된 것을 준다.
            is SavedItemInsertResult.AlreadySaved ->
                return ItemSaveOutcome.AlreadySaved(checkNotNull(savedItemRepository.findById(inserted.id)), used)
        }
        val job =
            checkNotNull(jobRepository.create(ProcessingJob.create(itemId, JobType.ANALYZE, JobReason.INITIAL, now))) {
                "새 저장물에 진행 중인 작업이 있다 itemId=$itemId"
            }
        return ItemSaveOutcome.Saved(checkNotNull(savedItemRepository.findById(itemId)), job.id!!, used + 1)
    }

    /** 필수 약관 동의가 남은 회원은 외부 AI 로 보내는 저장을 할 수 없다. 동의 철회 검사는 E2-5 가 여기에 더한다. */
    private fun requireTermsAgreed(memberId: Long) {
        val member = memberRepository.lockById(memberId)
            ?: throw AppException(AuthError.AUTH_UNAUTHORIZED, "memberId=$memberId")
        val missing = member.missingRequiredTerms()
        if (missing.isNotEmpty()) {
            throw AppException(AuthError.AUTH_TERMS_AGREEMENT_REQUIRED, "memberId=$memberId missing=$missing")
        }
    }
}
