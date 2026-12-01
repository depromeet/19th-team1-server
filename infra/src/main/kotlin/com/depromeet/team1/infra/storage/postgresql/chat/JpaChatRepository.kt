package com.depromeet.team1.infra.storage.postgresql.chat

import com.depromeet.team1.core.chat.Chat
import com.depromeet.team1.core.chat.ChatRepository
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional

@Repository
class JpaChatRepository(private val chatJpaRepository: ChatJpaRepository) : ChatRepository {
    @Transactional
    override fun save(chat: Chat): Chat = chatJpaRepository.saveAndFlush(chat.toEntity()).toDomain()

    override fun findById(id: Long): Chat? = chatJpaRepository.findById(id).orElse(null)?.toDomain()
}
