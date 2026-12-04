package com.depromeet.checkout.core.chat

/** 정해 둔 답변 초안을 주거나 [failWith] 를 던진다. 받은 요청은 [requests] 에 남는다. */
class FakeChatAnswerer(var draft: (ChatAnswerRequest) -> ChatAnswerDraft = { ChatAnswerDraft("답변", emptyList()) }) :
    ChatAnswerer {
    var failWith: Exception? = null
    val requests = mutableListOf<ChatAnswerRequest>()

    override fun answer(request: ChatAnswerRequest): ChatAnswerDraft {
        requests += request
        failWith?.let { throw it }
        return draft(request)
    }

    /** 후보 중 [ids] 를 답변에 썼다고 답한다. */
    fun cites(vararg ids: Long, content: String = "답변") {
        draft = { ChatAnswerDraft(content, ids.toList()) }
    }
}
