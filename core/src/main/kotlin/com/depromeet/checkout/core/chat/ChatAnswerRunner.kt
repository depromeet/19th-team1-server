package com.depromeet.checkout.core.chat

/**
 * 커밋된 답변(GENERATING)을 같은 프로세스에서 비동기로 만든다. 질문을 저장한 트랜잭션이 커밋된 뒤에 부른다.
 * 실행이 사라져도(서버 재시작, 실행 거절) 30초가 지난 답변은 FAILED 로 끝난다.
 */
interface ChatAnswerRunner {
    fun start(messageId: Long, attempt: Int)
}
