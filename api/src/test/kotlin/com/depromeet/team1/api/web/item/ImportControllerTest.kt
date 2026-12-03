package com.depromeet.team1.api.web.item

import com.depromeet.team1.api.config.SecurityConfig
import com.depromeet.team1.api.web.common.AuthenticationErrorEntryPoint
import com.depromeet.team1.api.web.common.TestJwt
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.context.annotation.Import
import org.springframework.http.HttpHeaders
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

/**
 * 가져오기 API(spec `be/api-import.md`)의 요청 모양 계약. 경로 · 응답 모양은 OpenApiDocsTest 가 본다.
 * 동작은 E3-1 · E3-7에서 채우고, 그때 서비스를 목으로 두고 응답을 확인하는 테스트를 더한다.
 */
@WebMvcTest(controllers = [ImportController::class])
@Import(SecurityConfig::class, AuthenticationErrorEntryPoint::class, TestJwt.DecoderConfig::class)
class ImportControllerTest {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Test
    fun `I-2 정리 상태 목록의 filter 가 정해진 값이 아니면 400 INVALID_INPUT 이다`() {
        mockMvc.perform(authorized(get("/api/v1/import/items").param("filter", "DONE")))
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
    }

    @Test
    fun `I-5 정리 상태 확인에 ids 가 없으면 400 INVALID_INPUT 이다`() {
        mockMvc.perform(authorized(get("/api/v1/import/items/status")))
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
    }

    @Test
    fun `토큰이 없으면 401 이다`() {
        mockMvc.perform(get("/api/v1/import/limits"))
            .andExpect(status().isUnauthorized)
    }

    private fun authorized(request: MockHttpServletRequestBuilder) =
        request.header(HttpHeaders.AUTHORIZATION, "Bearer ${TestJwt.token(42)}")
}
