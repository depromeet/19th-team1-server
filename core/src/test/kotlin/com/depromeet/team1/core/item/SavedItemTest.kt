package com.depromeet.team1.core.item

import org.junit.jupiter.api.Test
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SavedItemTest {
    @Test
    fun `새 저장물은 처리 대기 상태이고 분석 결과가 비어 있다`() {
        val item = newItem()

        assertEquals(ProcessStatus.PENDING, item.processStatus)
        assertEquals(0, item.version)
        assertNull(item.category)
    }

    @Test
    fun `URL 해시가 16진수 64자가 아니면 만들 수 없다`() {
        assertFailsWith<IllegalArgumentException> { newItem(hash = "abc") }
    }

    @Test
    fun `메모가 200자를 넘으면 만들 수 없다`() {
        assertFailsWith<IllegalArgumentException> { newItem(memo = "가".repeat(201)) }
    }

    @Test
    fun `카테고리 없이 카테고리 출처만 있을 수 없다`() {
        assertFailsWith<IllegalArgumentException> { newItem().copy(categorySource = CategorySource.AI) }
    }

    @Test
    fun `제목이 500자를 넘는 분석 결과는 만들 수 없다`() {
        assertFailsWith<IllegalArgumentException> {
            AnalysisResult("가".repeat(501), null, Platform.OTHER, CollectLevel.AUTO, null, null, null, null, null)
        }
    }

    @Test
    fun `주제어가 50자를 넘으면 만들 수 없다`() {
        assertFailsWith<IllegalArgumentException> { SavedItemKeyword(1, "가".repeat(51), 0, NOW) }
    }

    @Test
    fun `임베딩 차원은 벡터 길이다`() {
        val embedding = SavedItemEmbedding(1, 1, floatArrayOf(1f, 2f), "model", 0, NOW)

        assertEquals(2, embedding.dimension)
    }

    @Test
    fun `정리 완료 · 정리 실패 저장물만 카테고리를 고를 수 있다`() {
        val choosable = ProcessStatus.entries.filter { newItem().copy(processStatus = it).canChooseCategory() }

        assertEquals(listOf(ProcessStatus.DONE, ProcessStatus.FAILED), choosable)
    }

    @Test
    fun `정리 완료 · 정리 실패 저장물만 메모를 쓸 수 있다`() {
        val editable = ProcessStatus.entries.filter { newItem().copy(processStatus = it).canEditMemo() }

        assertEquals(listOf(ProcessStatus.DONE, ProcessStatus.FAILED), editable)
    }

    private fun newItem(hash: String = "0".repeat(64), memo: String? = null) = SavedItem.create(
        memberId = 1,
        originalUrl = "https://example.com",
        normalizedUrl = "https://example.com",
        normalizedUrlHash = hash,
        platform = Platform.OTHER,
        collectLevel = CollectLevel.LINK_MEMO,
        memo = memo,
        now = NOW,
    )

    @Test
    fun `정리 전 정리 중 저장물은 카테고리와 관계없이 가져오기 전체 목록에 남는다`() {
        val items = listOf(ProcessStatus.PENDING, ProcessStatus.PROCESSING).flatMap { status ->
            listOf(savedItem(processStatus = status, category = null), savedItem(processStatus = status))
        }

        assertTrue(items.all { it.isInImportList(ImportFilter.ALL) })
    }

    @Test
    fun `카테고리가 없는 정리 실패 · 정리 완료 저장물은 가져오기 전체 목록에 남는다`() {
        val failed =
            savedItem(processStatus = ProcessStatus.FAILED, failCode = ItemFailReason.TEMPORARY, category = null)
        val unclassified = savedItem(processStatus = ProcessStatus.DONE, category = null)

        assertTrue(failed.isInImportList(ImportFilter.ALL))
        assertTrue(unclassified.isInImportList(ImportFilter.ALL))
    }

    @Test
    fun `정리가 끝났거나 실패했어도 카테고리가 생기면 가져오기 두 목록에서 빠진다`() {
        val classified = savedItem(processStatus = ProcessStatus.DONE, categorySource = CategorySource.AI)
        val chosenOnFailed = savedItem(
            processStatus = ProcessStatus.FAILED,
            failCode = ItemFailReason.TEMPORARY,
            categorySource = CategorySource.USER,
        )

        for (item in listOf(classified, chosenOnFailed)) {
            assertFalse(item.isInImportList(ImportFilter.ALL))
            assertFalse(item.isInImportList(ImportFilter.UNCLASSIFIED))
        }
    }

    @Test
    fun `가져오기 미분류 목록은 정리가 끝났고 카테고리가 없는 저장물만이다`() {
        val unclassified = savedItem(processStatus = ProcessStatus.DONE, category = null)
        val others = listOf(
            savedItem(processStatus = ProcessStatus.PENDING, category = null),
            savedItem(processStatus = ProcessStatus.PROCESSING, category = null),
            savedItem(processStatus = ProcessStatus.FAILED, failCode = ItemFailReason.TEMPORARY, category = null),
        )

        assertTrue(unclassified.isInImportList(ImportFilter.UNCLASSIFIED))
        assertTrue(others.none { it.isInImportList(ImportFilter.UNCLASSIFIED) })
    }

    @Test
    fun `컬렉션에는 정리 완료 저장물과 카테고리를 고른 정리 실패 저장물이 들어간다`() {
        val done = savedItem(processStatus = ProcessStatus.DONE, category = null)
        val chosenOnFailed = savedItem(
            processStatus = ProcessStatus.FAILED,
            failCode = ItemFailReason.TEMPORARY,
            categorySource = CategorySource.USER,
        )

        assertTrue(done.isInCollection())
        assertTrue(chosenOnFailed.isInCollection())
    }

    @Test
    fun `정리 전 · 정리 중 · 카테고리가 없는 정리 실패 저장물은 컬렉션에 들어가지 않는다`() {
        val items = listOf(
            savedItem(processStatus = ProcessStatus.PENDING),
            savedItem(processStatus = ProcessStatus.PROCESSING),
            savedItem(processStatus = ProcessStatus.FAILED, failCode = ItemFailReason.TEMPORARY, category = null),
        )

        assertTrue(items.none { it.isInCollection() })
    }

    companion object {
        private val NOW = Instant.parse("2026-11-21T03:00:00Z")
    }
}
