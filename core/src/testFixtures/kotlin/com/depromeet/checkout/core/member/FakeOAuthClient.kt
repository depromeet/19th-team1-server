package com.depromeet.checkout.core.member

import com.depromeet.checkout.core.common.error.AppException

/**
 * 등록한 인가 코드에만 사용자를 돌려주는 [OAuthClient]. 모르는 코드는 실제 구현처럼 잘못된 인가 코드로 실패한다.
 * 연결 끊기는 끊은 제공자 사용자 ID 를 남기고, [unlinkFails] 가 참이면 실제 구현처럼 연동 실패로 끝낸다.
 */
class FakeOAuthClient(override val provider: AuthProvider = AuthProvider.KAKAO) : OAuthClient {
    private val users = mutableMapOf<String, OAuthUser>()

    fun register(code: String, user: OAuthUser) {
        users[code] = user
    }

    /** 테스트 확인용. 받은 리다이렉트 URI 를 순서대로 남긴다. */
    val redirectUris = mutableListOf<String>()

    /** 테스트 확인용. 연결을 끊은 제공자 사용자 ID 를 순서대로 남긴다. */
    val unlinkedUserIds = mutableListOf<String>()

    var unlinkFails = false

    /** 다음 연결 끊기 때 한 번 실행한다. 카카오를 기다리는 동안 같은 회원의 다른 요청이 먼저 끝나는 상황을 재현할 때 쓴다. */
    var duringNextUnlink: (() -> Unit)? = null

    override fun unlink(providerUserId: String) {
        duringNextUnlink?.let {
            duringNextUnlink = null
            it()
        }
        if (unlinkFails) throw AppException(AuthError.AUTH_OAUTH_UNAVAILABLE, "unlink providerUserId=$providerUserId")
        unlinkedUserIds += providerUserId
    }

    override fun fetchUser(authorizationCode: String, redirectUri: String): OAuthUser {
        redirectUris += redirectUri
        return users[authorizationCode]
            ?: throw AppException(AuthError.AUTH_INVALID_OAUTH_CODE, "code=$authorizationCode")
    }
}
