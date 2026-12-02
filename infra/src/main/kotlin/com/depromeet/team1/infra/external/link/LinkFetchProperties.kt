package com.depromeet.team1.infra.external.link

import java.time.Duration

/** 링크 수집 설정. 필요한 키는 없다. */
data class LinkFetchProperties(
    val youtubeOembedUrl: String = "https://www.youtube.com/oembed",
    /** 요청에 싣는 봇 이름. `이름/버전` 형식이고 `/` 앞이 robots.txt 의 User-agent 이름이다. 이름은 개발 서버 배포 전에 정한다(임시값). */
    val userAgent: String = "TeamOneLinkBot/0.1",
    val connectTimeout: Duration = Duration.ofSeconds(3),
    val readTimeout: Duration = Duration.ofSeconds(10),
    /** 한 링크에 쓰는 전체 시간(robots.txt, 리다이렉트, 연결 풀 대기 포함). LLM 타임아웃과 합쳐도 작업 가시성 제한보다 짧게 둔다. */
    val totalTimeout: Duration = Duration.ofSeconds(20),
) {
    init {
        require(BOT_USER_AGENT.matches(userAgent)) {
            "봇 이름은 `이름/버전` 형식이고 이름은 영문자·`_`·`-` 만 쓴다(robots.txt 규칙, RFC 9309): $userAgent"
        }
    }

    /** robots.txt 의 User-agent 와 맞춰 보는 이름. */
    val robotName: String get() = userAgent.substringBefore('/').lowercase()

    private companion object {
        // 버전은 HTTP token 문자만 쓴다(RFC 9110 product). 뒤에 괄호 설명(`(+https://…/bot)`)은 붙일 수 있다.
        val BOT_USER_AGENT = Regex("[A-Za-z_-]+/[A-Za-z0-9!#\$%&'*+.^_`|~-]+( \\([^()\\p{Cntrl}]*\\))?")
    }
}
