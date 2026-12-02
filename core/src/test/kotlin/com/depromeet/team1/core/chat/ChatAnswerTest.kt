package com.depromeet.team1.core.chat

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ChatAnswerTest {
    @Test
    fun `관련 저장물은 답변에 쓴 것을 먼저 두고 같은 쪽은 받은 순서를 지킨다`() {
        val answer = ChatAnswer(
            "답변",
            listOf(
                ChatAnswerSource(1, cited = false),
                ChatAnswerSource(2, cited = true),
                ChatAnswerSource(3, cited = true),
            ),
        )

        assertEquals(
            listOf(
                ChatMessageReference(9, 2, 0, cited = true),
                ChatMessageReference(9, 3, 1, cited = true),
                ChatMessageReference(9, 1, 2, cited = false),
            ),
            answer.toReferences(9),
        )
    }

    @Test
    fun `같은 저장물을 두 번 줄 수 없다`() {
        assertFailsWith<IllegalArgumentException> {
            ChatAnswer("답변", listOf(ChatAnswerSource(1, cited = true), ChatAnswerSource(1, cited = false)))
        }
    }
}
