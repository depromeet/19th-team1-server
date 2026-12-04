package com.depromeet.checkout.infra.storage.postgresql.chat

import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.IdClass
import jakarta.persistence.Table
import java.io.Serializable

/** PK 가 (chat_message_id, saved_item_id) 인 복합 키 테이블이다. */
@Entity
@Table(name = "chat_message_reference")
@IdClass(ChatMessageReferenceId::class)
class ChatMessageReferenceJpaEntity(
    @Id
    val chatMessageId: Long,
    @Id
    val savedItemId: Long,
    val sortOrder: Short,
    val cited: Boolean,
)

data class ChatMessageReferenceId(val chatMessageId: Long = 0, val savedItemId: Long = 0) : Serializable
