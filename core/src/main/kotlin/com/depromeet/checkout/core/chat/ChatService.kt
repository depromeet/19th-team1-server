package com.depromeet.checkout.core.chat

import com.depromeet.checkout.core.common.error.AppException
import com.depromeet.checkout.core.common.error.CommonError
import com.depromeet.checkout.core.member.AuthError
import com.depromeet.checkout.core.member.MemberRepository
import org.springframework.stereotype.Service
import java.time.Clock
import java.time.Instant

/**
 * 채팅 API(C-1 ~ C-5)와 답변 만들기. 회원마다 살아 있는 대화는 하나다.
 *
 * 답변은 질문을 저장한 트랜잭션이 커밋된 뒤 [ChatAnswerRunner] 가 같은 프로세스에서 [ChatAnswerService.generate] 로 만든다.
 * 30초 넘게 만드는 중인 답변은 읽을 때 여기서, 그 밖에는 예약 작업이 ERROR 로 끝낸다.
 */
@Service
class ChatService(
    private val chatRepository: ChatRepository,
    private val messageRepository: ChatMessageRepository,
    private val memberRepository: MemberRepository,
    private val writer: ChatWriteService,
    private val runner: ChatAnswerRunner,
    private val clock: Clock,
) {
    fun current(memberId: Long, beforeId: Long?, limit: Int): ChatScreen {
        if (limit !in 1..PAGE_MAX) throw AppException(CommonError.INVALID_INPUT, "limit=$limit")
        val now = clock.instant()
        val chat = chatRepository.findActive(memberId)
        chat?.let { messageRepository.failStale(it.id!!) }
        val page = chat?.let { messageRepository.findPage(it.id!!, beforeId, limit + 1) }.orEmpty()
        val lastId = chat?.let { messageRepository.findLast(it.id!!)?.id }
        return ChatScreen(
            chatId = chat?.id,
            savedItems = chatRepository.findSavedItemState(memberId),
            dailyLimit = dailyLimit(memberId, now),
            messages = views(page.takeLast(limit), lastId),
            hasMore = page.size > limit,
        )
    }

    fun ask(memberId: Long, content: String): ChatAskResult {
        if (!ChatMessage.isValidQuestion(
                content,
            )
        ) {
            throw AppException(CommonError.INVALID_INPUT, "질문 길이=${content.length}")
        }
        requireTermsAgreed(memberId)
        val now = clock.instant()
        val (question, answer) = writer.ask(memberId, content, now)
        startIfGenerating(answer)
        val (questionView, answerView) = views(listOf(question, answer), answer.id)
        return ChatAskResult(
            chatId = question.chatId,
            question = questionView,
            answer = answerView,
            hasProcessingItems = chatRepository.findSavedItemState(memberId).hasProcessingItems,
            dailyLimit = dailyLimit(memberId, now),
        )
    }

    fun findMessage(memberId: Long, messageId: Long): ChatMessageDetail {
        val chat = chatRepository.findActive(memberId) ?: throw notFound(memberId, messageId)
        messageRepository.failStale(chat.id!!)
        val message = messageRepository.findById(messageId)?.takeIf { it.chatId == chat.id }
            ?: throw notFound(memberId, messageId)
        return detail(memberId, message, messageRepository.findLast(chat.id)?.id)
    }

    fun retry(memberId: Long, messageId: Long): ChatMessageDetail {
        requireTermsAgreed(memberId)
        val retried = writer.retry(memberId, messageId, clock.instant())
        startIfGenerating(retried)
        return detail(memberId, retried, retried.id)
    }

    fun startNew(memberId: Long) {
        writer.startNew(memberId, clock.instant())
    }

    private fun startIfGenerating(answer: ChatMessage) {
        if (answer.status == ChatMessageStatus.GENERATING) runner.start(answer.id!!, answer.attempt)
    }

    /** 필수 약관 동의가 남았거나 외부 AI 전송 동의를 철회한 회원은 외부 AI 로 보내는 일을 할 수 없다(`Member.canSendToExternalAi`). */
    private fun requireTermsAgreed(memberId: Long) {
        val member =
            memberRepository.findById(memberId) ?: throw AppException(AuthError.AUTH_UNAUTHORIZED, "memberId=$memberId")
        val missing = member.missingRequiredTerms()
        if (!member.canSendToExternalAi()) {
            throw AppException(
                AuthError.AUTH_TERMS_AGREEMENT_REQUIRED,
                "memberId=$memberId missing=$missing",
            )
        }
    }

    private fun detail(memberId: Long, message: ChatMessage, lastId: Long?) = ChatMessageDetail(
        message = views(listOf(message), lastId).single(),
        hasProcessingItems = chatRepository.findSavedItemState(memberId).hasProcessingItems,
        dailyLimit = dailyLimit(memberId, clock.instant()),
    )

    private fun views(messages: List<ChatMessage>, lastId: Long?): List<ChatMessageView> {
        val doneAnswerIds = messages
            .filter { it.role == ChatMessageRole.ASSISTANT && it.status == ChatMessageStatus.DONE }
            .map { it.id!! }
        val references = messageRepository.findAnswerReferences(doneAnswerIds)
        return messages.map { ChatMessageView(it, it.isRetryable(lastId), references[it.id].orEmpty()) }
    }

    private fun dailyLimit(memberId: Long, now: Instant) =
        ChatDailyLimit.of(messageRepository.countAnswersSince(memberId, ChatDailyLimit.dayStart(now)), now)

    private fun notFound(memberId: Long, messageId: Long) =
        AppException(ChatError.CHAT_MESSAGE_NOT_FOUND, "memberId=$memberId messageId=$messageId")

    companion object {
        const val PAGE_MAX = 100
    }
}
