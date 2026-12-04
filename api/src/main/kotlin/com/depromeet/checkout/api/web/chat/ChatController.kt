package com.depromeet.checkout.api.web.chat

import com.depromeet.checkout.api.web.common.ApiResponse
import com.depromeet.checkout.api.web.common.CurrentMemberId
import com.depromeet.checkout.core.chat.ChatService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@Tag(name = "채팅")
@RestController
@RequestMapping("/api/v1/chats")
class ChatController(private val chatService: ChatService) {
    @Operation(
        summary = "C-1 채팅 화면 불러오기",
        description = "대화가 없어도 200 이고 chatId 가 null 이다. limit 은 1~100(기본 50).",
    )
    @GetMapping("/current")
    fun current(
        @Parameter(hidden = true) @CurrentMemberId memberId: Long,
        @Parameter(description = "이 메시지보다 앞의 메시지를 받는다. 없으면 가장 최근부터") @RequestParam(required = false) before: Long?,
        @RequestParam(defaultValue = "50") limit: Int,
    ): ApiResponse<ChatScreenResponse> =
        ApiResponse(ChatScreenResponse.from(chatService.current(memberId, before, limit)))

    @Operation(
        summary = "C-2 질문 보내기",
        description = "질문과 만드는 중인 답변을 저장하고 바로 응답한다. 하루 한도를 넘었으면 201 이고 답변이 FAILED + LIMIT_EXCEEDED 다. " +
            "400 INVALID_INPUT, 403 AUTH_TERMS_AGREEMENT_REQUIRED, 409 CHAT_ANSWER_IN_PROGRESS · CHAT_NO_SAVED_ITEM.",
    )
    @PostMapping("/current/messages")
    @ResponseStatus(HttpStatus.CREATED)
    fun ask(
        @Parameter(hidden = true) @CurrentMemberId memberId: Long,
        @RequestBody request: ChatQuestionRequest,
    ): ApiResponse<ChatAskResponse> = ApiResponse(ChatAskResponse.from(chatService.ask(memberId, request.content)))

    @Operation(
        summary = "C-3 답변 하나 다시 불러오기",
        description = "답변을 기다리는 동안 2~3초마다 부른다. 404 CHAT_MESSAGE_NOT_FOUND.",
    )
    @GetMapping("/current/messages/{messageId}")
    fun message(
        @Parameter(hidden = true) @CurrentMemberId memberId: Long,
        @PathVariable messageId: Long,
    ): ApiResponse<ChatMessageDetailResponse> =
        ApiResponse(ChatMessageDetailResponse.from(chatService.findMessage(memberId, messageId)))

    @Operation(
        summary = "C-4 다시 묻기",
        description = "실패한 답변을 GENERATING 으로 되돌린다. 하루 한도를 넘었으면 200 이고 FAILED + LIMIT_EXCEEDED 다. " +
            "403 AUTH_TERMS_AGREEMENT_REQUIRED, 404 CHAT_MESSAGE_NOT_FOUND, 409 CHAT_RETRY_NOT_ALLOWED.",
    )
    @PostMapping("/current/messages/{messageId}/retry")
    fun retry(
        @Parameter(hidden = true) @CurrentMemberId memberId: Long,
        @PathVariable messageId: Long,
    ): ApiResponse<ChatMessageDetailResponse> =
        ApiResponse(ChatMessageDetailResponse.from(chatService.retry(memberId, messageId)))

    @Operation(
        summary = "C-5 새 대화 시작하기",
        description = "지금 대화를 비운다. 대화가 없어도 204. 하루 한도는 그대로다. 409 CHAT_ANSWER_IN_PROGRESS.",
    )
    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun startNew(@Parameter(hidden = true) @CurrentMemberId memberId: Long) {
        chatService.startNew(memberId)
    }
}
