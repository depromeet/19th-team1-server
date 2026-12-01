package com.depromeet.team1.infra.storage.postgresql.chat

import com.depromeet.team1.core.chat.ChatMessage
import com.depromeet.team1.core.chat.ChatMessageReference
import com.depromeet.team1.core.chat.ChatMessageRepository
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional

@Repository
class JpaChatMessageRepository(
    private val messageJpaRepository: ChatMessageJpaRepository,
    private val referenceJpaRepository: ChatMessageReferenceJpaRepository,
) : ChatMessageRepository {
    @Transactional
    override fun save(message: ChatMessage): ChatMessage =
        messageJpaRepository.saveAndFlush(message.toEntity()).toDomain()

    override fun findById(id: Long): ChatMessage? = messageJpaRepository.findById(id).orElse(null)?.toDomain()

    override fun findByChatId(chatId: Long): List<ChatMessage> =
        messageJpaRepository.findByChatIdOrderById(chatId).map { it.toDomain() }

    @Transactional
    override fun saveReferences(references: List<ChatMessageReference>): List<ChatMessageReference> =
        referenceJpaRepository.saveAll(references.map { it.toEntity() }).map { it.toDomain() }

    override fun findReferences(chatMessageId: Long): List<ChatMessageReference> =
        referenceJpaRepository.findByChatMessageIdOrderBySortOrder(chatMessageId).map { it.toDomain() }
}
