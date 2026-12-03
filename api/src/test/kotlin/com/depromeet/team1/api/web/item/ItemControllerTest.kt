package com.depromeet.team1.api.web.item

import com.depromeet.team1.api.config.SecurityConfig
import com.depromeet.team1.api.web.common.AuthenticationErrorEntryPoint
import com.depromeet.team1.api.web.common.TestJwt
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.context.annotation.Import
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActions
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import kotlin.test.assertTrue

/**
 * 컬렉션 · 저장물 상세 API(spec `be/api-collection.md`)의 요청 모양 계약. 경로 · 응답 모양은 OpenApiDocsTest 가 본다.
 * 동작은 E3-2 ~ E3-6 · E4-7에서 채우고, 그때 서비스를 목으로 두고 응답을 확인하는 테스트를 더한다.
 */
@WebMvcTest(controllers = [ItemController::class])
@Import(SecurityConfig::class, AuthenticationErrorEntryPoint::class, TestJwt.DecoderConfig::class)
class ItemControllerTest {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Test
    fun `S-2 목록의 filter 가 정해진 값이 아니면 400 INVALID_INPUT 이다`() {
        mockMvc.perform(authorized(get("/api/v1/items").param("filter", "UNCLASSIFIED")))
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
    }

    @Test
    fun `S-4 원문 열기는 모르는 entryPath 도 받아들인다`() {
        mockMvc.perform(authorized(post("/api/v1/items/55/open")).json("""{"entryPath":"HOME"}"""))
            .andExpectAccepted()
    }

    @Test
    fun `S-4 원문 열기에 entryPath 가 없으면 400 INVALID_INPUT 이다`() {
        mockMvc.perform(authorized(post("/api/v1/items/55/open")).json("{}"))
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
    }

    @Test
    fun `S-11 조회 기록에 entryPath 가 없으면 400 INVALID_INPUT 이다`() {
        mockMvc.perform(authorized(post("/api/v1/items/55/view")).json("""{"entryPath":null}"""))
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
    }

    @Test
    fun `S-11 조회 기록은 모르는 entryPath 도 받아들인다`() {
        mockMvc.perform(authorized(post("/api/v1/items/55/view")).json("""{"entryPath":"SEARCH"}"""))
            .andExpectAccepted()
    }

    @Test
    fun `S-6 memo 키가 없으면 400 INVALID_INPUT 이다`() {
        mockMvc.perform(authorized(post("/api/v1/items/55/memo")).json("{}"))
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
    }

    @Test
    fun `S-6 memo 가 null 이면 지우기 요청으로 받아들인다`() {
        mockMvc.perform(authorized(post("/api/v1/items/55/memo")).json("""{"memo":null}"""))
            .andExpectAccepted()
    }

    @Test
    fun `S-7 없는 카테고리를 고르면 400 INVALID_INPUT 이다`() {
        mockMvc.perform(authorized(post("/api/v1/items/55/category")).json("""{"category":"MUSIC"}"""))
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
    }

    @Test
    fun `저장물 ID 가 숫자가 아니면 400 INVALID_INPUT 이다`() {
        mockMvc.perform(authorized(get("/api/v1/items/abc")))
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
    }

    @Test
    fun `토큰이 없으면 401 이다`() {
        mockMvc.perform(get("/api/v1/items/summary"))
            .andExpect(status().isUnauthorized)
    }

    private fun authorized(request: MockHttpServletRequestBuilder) =
        request.header(HttpHeaders.AUTHORIZATION, "Bearer ${TestJwt.token(42)}")

    private fun MockHttpServletRequestBuilder.json(body: String) = contentType(MediaType.APPLICATION_JSON).content(body)

    /** 요청을 받아들인다: 동작이 생기기 전에는 501, 생긴 뒤에는 그 API 의 성공 응답(2xx)이다. 4xx · 500 이면 실패한다. */
    private fun ResultActions.andExpectAccepted() = andExpect {
        val status = HttpStatus.valueOf(it.response.status)
        assertTrue(status.is2xxSuccessful || status == HttpStatus.NOT_IMPLEMENTED, "status=$status")
    }
}
