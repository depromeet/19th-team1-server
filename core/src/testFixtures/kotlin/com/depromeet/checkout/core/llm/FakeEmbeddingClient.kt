package com.depromeet.checkout.core.llm

/**
 * 정해 둔 벡터를 돌려주는 [EmbeddingClient]. [vectorOf] 로 문장마다 다른 벡터를 줄 수 있다.
 * [failWith] 를 주면 실제 구현이 외부 오류를 바꿔 던지듯 그 예외를 던진다.
 */
class FakeEmbeddingClient(
    var vectorOf: (EmbeddingRequest) -> FloatArray = { floatArrayOf(1f, 0f, 0f) },
    var inputTokens: Int = 8,
) : EmbeddingClient {
    var failWith: RuntimeException? = null

    /** 테스트 확인용: 받은 요청. */
    val requests = mutableListOf<EmbeddingRequest>()

    override fun embed(request: EmbeddingRequest): EmbeddingResponse {
        requests += request
        failWith?.let { throw it }
        return EmbeddingResponse(vectorOf(request), MODEL, inputTokens)
    }

    companion object {
        const val MODEL = "fake-embedding"
    }
}
