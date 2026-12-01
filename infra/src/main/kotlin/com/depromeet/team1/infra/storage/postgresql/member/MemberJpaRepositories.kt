package com.depromeet.team1.infra.storage.postgresql.member

import com.depromeet.team1.core.member.AuthProvider
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.time.Instant

interface MemberJpaRepository : JpaRepository<MemberJpaEntity, Long> {
    /** 약관 동의 이력(jsonb 배열) 뒤에 [agreementsJson] 배열을 붙인다. 행을 읽지 않아 동시에 붙여도 둘 다 남는다. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(
        value = """
            update member set terms_agreements = terms_agreements || cast(:agreements as jsonb), updated_at = :now
            where id = :id
        """,
        nativeQuery = true,
    )
    fun appendTermsAgreements(
        @Param("id") id: Long,
        @Param("agreements") agreementsJson: String,
        @Param("now") now: Instant,
    ): Int
}

interface MemberCredentialJpaRepository : JpaRepository<MemberCredentialJpaEntity, Long> {
    fun findByMemberId(memberId: Long): List<MemberCredentialJpaEntity>

    fun findByProviderAndProviderUserIdAndRevokedAtIsNull(
        provider: AuthProvider,
        providerUserId: String,
    ): MemberCredentialJpaEntity?
}
