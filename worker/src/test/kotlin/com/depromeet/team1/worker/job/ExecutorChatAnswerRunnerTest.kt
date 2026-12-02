package com.depromeet.team1.worker.job

import com.depromeet.team1.core.chat.Chat
import com.depromeet.team1.core.chat.ChatAnswer
import com.depromeet.team1.core.chat.ChatAnswerService
import com.depromeet.team1.core.chat.ChatAnswerer
import com.depromeet.team1.core.chat.ChatMessage
import com.depromeet.team1.core.chat.ChatMessageStatus
import com.depromeet.team1.core.chat.FakeChatMessageRepository
import com.depromeet.team1.core.chat.FakeChatRepository
import com.depromeet.team1.core.common.FixedClock
import com.depromeet.team1.core.common.awaitUntil
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals

class ExecutorChatAnswerRunnerTest {
    private val clock = FixedClock(Instant.parse("2026-12-12T00:00:00Z"))
    private val chatRepository = FakeChatRepository()
    private val messageRepository = FakeChatMessageRepository(chatRepository, clock)
    private val release = CountDownLatch(1)
    private val asked = CopyOnWriteArrayList<String>()
    private val blockingAnswerer = object : ChatAnswerer {
        override fun answer(memberId: Long, question: String): ChatAnswer {
            asked += question
            release.await(5, TimeUnit.SECONDS)
            return ChatAnswer("답변", emptyList())
        }
    }
    private val runner = ExecutorChatAnswerRunner(
        ChatAnswerService(chatRepository, messageRepository, blockingAnswerer, clock),
        concurrency = 1,
        executor = Executors.newVirtualThreadPerTaskExecutor(),
    )

    @AfterEach
    fun tearDown() {
        release.countDown()
        runner.shutdown(Duration.ofSeconds(1))
    }

    @Test
    fun `시작한 답변을 다른 스레드에서 만든다`() {
        val answerId = generatingAnswer(memberId = 1, question = "질문")
        release.countDown()

        runner.start(answerId, 0)

        awaitUntil { messageRepository.findById(answerId)!!.status == ChatMessageStatus.DONE }
    }

    @Test
    fun `동시 실행 수를 넘은 답변은 앞의 답변이 끝날 때까지 기다린다`() {
        val first = generatingAnswer(memberId = 1, question = "첫 질문")
        val second = generatingAnswer(memberId = 2, question = "둘째 질문")

        runner.start(first, 0)
        runner.start(second, 0)
        awaitUntil { asked.isNotEmpty() }
        Thread.sleep(100)

        assertEquals(1, asked.size)
        release.countDown()
        awaitUntil { listOf(first, second).all { messageRepository.findById(it)!!.status == ChatMessageStatus.DONE } }
    }

    private fun generatingAnswer(memberId: Long, question: String): Long {
        val chatId = chatRepository.save(Chat.create(memberId, clock.instant())).id!!
        messageRepository.save(ChatMessage.question(chatId, question, clock.instant()))
        return messageRepository.save(ChatMessage.answer(chatId, clock.instant())).id!!
    }
}
