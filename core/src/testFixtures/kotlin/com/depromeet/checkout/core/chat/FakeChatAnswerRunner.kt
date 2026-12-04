package com.depromeet.checkout.core.chat

/** 시작 요청만 남긴다. 답변 만들기는 테스트가 직접 부른다. */
class FakeChatAnswerRunner : ChatAnswerRunner {
    val started = mutableListOf<Pair<Long, Int>>()

    override fun start(messageId: Long, attempt: Int) {
        started += messageId to attempt
    }
}
