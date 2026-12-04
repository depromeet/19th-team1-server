package com.depromeet.checkout.core.chat

/** 화면에 보일 메시지 하나(조회 모델). [references] 는 완료된 답변에만 있다. */
data class ChatMessageView(val message: ChatMessage, val retryable: Boolean, val references: List<ChatAnswerReference>)

/** 채팅 화면 불러오기(C-1). 대화가 없으면 [chatId] 가 null 이고 [messages] 가 비어 있다. */
data class ChatScreen(
    val chatId: Long?,
    val savedItems: ChatSavedItemState,
    val dailyLimit: ChatDailyLimit,
    /** 오래된 것부터. */
    val messages: List<ChatMessageView>,
    val hasMore: Boolean,
)

/** 질문 보내기(C-2) 결과. */
data class ChatAskResult(
    val chatId: Long,
    val question: ChatMessageView,
    val answer: ChatMessageView,
    val hasProcessingItems: Boolean,
    val dailyLimit: ChatDailyLimit,
)

/** 메시지 하나(C-3)와 다시 묻기(C-4) 결과. */
data class ChatMessageDetail(
    val message: ChatMessageView,
    val hasProcessingItems: Boolean,
    val dailyLimit: ChatDailyLimit,
)
