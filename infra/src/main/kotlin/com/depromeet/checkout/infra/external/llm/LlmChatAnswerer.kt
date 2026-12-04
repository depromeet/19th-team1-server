package com.depromeet.checkout.infra.external.llm

import com.depromeet.checkout.core.chat.ChatAnswerDraft
import com.depromeet.checkout.core.chat.ChatAnswerRequest
import com.depromeet.checkout.core.chat.ChatAnswerer
import com.depromeet.checkout.core.chat.ChatCandidate
import com.depromeet.checkout.core.common.error.AppException
import com.depromeet.checkout.core.item.Platform
import com.depromeet.checkout.core.llm.LlmError
import com.depromeet.checkout.core.llm.LlmPurpose
import com.depromeet.checkout.core.llm.LlmRequest
import com.depromeet.checkout.core.llm.LlmService
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import tools.jackson.core.JacksonException
import tools.jackson.databind.json.JsonMapper
import java.time.Duration
import java.time.ZoneId

/**
 * LLM 채팅 답변기. 질문과 찾은 저장물(제목 · 요약 · 주제어 · 메모 · 플랫폼 · 저장일)만 주고, 저장물만 근거로 답하게 한다.
 * 저장물은 번호(1부터)로 주고, LLM 이 답한 번호를 저장물 ID 로 바꾼다. 후보 밖의 번호는 버린다.
 *
 * 호출은 [LlmService] 를 거쳐 사용량 상한 검사와 사용량 기록(CHAT)을 한다. 응답 타임아웃은 [chatTimeout] 이고,
 * 답변을 30초 넘게 만드는 중이면 실패로 끝내는 기준보다 짧게 둔다. 질문 · 답변 원문은 로그 · 예외 메시지에 남기지 않는다.
 */
@Component
class LlmChatAnswerer(
    private val llmService: LlmService,
    @Value("\${llm.chat-timeout}") private val chatTimeout: Duration,
) : ChatAnswerer {
    override fun answer(request: ChatAnswerRequest): ChatAnswerDraft {
        val response = llmService.generate(
            memberId = request.memberId,
            purpose = LlmPurpose.CHAT,
            request = LlmRequest(SYSTEM_PROMPT, prompt(request), timeout = chatTimeout),
            chatMessageId = request.chatMessageId,
        )
        val root = try {
            JSON.readTree(response.text.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim())
        } catch (e: JacksonException) {
            throw invalid("JSON 아님 ${e.javaClass.simpleName}")
        }
        val content = root.path("answer").asString("").trim().ifBlank { throw invalid("답변 없음") }
        val cited = root.path("cited").takeIf { it.isArray }?.values()
            ?.mapNotNull { node -> node.asInt(0).takeIf { it in 1..request.candidates.size } }
            ?.map { request.candidates[it - 1].savedItemId }
            ?.distinct()
            .orEmpty()
        return ChatAnswerDraft(content, cited)
    }

    private fun prompt(request: ChatAnswerRequest): String = buildString {
        appendLine("질문: ${request.question}")
        appendLine()
        appendLine("저장물:")
        request.candidates.forEachIndexed { index, candidate -> appendLine(describe(index + 1, candidate)) }
    }

    private fun describe(number: Int, candidate: ChatCandidate): String = listOfNotNull(
        "[$number] 제목: ${candidate.title?.takeIf { it.isNotBlank() } ?: "없음"}",
        "플랫폼: ${platformName(candidate.platform)}",
        "저장일: ${candidate.savedAt.atZone(ZONE).toLocalDate()}",
        candidate.summary?.takeIf { it.isNotBlank() }?.let { "요약: $it" },
        candidate.keywords.takeIf { it.isNotEmpty() }?.let { "주제어: ${it.joinToString(", ")}" },
        candidate.memo?.takeIf { it.isNotBlank() }?.let { "메모: $it" },
    ).joinToString(" / ")

    private fun platformName(platform: Platform): String = when (platform) {
        Platform.YOUTUBE -> "유튜브"
        Platform.BLOG -> "블로그"
        Platform.NOTION -> "노션"
        Platform.OTHER -> "웹"
    }

    private fun invalid(reason: String) = AppException(LlmError.LLM_UNAVAILABLE, "chat answer format $reason")

    companion object {
        private val ZONE: ZoneId = ZoneId.of("Asia/Seoul")
        private val JSON: JsonMapper = JsonMapper.builder().build()

        // 답변 서식 · 말투(UX 라이팅 가이드)는 #77 에서 다듬는다.
        private val SYSTEM_PROMPT = """
            사용자가 저장해 둔 링크(저장물) 안에서만 질문에 답한다. 한국어 존댓말로 짧게 답한다.
            - 주어진 저장물의 내용(제목, 요약, 주제어, 메모)만 근거로 한다. 저장물에 없는 사실을 지어내지 않는다.
            - 저장물의 요약 수준까지만 답한다. 원문에 있을 법한 자세한 내용은 추측하지 않는다.
            - 질문과 관련 있는 저장물이 없으면 cited 를 빈 배열로 둔다.
            - 링크, 이미지, 표는 쓰지 않는다.
            다른 말 없이 JSON 객체 하나만 답한다. 형식: {"answer": "답변 글", "cited": [답변에 쓴 저장물 번호]}
        """.trimIndent()
    }
}
