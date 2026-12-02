package com.depromeet.team1.core.chat

/** 정해 둔 답변을 주거나 [failWith] 를 던진다. 받은 질문은 [questions] 에 남는다. */
class FakeChatAnswerer(var answer: ChatAnswer = ChatAnswer("답변", emptyList())) : ChatAnswerer {
    var failWith: Exception? = null
    val questions = mutableListOf<Pair<Long, String>>()

    override fun answer(memberId: Long, question: String): ChatAnswer {
        questions += memberId to question
        failWith?.let { throw it }
        return answer
    }
}
