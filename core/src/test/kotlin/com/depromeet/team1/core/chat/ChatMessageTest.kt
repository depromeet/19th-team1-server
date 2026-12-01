package com.depromeet.team1.core.chat

import org.junit.jupiter.api.Test
import java.time.Instant
import kotlin.test.assertFailsWith

class ChatMessageTest {
    @Test
    fun `사용자 메시지는 DONE 이 아닐 수 없다`() {
        assertFailsWith<IllegalArgumentException> {
            message(ChatMessageRole.USER, "질문", ChatMessageStatus.GENERATING, null)
        }
    }

    @Test
    fun `답변은 생성 중에 내용이 비어 있어도 된다`() {
        message(ChatMessageRole.ASSISTANT, "", ChatMessageStatus.GENERATING, null)
    }

    @Test
    fun `실패한 답변만 실패 사유가 있다`() {
        assertFailsWith<IllegalArgumentException> {
            message(ChatMessageRole.ASSISTANT, "", ChatMessageStatus.FAILED, null)
        }
        assertFailsWith<IllegalArgumentException> {
            message(ChatMessageRole.ASSISTANT, "답변", ChatMessageStatus.DONE, ChatMessageFailCode.ERROR)
        }
        message(ChatMessageRole.ASSISTANT, "", ChatMessageStatus.FAILED, ChatMessageFailCode.LIMIT_EXCEEDED)
    }

    private fun message(
        role: ChatMessageRole,
        content: String,
        status: ChatMessageStatus,
        failCode: ChatMessageFailCode?,
    ) = ChatMessage(null, 1, role, content, status, failCode, 0, NOW, NOW)

    companion object {
        private val NOW = Instant.parse("2026-11-21T03:00:00Z")
    }
}
