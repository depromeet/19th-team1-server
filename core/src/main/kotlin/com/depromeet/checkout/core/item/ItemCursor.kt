package com.depromeet.checkout.core.item

import com.depromeet.checkout.core.common.error.AppException
import com.depromeet.checkout.core.common.error.CommonError
import java.time.Instant
import java.time.format.DateTimeParseException
import java.util.Base64

/**
 * S-2 목록에서 이어 받을 자리. 앞 페이지 마지막 카드의 (저장 시각, ID)이고, 그보다 뒤(오래된 것)부터 준다.
 * 키셋이라 스크롤하는 사이 저장 · 삭제 · 확인 · 북마크 해제가 있어도 같은 카드가 두 번 오거나 건너뛰지 않는다.
 */
data class ItemCursor(val savedAt: Instant, val id: Long) {
    /** 웹이 해석하지 않고 돌려보내는 문자열. */
    fun encode(): String = ENCODER.encodeToString("$savedAt$SEPARATOR$id".toByteArray())

    companion object {
        private const val SEPARATOR = '|'
        private val ENCODER = Base64.getUrlEncoder().withoutPadding()

        /** 서버가 만든 모양이 아니면 400 INVALID_INPUT. */
        fun parse(value: String): ItemCursor {
            val decoded = try {
                String(Base64.getUrlDecoder().decode(value))
            } catch (e: IllegalArgumentException) {
                throw invalid(value, e)
            }
            val parts = decoded.split(SEPARATOR)
            if (parts.size != 2) throw invalid(value)
            val savedAt = try {
                Instant.parse(parts[0])
            } catch (e: DateTimeParseException) {
                throw invalid(value, e)
            }
            val id = parts[1].toLongOrNull() ?: throw invalid(value)
            return ItemCursor(savedAt, id)
        }

        private fun invalid(value: String, cause: Throwable? = null) =
            AppException(CommonError.INVALID_INPUT, "cursor=$value", cause)
    }
}
