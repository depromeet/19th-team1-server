package com.depromeet.checkout.core.chat

import org.junit.jupiter.api.Test
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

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

    @Test
    fun `질문은 앞뒤 공백을 빼고 저장한다`() {
        val question = ChatMessage.question(1, "  회의록 어디 있지?  ", NOW)

        assertEquals("회의록 어디 있지?", question.content)
        assertEquals(ChatMessageRole.USER, question.role)
        assertEquals(ChatMessageStatus.DONE, question.status)
    }

    @Test
    fun `질문은 500자까지다`() {
        ChatMessage.question(1, "가".repeat(ChatMessage.QUESTION_MAX), NOW)
        assertFailsWith<IllegalArgumentException> {
            ChatMessage.question(1, "가".repeat(ChatMessage.QUESTION_MAX + 1), NOW)
        }
    }

    @Test
    fun `질문 길이는 앞뒤 공백을 뺀 뒤 센다`() {
        assertTrue(ChatMessage.isValidQuestion("  ${"가".repeat(ChatMessage.QUESTION_MAX)}  "))
        assertFalse(ChatMessage.isValidQuestion("   "))
        assertFalse(ChatMessage.isValidQuestion("가".repeat(ChatMessage.QUESTION_MAX + 1)))
    }

    @Test
    fun `답변은 비어 있는 GENERATING 으로 시작한다`() {
        val answer = ChatMessage.answer(1, NOW)

        assertEquals(ChatMessageRole.ASSISTANT, answer.role)
        assertEquals(ChatMessageStatus.GENERATING, answer.status)
        assertEquals("", answer.content)
        assertEquals(0, answer.attempt)
    }

    @Test
    fun `한도를 넘은 답변은 LIMIT_EXCEEDED 실패로 만든다`() {
        val answer = ChatMessage.limitExceededAnswer(1, NOW)

        assertEquals(ChatMessageStatus.FAILED, answer.status)
        assertEquals(ChatMessageFailCode.LIMIT_EXCEEDED, answer.failCode)
    }

    @Test
    fun `ERROR 로 실패한 답변을 다시 물으면 시도 번호가 오르고 GENERATING 이 된다`() {
        val failed = message(ChatMessageRole.ASSISTANT, "", ChatMessageStatus.FAILED, ChatMessageFailCode.ERROR)

        val retried = failed.retry(LATER)

        assertEquals(ChatMessageStatus.GENERATING, retried.status)
        assertEquals(null, retried.failCode)
        assertEquals(failed.attempt + 1, retried.attempt)
        assertEquals(LATER, retried.updatedAt)
        assertEquals(failed.createdAt, retried.createdAt)
    }

    @Test
    fun `ERROR 실패가 아닌 답변은 다시 물을 수 없다`() {
        listOf(
            message(ChatMessageRole.ASSISTANT, "", ChatMessageStatus.FAILED, ChatMessageFailCode.LIMIT_EXCEEDED),
            message(ChatMessageRole.ASSISTANT, "답변", ChatMessageStatus.DONE, null),
            message(ChatMessageRole.ASSISTANT, "", ChatMessageStatus.GENERATING, null),
            message(ChatMessageRole.USER, "질문", ChatMessageStatus.DONE, null),
        ).forEach { assertFailsWith<IllegalStateException> { it.retry(LATER) } }
    }

    @Test
    fun `다시 묻기는 대화의 마지막 메시지가 ERROR 실패일 때만 보인다`() {
        val failed = message(
            ChatMessageRole.ASSISTANT,
            "",
            ChatMessageStatus.FAILED,
            ChatMessageFailCode.ERROR,
        ).copy(id = 7)

        assertTrue(failed.isRetryable(lastMessageId = 7))
        assertFalse(failed.isRetryable(lastMessageId = 9))
        assertFalse(failed.copy(failCode = ChatMessageFailCode.LIMIT_EXCEEDED).isRetryable(lastMessageId = 7))
    }

    private fun message(
        role: ChatMessageRole,
        content: String,
        status: ChatMessageStatus,
        failCode: ChatMessageFailCode?,
    ) = ChatMessage(null, 1, role, content, status, failCode, 0, NOW, NOW)

    companion object {
        private val NOW = Instant.parse("2026-11-21T03:00:00Z")
        private val LATER = Instant.parse("2026-11-21T03:01:00Z")
    }
}
