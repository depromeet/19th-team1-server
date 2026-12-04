package com.depromeet.checkout.infra.storage.postgresql.member

import com.depromeet.checkout.core.member.MemberStatus
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.hibernate.annotations.JdbcTypeCode
import org.hibernate.type.SqlTypes
import java.time.Instant

@Entity
@Table(name = "member")
class MemberJpaEntity(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long?,
    @Column(length = 30)
    val nickname: String,
    @Column(length = 320)
    val email: String?,
    @Column(length = 30)
    val acquisitionChannel: String?,
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    val status: MemberStatus,
    val createdAt: Instant,
    val updatedAt: Instant,
    val withdrawnAt: Instant?,
    /**
     * 약관 동의·철회 이력. 한 건이 {"type", "version", "action", "at"(UTC ISO-8601)} 인 json 배열이다.
     * 회원 행을 저장할 때 덮어쓰지 않도록 삽입할 때만 쓴다. 더하는 것은 [MemberJpaRepository.appendTermsAgreements] 다.
     */
    @Column(updatable = false)
    @JdbcTypeCode(SqlTypes.JSON)
    val termsAgreements: List<Map<String, String>>,
)
