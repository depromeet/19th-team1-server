package com.depromeet.team1.core.chat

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
        }
        require((status == ChatMessageStatus.FAILED) == (failCode != null)) { "실패한 답변만 실패 사유가 있다" }
        require(attempt >= 0) { "시도 번호는 0 이상이다" }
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
