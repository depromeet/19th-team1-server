package com.depromeet.checkout.infra.storage.postgresql.llm

import com.depromeet.checkout.core.llm.LlmUsage

internal fun LlmUsage.toEntity() = LlmUsageJpaEntity(
    id = id,
    memberId = memberId,
    purpose = purpose,
    model = model,
    inputTokens = inputTokens,
    outputTokens = outputTokens,
    processingJobId = processingJobId,
    chatMessageId = chatMessageId,
    createdAt = createdAt,
)

internal fun LlmUsageJpaEntity.toDomain() = LlmUsage(
    id = id,
    memberId = memberId,
    purpose = purpose,
    model = model,
    inputTokens = inputTokens,
    outputTokens = outputTokens,
    processingJobId = processingJobId,
    chatMessageId = chatMessageId,
    createdAt = createdAt,
)
