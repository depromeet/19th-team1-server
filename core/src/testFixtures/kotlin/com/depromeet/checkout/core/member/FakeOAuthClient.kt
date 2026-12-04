package com.depromeet.checkout.core.member

import com.depromeet.checkout.core.common.error.AppException

/** 등록한 인가 코드에만 사용자를 돌려주는 [OAuthClient]. 모르는 코드는 실제 구현처럼 잘못된 인가 코드로 실패한다. */
class FakeOAuthClient(override val provider: AuthProvider = AuthProvider.KAKAO) : OAuthClient {
    private val users = mutableMapOf<String, OAuthUser>()

    fun register(code: String, user: OAuthUser) {
        users[code] = user
    }

    /** 테스트 확인용. 받은 리다이렉트 URI 를 순서대로 남긴다. */
    val redirectUris = mutableListOf<String>()

    override fun fetchUser(authorizationCode: String, redirectUri: String): OAuthUser {
        redirectUris += redirectUri
        return users[authorizationCode]
            ?: throw AppException(AuthError.AUTH_INVALID_OAUTH_CODE, "code=$authorizationCode")
    }
}
