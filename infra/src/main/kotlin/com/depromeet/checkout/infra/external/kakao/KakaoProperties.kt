package com.depromeet.checkout.infra.external.kakao

import org.springframework.boot.context.properties.ConfigurationProperties
import java.time.Duration

/**
 * 카카오 로그인 설정. 키는 환경변수로만 받는다(docs/deployment.md).
 * 앱 정보가 비어 있을 때의 처리는 [KakaoConfiguration] 이 프로필에 따라 정한다.
 */
@ConfigurationProperties("kakao")
data class KakaoProperties(
    val clientId: String = "",
    val clientSecret: String = "",
    /**
     * 로그인 요청의 리다이렉트 URI 로 받을 수 있는 웹 콜백 주소. 환경변수 KAKAO_ALLOWED_REDIRECT_URIS 에 쉼표로 구분해 넣는다.
     * 요청 값이 이 목록의 값과 글자 그대로 같을 때만 카카오와 교환한다. 카카오 콘솔에 등록한 값과 같아야 한다.
     */
    val allowedRedirectUris: List<String> = emptyList(),
    /** 탈퇴할 때 연결 끊기에 쓰는 앱 어드민 키(KAKAO_ADMIN_KEY). 비어 있으면 연결 끊기를 건너뛴다. */
    val adminKey: String = "",
    val authBaseUrl: String = "https://kauth.kakao.com",
    val apiBaseUrl: String = "https://kapi.kakao.com",
    val connectTimeout: Duration = Duration.ofSeconds(3),
    val readTimeout: Duration = Duration.ofSeconds(5),
) {
    fun isConfigured(): Boolean =
        clientId.isNotBlank() && clientSecret.isNotBlank() && allowedRedirectUris.any { it.isNotBlank() }

    fun isUnlinkConfigured(): Boolean = adminKey.isNotBlank()

    /** 앞부분 일치나 패턴 일치는 쓰지 않는다. 비슷한 주소로 인가 코드를 빼돌리는 것을 막는다. */
    fun isAllowedRedirectUri(redirectUri: String): Boolean =
        redirectUri.isNotBlank() && redirectUri in allowedRedirectUris
}
