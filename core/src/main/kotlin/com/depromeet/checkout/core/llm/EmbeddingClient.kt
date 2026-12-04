package com.depromeet.checkout.core.llm

/**
 * 문장을 검색용 벡터로 바꾼다. 구현은 infra 의 `external/llm` 에 둔다(`docs/architecture.md` 경계 인터페이스).
 *
 * 직접 부르지 않고 [LlmService.embed] 를 거친다. 사용량 상한 검사와 사용량 기록(EMBED)이 거기서 이뤄진다.
 * 외부 오류는 [LlmError] 의 `AppException` 으로 바꿔 던진다(호출 한도 초과는 [LlmError.LLM_RATE_LIMITED]).
 */
interface EmbeddingClient {
    fun embed(request: EmbeddingRequest): EmbeddingResponse
}

/**
 * [task] 에 따라 구현이 모델에 맞는 형식으로 바꾼다. [title] 은 저장물 벡터(DOCUMENT)에만 쓴다.
 * 둘 다 사용자 데이터라 로그에 남기지 않는다.
 */
data class EmbeddingRequest(val task: EmbeddingTask, val text: String, val title: String? = null) {
    init {
        require(text.isNotBlank()) { "임베딩할 문장은 비어 있을 수 없다" }
    }
}

enum class EmbeddingTask {
    /** 검색 대상인 저장물 */
    DOCUMENT,

    /** 채팅 질문 */
    QUERY,
}

/** [inputTokens] 는 응답에 토큰 수가 없으면 0 이다. [model] 은 사용량 기록과 벡터 저장에 쓴다. */
class EmbeddingResponse(val vector: FloatArray, val model: String, val inputTokens: Int) {
    init {
        require(vector.isNotEmpty()) { "벡터는 비어 있을 수 없다" }
        require(inputTokens >= 0) { "토큰 수는 0 이상이다" }
    }
}
