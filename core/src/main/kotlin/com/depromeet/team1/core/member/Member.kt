package com.depromeet.team1.core.member

import java.time.Instant

/** 회원. 탈퇴해도 프리런칭 기간에는 행을 지우지 않는다. [termsAgreements] 는 약관 동의 이력이고, 쌓기만 한다. */
data class Member(
    val id: Long?,
    val nickname: String,
    val email: String?,
    val acquisitionChannel: String?,
    val status: MemberStatus,
    val createdAt: Instant,
    val updatedAt: Instant,
    val withdrawnAt: Instant?,
    val termsAgreements: List<TermsAgreement>,
) {
    init {
        require(nickname.isNotBlank() && nickname.length <= NICKNAME_MAX) { "닉네임은 1~${NICKNAME_MAX}자다" }
        require(email == null || email.length <= EMAIL_MAX) { "이메일은 ${EMAIL_MAX}자 이하다" }
        require(acquisitionChannel == null || acquisitionChannel.length <= CHANNEL_MAX) {
            "가입 경로는 ${CHANNEL_MAX}자 이하다"
        }
        require((status == MemberStatus.WITHDRAWN) == (withdrawnAt != null)) { "탈퇴 회원만 탈퇴 시각이 있다" }
        require(termsAgreements.distinctBy { it.type to it.version }.size == termsAgreements.size) {
            "같은 약관의 같은 버전에는 한 번만 동의한다"
        }
    }

    /** 지금 받는 버전에 동의한 약관. 버전이 바뀌면 예전 버전 동의는 세지 않는다. */
    fun agreedCurrentTerms(): Set<TermsType> =
        termsAgreements.filter { it.version == it.type.currentVersion }.map { it.type }.toSet()

    /** 지금 버전에 아직 동의하지 않은 필수 약관. */
    fun missingRequiredTerms(): Set<TermsType> = TermsType.entries.filter { it.required }.toSet() - agreedCurrentTerms()

    /** [types] 의 지금 버전에 동의한다. 이미 동의한 종류·버전은 다시 더하지 않고, 더할 것이 없으면 그대로 돌려준다. */
    fun agreeToTerms(types: Set<TermsType>, now: Instant): Member {
        val added = (types - agreedCurrentTerms()).map { TermsAgreement(it, it.currentVersion, now) }
        if (added.isEmpty()) return this
        return copy(termsAgreements = termsAgreements + added, updatedAt = now)
    }

    companion object {
        const val NICKNAME_MAX = 30
        const val EMAIL_MAX = 320
        const val CHANNEL_MAX = 30

        fun create(nickname: String, email: String?, now: Instant): Member = Member(
            id = null,
            nickname = nickname,
            email = email,
            acquisitionChannel = null,
            status = MemberStatus.ACTIVE,
            createdAt = now,
            updatedAt = now,
            withdrawnAt = null,
            termsAgreements = emptyList(),
        )
    }
}

enum class MemberStatus { ACTIVE, WITHDRAWN }
