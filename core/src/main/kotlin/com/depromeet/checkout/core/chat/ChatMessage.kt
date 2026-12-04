package com.depromeet.checkout.core.chat

import java.time.Instant

/** 대화의 질문 또는 답변. 순서는 id 순서다. 만드는 중(GENERATING)인 답변은 대화마다 하나다(DB 유일 인덱스). */
data class ChatMessage(
    val id: Long?,
    val chatId: Long,
    val role: ChatMessageRole,
    val content: String,
    val status: ChatMessageStatus,
    /** 답변이 FAILED 일 때만 있는 사유. */
    val failCode: ChatMessageFailCode?,
    /** 답변을 만든 시도 번호. 다시 묻기를 하면 1 오른다. 답변을 쓰는 쪽은 자기가 받은 번호와 같을 때만 쓴다. */
    val attempt: Int,
    val createdAt: Instant,
    /** 상태가 마지막으로 바뀐 시각. 만드는 중인 답변이 멈췄는지 판정하는 기준이다. */
    val updatedAt: Instant,
) {
    init {
        if (role == ChatMessageRole.USER) {
            require(status == ChatMessageStatus.DONE) { "사용자 메시지는 항상 DONE 이다" }
            require(content.isNotBlank()) { "질문은 비어 있을 수 없다" }
            require(content.length <= QUESTION_MAX) { "질문은 ${QUESTION_MAX}자 이하다" }
        }
        require((status == ChatMessageStatus.FAILED) == (failCode != null)) { "실패한 답변만 실패 사유가 있다" }
        require(attempt >= 0) { "시도 번호는 0 이상이다" }
    }

    /** 다시 묻기를 보여 줄지. 대화의 마지막 메시지가 [ChatMessageFailCode.ERROR] 실패일 때만 참이다. */
    fun isRetryable(lastMessageId: Long?): Boolean = id != null && id == lastMessageId && isErrorFailure()

    /** 같은 답변을 다시 만든다. 시도 번호를 올려, 앞선 시도가 늦게 끝나도 결과를 쓰지 못하게 한다. */
    fun retry(now: Instant): ChatMessage {
        check(isErrorFailure()) { "ERROR 로 실패한 답변만 다시 물을 수 있다 id=$id status=$status failCode=$failCode" }
        return copy(
            content = "",
            status = ChatMessageStatus.GENERATING,
            failCode = null,
            attempt = attempt + 1,
            updatedAt = now,
        )
    }

    private fun isErrorFailure() =
        role == ChatMessageRole.ASSISTANT && status == ChatMessageStatus.FAILED && failCode == ChatMessageFailCode.ERROR

    companion object {
        const val QUESTION_MAX = 500

        /** 앞뒤 공백을 뺀 길이가 1 ~ [QUESTION_MAX] 자인지. */
        fun isValidQuestion(content: String): Boolean = content.trim().length in 1..QUESTION_MAX

        fun question(chatId: Long, content: String, now: Instant): ChatMessage =
            ChatMessage(null, chatId, ChatMessageRole.USER, content.trim(), ChatMessageStatus.DONE, null, 0, now, now)

        fun answer(chatId: Long, now: Instant): ChatMessage =
            ChatMessage(null, chatId, ChatMessageRole.ASSISTANT, "", ChatMessageStatus.GENERATING, null, 0, now, now)

        /** 하루 한도를 넘어 만들지 않은 답변. 다시 묻기는 없다. */
        fun limitExceededAnswer(chatId: Long, now: Instant): ChatMessage = ChatMessage(
            null,
            chatId,
            ChatMessageRole.ASSISTANT,
            "",
            ChatMessageStatus.FAILED,
            ChatMessageFailCode.LIMIT_EXCEEDED,
            0,
            now,
            now,
        )
    }
}

enum class ChatMessageRole { USER, ASSISTANT }

enum class ChatMessageStatus { GENERATING, DONE, FAILED }

/** 답변 실패 사유. 다시 묻기는 [ERROR] 에만 있다. */
enum class ChatMessageFailCode {
    /** 하루 질문 한도를 넘었다. */
    LIMIT_EXCEEDED,

    /** 그 밖의 실패. 시간 초과를 포함한다. */
    ERROR,
}
