package com.depromeet.team1.infra.external.chat

import com.depromeet.team1.core.chat.ChatAnswerSource
import com.depromeet.team1.infra.storage.postgresql.StorageTest
import org.junit.jupiter.api.Test
import java.sql.Timestamp
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TemporaryChatAnswererTest : StorageTest() {
    private val answerer: TemporaryChatAnswerer by lazy { TemporaryChatAnswerer(jdbcTemplate) }

    @Test
    fun `회원의 최근 저장물 두 개를 답변에 쓴 것 하나와 관련 자료 하나로 준다`() {
        val oldest = insertItem(memberId = 1, hash = "a", secondsAfter = 0)
        val middle = insertItem(memberId = 1, hash = "b", secondsAfter = 10)
        val newest = insertItem(memberId = 1, hash = "c", secondsAfter = 20)
        val deleted = insertItem(memberId = 1, hash = "d", secondsAfter = 30)
        jdbcTemplate.update("update saved_item set deleted_at = ? where id = ?", Timestamp.from(NOW), deleted)
        insertItem(memberId = 2, hash = "e", secondsAfter = 40)

        val answer = answerer.answer(1, "회의록 어디 있지?")

        assertTrue(answer.content.startsWith("(임시 답변)"))
        assertEquals(
            listOf(ChatAnswerSource(newest, cited = true), ChatAnswerSource(middle, cited = false)),
            answer.sources,
        )
        assertTrue(oldest !in answer.sources.map { it.savedItemId })
    }

    @Test
    fun `저장물이 없으면 관련 저장물 없이 찾지 못했다고 답한다`() {
        val answer = answerer.answer(1, "질문")

        assertTrue(answer.content.startsWith("(임시 답변)"))
        assertEquals(emptyList(), answer.sources)
    }

    private fun insertItem(memberId: Long, hash: String, secondsAfter: Long): Long = jdbcTemplate.queryForObject(
        """
        insert into saved_item (
            member_id, original_url, normalized_url, normalized_url_hash, platform, collect_level,
            process_status, version, created_at, updated_at
        ) values (?, ?, ?, ?, 'OTHER', 'AUTO', 'DONE', 0, ?, ?) returning id
        """,
        Long::class.java,
        memberId,
        "https://example.com/$hash",
        "https://example.com/$hash",
        hash.repeat(64),
        Timestamp.from(NOW.plusSeconds(secondsAfter)),
        Timestamp.from(NOW.plusSeconds(secondsAfter)),
    )!!
}
