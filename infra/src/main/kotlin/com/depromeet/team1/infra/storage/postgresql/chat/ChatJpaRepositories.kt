package com.depromeet.team1.infra.storage.postgresql.chat

import org.springframework.data.jpa.repository.JpaRepository

interface ChatJpaRepository : JpaRepository<ChatJpaEntity, Long>

interface ChatMessageJpaRepository : JpaRepository<ChatMessageJpaEntity, Long> {
    fun findByChatIdOrderById(chatId: Long): List<ChatMessageJpaEntity>
}

interface ChatMessageReferenceJpaRepository : JpaRepository<ChatMessageReferenceJpaEntity, ChatMessageReferenceId> {
    fun findByChatMessageIdOrderBySortOrder(chatMessageId: Long): List<ChatMessageReferenceJpaEntity>
}
