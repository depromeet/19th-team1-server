package com.depromeet.team1.api.web.chat

import com.depromeet.team1.api.web.common.ApiResponse
import com.depromeet.team1.api.web.common.CurrentMemberId
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController

@Tag(name = "채팅")
@RestController
class ChatController {
    @Operation(summary = "채팅 화면 불러오기")
    @GetMapping("/api/v1/chat/now")
    fun current(@Parameter(hidden = true) @CurrentMemberId memberId: Long): ApiResponse<ChatResponse> =
        ApiResponse(ChatResponse(chatId = 0, hasSavedItems = false, hasProcessingItems = false, hasMore = false))
}

data class ChatResponse(
    val chatId: Long,
    val hasSavedItems: Boolean,
    val hasProcessingItems: Boolean,
    val hasMore: Boolean,
)
