package com.depromeet.team1.core.chat

/**
 * 질문에 답한다. 회원의 저장물을 찾아 답변 글과 관련 저장물을 만든다(외부 LLM 호출).
 * 쓸 저장물이 없으면 "찾지 못함" 글만 주고 관련 저장물은 비운다. 실패하면 예외를 던진다.
 */
interface ChatAnswerer {
    fun answer(memberId: Long, question: String): ChatAnswer
}

data class ChatAnswer(val content: String, val sources: List<ChatAnswerSource>) {
    init {
        require(content.isNotBlank()) { "답변 글은 비어 있을 수 없다" }
        require(sources.map { it.savedItemId }.toSet().size == sources.size) { "관련 저장물은 겹치지 않는다" }
    }

    /** 답변에 쓴 저장물을 먼저 두고, 같은 쪽 안에서는 받은 순서를 지킨다. */
    fun toReferences(chatMessageId: Long): List<ChatMessageReference> = sources
        .sortedByDescending { it.cited }
        .mapIndexed { index, source -> ChatMessageReference(chatMessageId, source.savedItemId, index, source.cited) }
}

/** 답변의 관련 저장물. [cited] 가 거짓이면 답변에 쓰지 않은 관련 자료다. */
data class ChatAnswerSource(val savedItemId: Long, val cited: Boolean)
