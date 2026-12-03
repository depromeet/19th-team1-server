package com.depromeet.team1.core.item

/** 원문 보기로 여는 주소. 저장물 상세(S-3)와 채팅의 관련 저장물이 같은 규칙을 쓴다. */
object OriginalUrl {
    private val START_PARAM = Regex("[?&]t=")

    /**
     * 유튜브 영상의 시작 시점(초)을 `t` 로 붙인다. 주소에 이미 `t` 가 있으면 그대로 둔다.
     * PRD IMPORT-02 시작 시점은 논의 중이라 임시 가정이다.
     */
    fun withStart(url: String, platform: Platform, startSeconds: Int?): String {
        if (platform != Platform.YOUTUBE || startSeconds == null || START_PARAM.containsMatchIn(url)) return url
        val separator = if (url.contains('?')) '&' else '?'
        return "$url${separator}t=$startSeconds"
    }
}
