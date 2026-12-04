package com.depromeet.checkout.infra.storage.postgresql.member

import com.depromeet.checkout.core.member.AuthProvider
import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.time.Instant

interface MemberJpaRepository : JpaRepository<MemberJpaEntity, Long> {
    /** 회원 행을 `for update` 로 잠근다. 호출한 쪽의 트랜잭션이 끝날 때까지 같은 회원의 잠금은 기다린다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from MemberJpaEntity m where m.id = :id")
    fun lockById(@Param("id") id: Long): MemberJpaEntity?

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
