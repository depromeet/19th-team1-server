package com.depromeet.checkout.infra.storage.postgresql.chat

import com.depromeet.checkout.core.chat.Chat
import com.depromeet.checkout.core.chat.ChatMessage
import com.depromeet.checkout.core.chat.ChatMessageFailCode
import com.depromeet.checkout.core.chat.ChatMessageReference
import com.depromeet.checkout.core.chat.ChatMessageRepository
import com.depromeet.checkout.core.chat.ChatMessageRole
import com.depromeet.checkout.core.chat.ChatMessageStatus
import com.depromeet.checkout.core.chat.ChatRepository
import com.depromeet.checkout.infra.storage.postgresql.StorageTest
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.dao.DataIntegrityViolationException
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull

class JpaChatRepositoryTest : StorageTest() {
    @Autowired
    private lateinit var chatRepository: ChatRepository

    @Autowired
    private lateinit var messageRepository: ChatMessageRepository

    @Test
    fun `저장한 대화를 ID 로 조회한다`() {
        val saved = chatRepository.save(Chat.create(1, NOW))

        assertEquals(saved, chatRepository.findById(assertNotNull(saved.id)))
    }

    @Test
    fun `같은 회원에게 지우지 않은 대화를 두 개 만들 수 없다`() {
        chatRepository.save(Chat.create(1, NOW))

        assertFailsWith<DataIntegrityViolationException> { chatRepository.save(Chat.create(1, NOW)) }
    }

    @Test
    fun `지운 대화는 같은 회원에게 여러 개 있어도 된다`() {
        chatRepository.save(Chat.create(1, NOW).copy(deletedAt = NOW))
        chatRepository.save(Chat.create(1, NOW).copy(deletedAt = NOW))

        val active = chatRepository.save(Chat.create(1, NOW))

        assertNotNull(active.id)
        assertEquals(3, jdbcTemplate.queryForObject("select count(*) from chat where member_id = 1", Int::class.java))
    }

    @Test
    fun `대화의 메시지를 저장한 순서대로 조회한다`() {
        val chatId = chatRepository.save(Chat.create(1, NOW)).id!!
        val question = messageRepository.save(message(chatId, ChatMessageRole.USER, "카페 어디 저장했지?"))
        val answer = messageRepository.save(message(chatId, ChatMessageRole.ASSISTANT, "성수 카페가 있어요"))

        val messages = messageRepository.findByChatId(chatId)

        assertEquals(listOf(question, answer), messages)
    }

    @Test
    fun `실패 사유와 시도 번호와 수정 시각을 저장하고 읽는다`() {
        val chatId = chatRepository.save(Chat.create(1, NOW)).id!!
        val failed = ChatMessage(
            id = null,
            chatId = chatId,
            role = ChatMessageRole.ASSISTANT,
            content = "",
            status = ChatMessageStatus.FAILED,
            failCode = ChatMessageFailCode.LIMIT_EXCEEDED,
            attempt = 2,
            createdAt = NOW,
            updatedAt = NOW.plusSeconds(30),
        )

        val saved = messageRepository.save(failed)

        assertEquals(saved, messageRepository.findById(saved.id!!))
        assertEquals(failed.copy(id = saved.id), saved)
    }

    @Test
    fun `같은 대화에 만드는 중인 답변을 두 개 넣을 수 없다`() {
        val chatId = chatRepository.save(Chat.create(1, NOW)).id!!
        messageRepository.save(generating(chatId))

        assertFailsWith<DataIntegrityViolationException> { messageRepository.save(generating(chatId)) }
    }

    @Test
    fun `다른 대화에는 만드는 중인 답변이 따로 있어도 된다`() {
        val first = chatRepository.save(Chat.create(1, NOW)).id!!
        val second = chatRepository.save(Chat.create(2, NOW)).id!!
        messageRepository.save(generating(first))

        val other = messageRepository.save(generating(second))

        assertNotNull(other.id)
    }

    @Test
    fun `답변의 관련 저장물을 순서대로 조회하고 쓴 것인지 함께 읽는다`() {
        val chatId = chatRepository.save(Chat.create(1, NOW)).id!!
        val answerId = messageRepository.save(message(chatId, ChatMessageRole.ASSISTANT, "답변")).id!!
        messageRepository.saveReferences(
            listOf(
                ChatMessageReference(answerId, 20, 1, cited = false),
                ChatMessageReference(answerId, 10, 0, cited = true),
            ),
        )

        val references = messageRepository.findReferences(answerId)

        assertEquals(
            listOf(
                ChatMessageReference(answerId, 10, 0, cited = true),
                ChatMessageReference(answerId, 20, 1, cited = false),
            ),
            references,
        )
    }

    @Test
    fun `쓴 것인지 주지 않은 관련 저장물은 쓰지 않은 것으로 들어간다`() {
        val chatId = chatRepository.save(Chat.create(1, NOW)).id!!
        val answerId = messageRepository.save(message(chatId, ChatMessageRole.ASSISTANT, "답변")).id!!

        jdbcTemplate.update(
            "insert into chat_message_reference (chat_message_id, saved_item_id, sort_order) values (?, 30, 0)",
            answerId,
        )

        assertFalse(messageRepository.findReferences(answerId).single().cited)
    }

    private fun message(chatId: Long, role: ChatMessageRole, content: String) =
        ChatMessage(null, chatId, role, content, ChatMessageStatus.DONE, null, 0, NOW, NOW)

    private fun generating(chatId: Long) =
        ChatMessage(null, chatId, ChatMessageRole.ASSISTANT, "", ChatMessageStatus.GENERATING, null, 1, NOW, NOW)
}
