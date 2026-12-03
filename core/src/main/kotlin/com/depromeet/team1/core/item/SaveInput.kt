package com.depromeet.team1.core.item

import com.depromeet.team1.core.common.error.AppException

/** 링크 저장(I-1) 요청의 입력값. 길이는 Kotlin `String.length`(JS `length` 와 같다)로 센다. */
object SaveInput {
    const val URL_MAX = 2048

    /** 링크로 보는 것은 `http://` · `https://` 로 시작하는 주소다. 공백 전까지를 주소로 본다. */
    private val LINK = Regex("""(?i)https?://\S+""")

    /** 글이 섞여 있으면 링크 부분만 뽑고, 여러 개면 첫 번째를 쓴다. */
    fun extractUrl(text: String?): String {
        val url = text?.let { LINK.find(it)?.value }
            ?: throw AppException(ItemError.ITEM_INVALID_URL, "링크 없음")
        if (url.length > URL_MAX) throw AppException(ItemError.ITEM_URL_TOO_LONG, "length=${url.length}")
        return url
    }

    /**
     * 앞뒤 공백을 뺀 메모. 비었거나 공백만이면 메모 없음(null)이다.
     * 메모 쓰기(S-6)도 같은 셈법이다(spec `be/api-collection.md` S-6).
     */
    fun memo(raw: String?): String? {
        val memo = raw?.trim()?.ifEmpty { null } ?: return null
        if (memo.length > SavedItem.MEMO_MAX) throw AppException(ItemError.ITEM_MEMO_TOO_LONG, "length=${memo.length}")
        return memo
    }
}
