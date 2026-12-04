package com.depromeet.checkout.infra.storage.postgresql.chat

import com.depromeet.checkout.core.chat.ChatMessageFailCode
import com.depromeet.checkout.core.chat.ChatMessageRole
import com.depromeet.checkout.core.chat.ChatMessageStatus
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant

@Entity
@Table(name = "chat_message")
class ChatMessageJpaEntity(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long?,
    val chatId: Long,
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    val role: ChatMessageRole,
    @Column(columnDefinition = "text")
    val content: String,
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    val status: ChatMessageStatus,
    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    val failCode: ChatMessageFailCode?,
    val attempt: Int,
    val createdAt: Instant,
    val updatedAt: Instant,
)
