package com.depromeet.checkout.infra.storage.postgresql.item

import com.depromeet.checkout.core.common.error.AppException
import com.depromeet.checkout.core.item.CollectLevel
import com.depromeet.checkout.core.item.ItemError
import com.depromeet.checkout.core.item.ItemLimitSettings
import com.depromeet.checkout.core.item.ItemSaveOutcome
import com.depromeet.checkout.core.item.ItemWriteService
import com.depromeet.checkout.core.item.Platform
import com.depromeet.checkout.core.item.ProcessStatus
import com.depromeet.checkout.core.item.SavedItem
import com.depromeet.checkout.core.item.SavedItemInsertResult
import com.depromeet.checkout.core.item.SavedItemRepository
import com.depromeet.checkout.core.job.ProcessingJobRepository
import com.depromeet.checkout.core.member.Member
import com.depromeet.checkout.core.member.MemberRepository
import com.depromeet.checkout.core.member.TermsType
import com.depromeet.checkout.infra.storage.postgresql.StorageTest
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.transaction.support.TransactionTemplate
import java.util.Optional
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals

/**
 * 링크 저장(I-1)이 실제 DB 에서 동시 요청을 막는지. 저장소 테스트에는 core 서비스가 올라오지 않아
 * [ItemWriteService] 를 직접 만들고, 서비스의 `@Transactional` 대신 [TransactionTemplate] 으로 트랜잭션을 연다.
 */
class ItemSaveStorageTest : StorageTest() {
    @Autowired
    private lateinit var memberRepository: MemberRepository

    @Autowired
    private lateinit var savedItemRepository: SavedItemRepository

    @Autowired
    private lateinit var jobRepository: ProcessingJobRepository

    @Autowired
    private lateinit var transactionTemplate: TransactionTemplate

    private val writeService by lazy {
        ItemWriteService(
            memberRepository,
            savedItemRepository,
            jobRepository,
            ItemLimitSettings(saveDaily = LIMIT, retryDaily = 5, reclassifyDaily = 5),
        )
    }

    @Test
    fun `같은 회원이 동시에 한도보다 많이 보내도 한도만큼만 저장한다`() {
        val memberId = agreedMember()

        val results = concurrently(LIMIT + 3) { i -> save(memberId, "https://example.com/$i") }

        assertEquals(LIMIT, results.count { it is ItemSaveOutcome.Saved })
        assertEquals(3, results.count { it is ItemError })
        assertEquals(LIMIT.toLong(), countItems(memberId))
    }

    @Test
    fun `같은 링크를 동시에 보내도 저장물은 하나만 생기고 나머지는 이미 저장한 링크다`() {
        val memberId = agreedMember()

        val results = concurrently(4) { save(memberId, "https://example.com/a") }

        assertEquals(1, results.count { it is ItemSaveOutcome.Saved })
        assertEquals(3, results.count { it is ItemSaveOutcome.AlreadySaved })
        assertEquals(1, countItems(memberId))
        assertEquals(1, countJobs(memberId))
    }

    @Test
    fun `같은 메모를 동시에 보내도 version 은 한 번만 오르고 임베딩 작업은 하나다`() {
        val memberId = agreedMember()
        val itemId = (savedItemRepository.insert(newItem(memberId)) as SavedItemInsertResult.Inserted).id
        savedItemRepository.updateProcessStatus(itemId, ProcessStatus.DONE, null, NOW)

        val jobIds = concurrently(4) { Optional.ofNullable(changeMemo(itemId, "새 메모")) }

        assertEquals(1, jobIds.count { (it as Optional<*>).isPresent })
        val item = savedItemRepository.findById(itemId)!!
        assertEquals("새 메모", item.memo)
        assertEquals(1, item.version)
        assertEquals(1, countJobs(memberId))
    }

    private fun changeMemo(itemId: Long, memo: String?): Long? =
        transactionTemplate.execute { writeService.changeMemo(itemId, memo, NOW) }

    private fun newItem(memberId: Long) = SavedItem.create(
        memberId = memberId,
        originalUrl = "https://example.com/memo",
        normalizedUrl = "https://example.com/memo",
        normalizedUrlHash = "b".repeat(64),
        platform = Platform.OTHER,
        collectLevel = CollectLevel.AUTO,
        memo = null,
        now = NOW,
    )

    /** 저장 결과나 에러 코드. */
    private fun save(memberId: Long, url: String): Any = try {
        transactionTemplate.execute { writeService.save(memberId, url, null, NOW) }!!
    } catch (e: AppException) {
        e.errorCode
    }

    private fun concurrently(count: Int, task: (Int) -> Any): List<Any> {
        val ready = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(count)
        return try {
            val futures = (1..count).map { i ->
                executor.submit(
                    Callable {
                        ready.await()
                        task(i)
                    },
                )
            }
            ready.countDown()
            futures.map {
                try {
                    it.get(20, TimeUnit.SECONDS)
                } catch (e: ExecutionException) {
                    throw e.cause!!
                }
            }
        } finally {
            executor.shutdownNow()
        }
    }

    private fun agreedMember(): Long {
        val member = memberRepository.save(Member.create("회원", null, NOW))
        val required = TermsType.entries.filter { it.required }.toSet()
        memberRepository.appendTermsAgreements(member.id!!, member.newTermsAgreements(required, NOW), NOW)
        return member.id!!
    }

    private fun countItems(memberId: Long): Long =
        jdbcTemplate.queryForObject("select count(*) from saved_item where member_id = ?", Long::class.java, memberId)!!

    private fun countJobs(memberId: Long): Long = jdbcTemplate.queryForObject(
        "select count(*) from processing_job j join saved_item s on s.id = j.saved_item_id where s.member_id = ?",
        Long::class.java,
        memberId,
    )!!

    companion object {
        private const val LIMIT = 3
    }
}
