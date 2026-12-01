package com.depromeet.team1.core.chat

interface ChatMessageRepository {
    /** 같은 대화에 만드는 중(GENERATING)인 답변이 이미 있으면 유일 제약 위반으로 실패한다. */
    fun save(message: ChatMessage): ChatMessage

    fun findById(id: Long): ChatMessage?

    /** 대화의 메시지를 id 순서(오래된 것부터)로 돌려준다. */
    fun findByChatId(chatId: Long): List<ChatMessage>

    fun saveReferences(references: List<ChatMessageReference>): List<ChatMessageReference>

    /** 답변의 관련 저장물을 [ChatMessageReference.sortOrder] 순서로 돌려준다. */
    fun findReferences(chatMessageId: Long): List<ChatMessageReference>
}
