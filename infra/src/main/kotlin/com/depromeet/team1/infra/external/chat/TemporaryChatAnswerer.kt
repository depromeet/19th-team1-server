package com.depromeet.team1.infra.external.chat

import com.depromeet.team1.core.chat.ChatAnswer
import com.depromeet.team1.core.chat.ChatAnswerSource
import com.depromeet.team1.core.chat.ChatAnswerer
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Component

/**
 * 검색 · 답변 생성(E6-2 · E6-4) 전까지 쓰는 임시 답변기. LLM 을 부르지 않는다.
 * 회원의 최근 저장물 최대 2개를 관련 저장물로 주고(첫째는 답변에 쓴 것, 둘째는 관련 자료), 글 앞에 "(임시 답변)"을 붙인다.
 * E6-4 에서 실제 구현으로 바꾸면서 지운다.
 */
@Component
class TemporaryChatAnswerer(private val jdbcTemplate: JdbcTemplate) : ChatAnswerer {
    override fun answer(memberId: Long, question: String): ChatAnswer {
        val recent = jdbcTemplate.queryForList(
            """
            select id from saved_item
            where member_id = ? and deleted_at is null
            order by created_at desc, id desc
            limit 2
            """,
            Long::class.java,
            memberId,
        )
        if (recent.isEmpty()) return ChatAnswer("$PREFIX 저장한 정보에서 찾지 못했어요.", emptyList())
        return ChatAnswer(
            "$PREFIX 최근 저장한 정보를 보여 드려요.",
            recent.mapIndexed { index, id -> ChatAnswerSource(id!!, cited = index == 0) },
        )
    }

    companion object {
        private const val PREFIX = "(임시 답변)"
    }
}
