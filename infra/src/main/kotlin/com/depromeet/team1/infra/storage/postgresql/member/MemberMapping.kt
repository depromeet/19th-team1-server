package com.depromeet.team1.infra.storage.postgresql.member

import com.depromeet.team1.core.member.Member
import com.depromeet.team1.core.member.MemberCredential
import com.depromeet.team1.core.member.MemberInterestCategory
import com.depromeet.team1.core.member.RefreshToken
import com.depromeet.team1.core.member.TermsAgreement
import com.depromeet.team1.core.member.TermsType
import java.time.Instant

internal fun Member.toEntity() = MemberJpaEntity(
    id = id,
    nickname = nickname,
    email = email,
    acquisitionChannel = acquisitionChannel,
    status = status,
    createdAt = createdAt,
    updatedAt = updatedAt,
    withdrawnAt = withdrawnAt,
    termsAgreements = termsAgreements.map { it.toJson() },
)

internal fun MemberJpaEntity.toDomain() = Member(
    id = id,
    nickname = nickname,
    email = email,
    acquisitionChannel = acquisitionChannel,
    status = status,
    createdAt = createdAt,
    updatedAt = updatedAt,
    withdrawnAt = withdrawnAt,
    termsAgreements = termsAgreements.map { it.toTermsAgreement() },
)

private fun TermsAgreement.toJson(): Map<String, String> =
    mapOf("type" to type.name, "version" to version, "agreedAt" to agreedAt.toString())

private fun Map<String, String>.toTermsAgreement() = TermsAgreement(
    type = TermsType.valueOf(getValue("type")),
    version = getValue("version"),
    agreedAt = Instant.parse(getValue("agreedAt")),
)

internal fun MemberCredential.toEntity() = MemberCredentialJpaEntity(
    id = id,
    memberId = memberId,
    provider = provider,
    providerUserId = providerUserId,
    createdAt = createdAt,
    revokedAt = revokedAt,
)

internal fun MemberCredentialJpaEntity.toDomain() = MemberCredential(
    id = id,
    memberId = memberId,
    provider = provider,
    providerUserId = providerUserId,
    createdAt = createdAt,
    revokedAt = revokedAt,
)

internal fun MemberInterestCategory.toEntity() = MemberInterestCategoryJpaEntity(
    memberId = memberId,
    category = category,
    createdAt = createdAt,
)

internal fun MemberInterestCategoryJpaEntity.toDomain() = MemberInterestCategory(
    memberId = memberId,
    category = category,
    createdAt = createdAt,
)

internal fun RefreshToken.toEntity() = RefreshTokenJpaEntity(
    id = id,
    memberId = memberId,
    token = token,
    familyId = familyId,
    expiredAt = expiredAt,
    revokedAt = revokedAt,
)

internal fun RefreshTokenJpaEntity.toDomain() = RefreshToken(
    id = id,
    memberId = memberId,
    token = token,
    familyId = familyId,
    expiredAt = expiredAt,
    revokedAt = revokedAt,
)
