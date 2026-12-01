package com.depromeet.team1.core.chat

interface ChatRepository {
    /** 같은 회원의 살아 있는(지우지 않은) 대화가 이미 있으면 유일 제약 위반으로 실패한다. */
    fun save(chat: Chat): Chat

    fun findById(id: Long): Chat?
}
