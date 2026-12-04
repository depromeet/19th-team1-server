package com.depromeet.checkout.core.metric

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class EntryPathTest {
    @Test
    fun `정해진 값은 그 경로로 바꾼다`() {
        assertEquals(EntryPath.CHAT, EntryPath.from("CHAT"))
    }

    @Test
    fun `모르는 값은 null 이다`() {
        assertNull(EntryPath.from("HOME"))
    }
}
