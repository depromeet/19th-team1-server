package com.depromeet.checkout.api.web.item

import com.depromeet.checkout.core.common.error.AppException
import com.depromeet.checkout.core.common.error.CommonError

/** Swagger 설명 앞에 붙인다. 동작을 채운 API 에서는 지운다. */
internal const val NOT_IMPLEMENTED_NOTE = "**지금은 501 NOT_IMPLEMENTED** (계약만 열어 둠, 동작 준비 중). "

/**
 * 계약(경로 · 요청 · 응답 모양)만 열어 둔 API 가 던진다. 웹이 실제 동작 전에 Swagger 를 보고 붙게 하려는 임시 응답이다.
 * 진입점이 서비스를 거치지 않는 예외이고, 각 스토리에서 서비스 호출로 바꾼다. 모두 바뀌면 이 파일과
 * `CommonError` · `ErrorCategory` 의 `NOT_IMPLEMENTED`, `GlobalExceptionHandler` 의 501 분기를 지운다.
 */
internal fun notImplemented(api: String): Nothing = throw AppException(CommonError.NOT_IMPLEMENTED, api)
