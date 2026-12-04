package com.depromeet.checkout.infra.storage.postgresql.member

import com.depromeet.checkout.core.member.AuthProvider
import com.depromeet.checkout.core.member.MemberStatus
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

    /** 회원 행이 활성일 때만 상태 · 탈퇴 시각 · 수정 시각을 바꾸고 바꾼 행 수를 돌려준다. 동시에 와도 하나만 1 이다. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(
        "update MemberJpaEntity m set m.status = :status, m.withdrawnAt = :withdrawnAt, m.updatedAt = :updatedAt " +
            "where m.id = :id and m.status = com.depromeet.checkout.core.member.MemberStatus.ACTIVE",
    )
    fun updateStatusIfActive(
        @Param("id") id: Long,
        @Param("status") status: MemberStatus,
        @Param("withdrawnAt") withdrawnAt: Instant,
        @Param("updatedAt") updatedAt: Instant,
    ): Int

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

    /** 회원의 연결을 끊지 않은 로그인 수단을 [revokedAt] 으로 끊고 끊은 수를 돌려준다. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(
        "update MemberCredentialJpaEntity c set c.revokedAt = :revokedAt " +
            "where c.memberId = :memberId and c.revokedAt is null",
    )
    fun revokeActiveByMemberId(@Param("memberId") memberId: Long, @Param("revokedAt") revokedAt: Instant): Int

    fun findByProviderAndProviderUserIdAndRevokedAtIsNull(
        provider: AuthProvider,
        providerUserId: String,
    ): MemberCredentialJpaEntity?
}
