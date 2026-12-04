package com.depromeet.checkout.core.chat

import com.depromeet.checkout.core.common.error.ErrorCategory
import com.depromeet.checkout.core.common.error.ErrorCode

enum class ChatError(override val message: String, override val category: ErrorCategory) : ErrorCode {
    CHAT_ANSWER_IN_PROGRESS("답변을 만드는 중입니다. 잠시 후 다시 시도해 주세요.", ErrorCategory.CONFLICT),
    CHAT_NO_SAVED_ITEM("저장한 정보가 없어 질문할 수 없습니다.", ErrorCategory.CONFLICT),
    CHAT_MESSAGE_NOT_FOUND("메시지를 찾을 수 없습니다.", ErrorCategory.NOT_FOUND),
    CHAT_RETRY_NOT_ALLOWED("다시 물을 수 없는 답변입니다.", ErrorCategory.CONFLICT),
}
