package com.pulsechat.app.model

enum class MessagePriority(val labelAr: String) {
    NORMAL("عادي"),
    URGENT("عاجل"),
    CONTEXT("سياق")
}

data class ChatMessage(
    val id: String,
    val senderId: String,
    val sender: String,
    val text: String,
    val priority: MessagePriority,
    val createdAt: Long,
    val expiresAt: Long?
)

data class ChatRoom(
    val id: String,
    val title: String,
    val isEphemeral: Boolean,
    val expiresAt: Long?,
    val ownerId: String,
    val code: String,
    val members: List<String>
)
