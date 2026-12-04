package com.depromeet.checkout.infra.external.kakao

import org.slf4j.LoggerFactory
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.env.Environment
import org.springframework.core.env.Profiles

/**
 * 카카오 로그인 앱 정보(KAKAO_CLIENT_ID, KAKAO_CLIENT_SECRET, KAKAO_ALLOWED_REDIRECT_URIS)가 비어 있을 때
 * dev·prod 는 기동을 멈추고, 그 밖(local)은 경고만 남기고 뜬다. local 에서는 로그인 요청만 실패한다.
 * 연결 끊기 어드민 키(KAKAO_ADMIN_KEY)가 비어 있으면 탈퇴할 때 연결 끊기를 건너뛴다. local 에서 테스트하려고 기동은 막지 않고,
 * dev·prod 에서는 놓치지 않게 시작 때 경고를 남긴다.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(KakaoProperties::class)
class KakaoConfiguration {
    @Bean
    fun kakaoOAuthClient(properties: KakaoProperties, environment: Environment): KakaoOAuthClient {
        if (!properties.isConfigured()) {
            check(!environment.acceptsProfiles(Profiles.of("dev | prod"))) {
                "카카오 로그인 앱 정보가 비어 있다. KAKAO_CLIENT_ID, KAKAO_CLIENT_SECRET, KAKAO_ALLOWED_REDIRECT_URIS 를 넣는다"
            }
            log.warn(
                "카카오 로그인 앱 정보가 비어 있다. 로그인 요청은 실패한다(KAKAO_CLIENT_ID, KAKAO_CLIENT_SECRET, KAKAO_ALLOWED_REDIRECT_URIS)",
            )
        }
        if (!properties.isUnlinkConfigured() && environment.acceptsProfiles(Profiles.of("dev | prod"))) {
            log.warn("카카오 어드민 키가 비어 있다. 탈퇴할 때 카카오 연결 끊기를 건너뛴다(KAKAO_ADMIN_KEY)")
        }
        return KakaoOAuthClient(properties)
    }

    companion object {
        private val log = LoggerFactory.getLogger(KakaoConfiguration::class.java)
    }
}
