package com.depromeet.checkout.infra.external.llm

/**
 * 벤더의 크레딧·지출 한도를 다 써서 그 벤더로는 더 부를 수 없다는 뜻. [FallbackLlmClient] 가 받아 다음 벤더로 넘긴다.
 *
 * infra 밖으로 나가지 않는다. 일시 오류(429 호출 한도, 5xx)는 이 예외가 아니라 [com.depromeet.checkout.core.llm.LlmError] 로 던진다.
 * 메시지에는 벤더 이름과 상태 코드만 담는다. 응답 원문은 담지 않는다.
 */
class LlmCreditExhaustedException(message: String) : RuntimeException(message)
