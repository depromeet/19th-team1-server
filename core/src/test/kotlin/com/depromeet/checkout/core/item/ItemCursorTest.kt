package com.depromeet.checkout.core.item

import com.depromeet.checkout.core.common.error.AppException
import com.depromeet.checkout.core.common.error.CommonError
import org.junit.jupiter.api.Test
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ItemCursorTest {
    @Test
    fun `만든 커서 문자열을 읽으면 같은 저장 시각과 ID 가 나온다`() {
        val cursor = ItemCursor(Instant.parse("2026-12-12T03:00:00.123456Z"), 55)

        assertEquals(cursor, ItemCursor.parse(cursor.encode()))
    }

    @Test
    fun `base64 가 아닌 커서는 INVALID_INPUT 이다`() {
        val error = assertFailsWith<AppException> { ItemCursor.parse("!!!") }

        assertEquals(CommonError.INVALID_INPUT, error.errorCode)
    }

    @Test
    fun `모양이 다른 커서는 INVALID_INPUT 이다`() {
        val encoded = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString("abc".toByteArray())

        val error = assertFailsWith<AppException> { ItemCursor.parse(encoded) }

        assertEquals(CommonError.INVALID_INPUT, error.errorCode)
    }
}
