package com.depromeet.team1.core.chat

import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import java.time.Clock

/**
 * 답변 만들기와 멈춘 답변 끝내기. [ChatAnswerRunner] 와 예약 작업이 부른다. [ChatService] 와 따로 둔 것은
 * [ChatService] 가 실행기를 부르고 실행기가 이 서비스를 불러, 한 클래스에 두면 서로를 의존하기 때문이다.
 *
 * 답변기 호출은 트랜잭션 밖에서 하고, 결과는 시도 번호가 맞을 때만 저장한다(저장소의 조건부 UPDATE).
 */
@Service
class ChatAnswerService(
    private val chatRepository: ChatRepository,
    private val messageRepository: ChatMessageRepository,
    private val answerer: ChatAnswerer,
    private val clock: Clock,
) {
    /** 시도 번호가 지났으면 아무것도 하지 않고, 저장할 때 차례가 지났으면(30초 실패, 다시 묻기) 결과를 버린다. */
    fun generate(messageId: Long, attempt: Int) {
        val message = messageRepository.findById(messageId)
        if (message == null || message.status != ChatMessageStatus.GENERATING || message.attempt != attempt) return
        val memberId = checkNotNull(chatRepository.findById(message.chatId)) {
            "답변의 대화가 없다 messageId=$messageId"
        }.memberId
        val question = messageRepository.findPage(message.chatId, messageId, 1).single()

        val answer = try {
            answerer.answer(memberId, question.content)
        } catch (e: Exception) {
            // 예외 메시지에 질문이 들어 있을 수 있어 종류만 남긴다.
            log.warn("답변을 만들지 못했다: messageId={}, attempt={}, cause={}", messageId, attempt, e.javaClass.simpleName)
            messageRepository.fail(messageId, attempt, ChatMessageFailCode.ERROR, clock.instant())
            return
        }
        if (!messageRepository.complete(
                messageId,
                attempt,
                answer.content,
                answer.toReferences(messageId),
                clock.instant(),
            )
        ) {
            log.info("차례가 지난 답변이라 결과를 버린다: messageId={}, attempt={}", messageId, attempt)
        }
    }

    /** 30초 넘게 만드는 중인 답변을 ERROR 로 끝낸다. 끝낸 수를 돌려준다. */
    fun failStale(): Int = messageRepository.failStale().also {
        if (it > 0) log.info("멈춘 답변을 실패로 끝냈다: count={}", it)
    }

    companion object {
        private val log = LoggerFactory.getLogger(ChatAnswerService::class.java)
    }
}
