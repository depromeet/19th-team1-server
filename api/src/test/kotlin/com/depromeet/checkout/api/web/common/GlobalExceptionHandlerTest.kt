package com.depromeet.checkout.api.web.common

import com.depromeet.checkout.core.common.error.AppException
import com.depromeet.checkout.core.common.error.CommonError
import com.depromeet.checkout.core.item.ItemError
import com.depromeet.checkout.core.member.AuthError
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RestController
import kotlin.test.assertTrue

/** 응답 형식 규약 검사. DB 없이 컨트롤러와 예외 처리기만 띄운다. */
@ExtendWith(OutputCaptureExtension::class)
class GlobalExceptionHandlerTest {
    private val mockMvc: MockMvc =
        MockMvcBuilders
            .standaloneSetup(SampleController())
            .setControllerAdvice(GlobalExceptionHandler())
            .build()

    @Test
    fun `성공 응답은 data 로 감싼다`() {
        mockMvc
            .perform(get("/sample/ok"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.data.name").value("sample"))
    }

    @Test
    fun `AppException 은 에러 코드의 분류로 상태 코드를 정한다`() {
        mockMvc
            .perform(get("/sample/not-found"))
            .andExpect(status().isNotFound)
            .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"))
            .andExpect(jsonPath("$.message").value(CommonError.RESOURCE_NOT_FOUND.message))
    }

    @Test
    fun `인증 실패 분류의 AppException 은 401 로 응답한다`() {
        mockMvc
            .perform(get("/sample/unauthorized"))
            .andExpect(status().isUnauthorized)
            .andExpect(jsonPath("$.code").value("AUTH_INVALID_REFRESH_TOKEN"))
    }

    @Test
    fun `권한 없음 분류의 AppException 은 403 으로 응답한다`() {
        mockMvc
            .perform(get("/sample/forbidden"))
            .andExpect(status().isForbidden)
            .andExpect(jsonPath("$.code").value("AUTH_TERMS_AGREEMENT_REQUIRED"))
    }

    @Test
    fun `한도 초과 분류의 AppException 은 429 로 응답한다`() {
        mockMvc
            .perform(get("/sample/too-many-requests"))
            .andExpect(status().isTooManyRequests)
            .andExpect(jsonPath("$.code").value("ITEM_SAVE_LIMIT_EXCEEDED"))
    }

    @Test
    fun `아직 동작이 없는 API 는 501 NOT_IMPLEMENTED 로 응답한다`() {
        mockMvc
            .perform(get("/sample/not-implemented"))
            .andExpect(status().isNotImplemented)
            .andExpect(jsonPath("$.code").value("NOT_IMPLEMENTED"))
            .andExpect(jsonPath("$.message").value(CommonError.NOT_IMPLEMENTED.message))
    }

    @Test
    fun `아직 동작이 없는 API 의 501 은 알림 대상인 ERROR 가 아니라 WARN 으로 기록한다`(output: CapturedOutput) {
        mockMvc.perform(get("/sample/not-implemented"))

        val line = output.out.lines().single { it.contains("[NOT_IMPLEMENTED]") }
        assertTrue(line.contains("WARN"), line)
    }

    @Test
    fun `예상하지 못한 예외는 500 으로 응답하고 내부 메시지를 노출하지 않는다`() {
        mockMvc
            .perform(get("/sample/unexpected"))
            .andExpect(status().isInternalServerError)
            .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
            .andExpect(jsonPath("$.message").value(CommonError.INTERNAL_ERROR.message))
    }

    @Test
    fun `읽을 수 없는 요청 본문은 400 으로 응답한다`() {
        mockMvc
            .perform(post("/sample/body").contentType(MediaType.APPLICATION_JSON).content("{ broken"))
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
    }

    @Test
    fun `지원하지 않는 요청 방식은 405 로 응답한다`() {
        mockMvc
            .perform(post("/sample/ok"))
            .andExpect(status().isMethodNotAllowed)
            .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
    }

    @Test
    fun `Spring 이 던지는 그 밖의 예외는 그 예외의 상태 코드를 따른다`() {
        mockMvc
            .perform(post("/sample/body").contentType(MediaType.TEXT_PLAIN).content("text"))
            .andExpect(status().isUnsupportedMediaType)
            .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
    }

    @RestController
    class SampleController {
        @GetMapping("/sample/ok")
        fun ok() = ApiResponse(mapOf("name" to "sample"))

        @GetMapping("/sample/not-found")
        fun notFound(): ApiResponse<Unit> = throw AppException(CommonError.RESOURCE_NOT_FOUND, "sample id=1")

        @GetMapping("/sample/unauthorized")
        fun unauthorized(): ApiResponse<Unit> = throw AppException(AuthError.AUTH_INVALID_REFRESH_TOKEN, "sample")

        @GetMapping("/sample/forbidden")
        fun forbidden(): ApiResponse<Unit> = throw AppException(AuthError.AUTH_TERMS_AGREEMENT_REQUIRED, "sample")

        @GetMapping("/sample/too-many-requests")
        fun tooManyRequests(): ApiResponse<Unit> = throw AppException(ItemError.ITEM_SAVE_LIMIT_EXCEEDED, "sample")

        @GetMapping("/sample/not-implemented")
        fun notImplemented(): ApiResponse<Unit> = throw AppException(CommonError.NOT_IMPLEMENTED, "sample")

        @GetMapping("/sample/unexpected")
        fun unexpected(): ApiResponse<Unit> = throw IllegalStateException("내부 상태 메시지")

        @PostMapping("/sample/body")
        fun body(@RequestBody body: Map<String, String>) = ApiResponse(body)
    }
}
