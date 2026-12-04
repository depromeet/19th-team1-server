package com.depromeet.checkout.core.chat

/** 채팅 화면에 필요한 회원의 저장물 상태(조회 모델). 지운 저장물은 세지 않는다. */
data class ChatSavedItemState(
    val hasSavedItems: Boolean,
    /** 정리 전 · 정리 중(PENDING · PROCESSING)인 저장물이 있는지. */
    val hasProcessingItems: Boolean,
)
