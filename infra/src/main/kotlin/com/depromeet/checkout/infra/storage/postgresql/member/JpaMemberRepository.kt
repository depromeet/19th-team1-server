package com.depromeet.checkout.infra.storage.postgresql.member

import com.depromeet.checkout.core.member.AuthProvider
import com.depromeet.checkout.core.member.Member
import com.depromeet.checkout.core.member.MemberCredential
import com.depromeet.checkout.core.member.MemberRepository
import com.depromeet.checkout.core.member.TermsAgreement
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional
import java.time.Instant

@Repository
class JpaMemberRepository(
    private val memberJpaRepository: MemberJpaRepository,
    private val credentialJpaRepository: MemberCredentialJpaRepository,
) : MemberRepository {
    @Transactional
    override fun save(member: Member): Member = memberJpaRepository.save(member.toEntity()).toDomain()

    override fun findById(id: Long): Member? = memberJpaRepository.findById(id).orElse(null)?.toDomain()

    override fun lockById(id: Long): Member? = memberJpaRepository.lockById(id)?.toDomain()

    @Transactional
    override fun saveCredential(credential: MemberCredential): MemberCredential =
        credentialJpaRepository.saveAndFlush(credential.toEntity()).toDomain()

    override fun findCredentials(memberId: Long): List<MemberCredential> =
        credentialJpaRepository.findByMemberId(memberId).map { it.toDomain() }

    @Transactional
    override fun withdraw(member: Member): Boolean {
        val withdrawnAt = checkNotNull(member.withdrawnAt) { "탈퇴한 회원만 저장한다 id=${member.id}" }
        val updated = memberJpaRepository.updateStatusIfActive(
            member.id!!,
            member.status,
            withdrawnAt,
            member.updatedAt,
        )
        if (updated == 0) return false
        credentialJpaRepository.revokeActiveByMemberId(member.id!!, withdrawnAt)
        return true
    }

    @Transactional
    override fun appendTermsAgreements(memberId: Long, agreements: List<TermsAgreement>, now: Instant): Int =
        memberJpaRepository.appendTermsAgreements(memberId, agreements.toJsonArray(), now)

    override fun findActiveCredential(provider: AuthProvider, providerUserId: String): MemberCredential? =
        credentialJpaRepository.findByProviderAndProviderUserIdAndRevokedAtIsNull(provider, providerUserId)?.toDomain()

    @Transactional
    override fun signUp(member: Member, provider: AuthProvider, providerUserId: String): Member {
        val saved = memberJpaRepository.save(member.toEntity()).toDomain()
        // 같은 계정의 활성 로그인 수단이 있으면 여기서 유일 제약 위반으로 실패하고 회원 저장도 롤백된다.
        credentialJpaRepository.saveAndFlush(
            MemberCredential.create(saved.id!!, provider, providerUserId, saved.createdAt).toEntity(),
        )
        return saved
    }
}
