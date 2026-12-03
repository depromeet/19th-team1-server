package com.depromeet.team1.api.web.item

import com.depromeet.team1.api.config.SecurityConfig
import com.depromeet.team1.api.web.common.AuthenticationErrorEntryPoint
import com.depromeet.team1.api.web.common.TestJwt
import com.depromeet.team1.core.common.error.AppException
import com.depromeet.team1.core.item.ImportCard
import com.depromeet.team1.core.item.ImportChip
import com.depromeet.team1.core.item.ImportLimits
import com.depromeet.team1.core.item.ItemDailyLimit
import com.depromeet.team1.core.item.ItemError
import com.depromeet.team1.core.item.ItemSaveResult
import com.depromeet.team1.core.item.ItemService
import com.depromeet.team1.core.item.Platform
import com.depromeet.team1.core.member.AuthError
import org.junit.jupiter.api.Test
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.willThrow
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.context.annotation.Import
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.time.Instant

/**
 * 가져오기 API(spec `be/api-import.md`). 서비스를 목으로 두고 요청 · 응답 변환을 본다. 경로 · 응답 모양은 OpenApiDocsTest 가 본다.
 * I-2 · I-3 · I-5 는 E3-7 에서 동작을 채운다.
 */
@WebMvcTest(controllers = [ImportController::class])
@Import(SecurityConfig::class, AuthenticationErrorEntryPoint::class, TestJwt.DecoderConfig::class)
class ImportControllerTest {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @MockitoBean
    private lateinit var itemService: ItemService

    @Test
    fun `I-1 새로 저장하면 201 과 정리 전 카드와 저장 한도를 준다`() {
        given(itemService.save(42, "보기 https://www.coupang.com/vp/1", "메모"))
            .willReturn(
                ItemSaveResult(alreadySaved = false, card = card(), saveLimit = ItemDailyLimit(4, 20, RESET_AT)),
            )

        mockMvc.perform(
            authorized(post("/api/v1/items")).json("""{"url":"보기 https://www.coupang.com/vp/1","memo":"메모"}"""),
        )
            .andExpect(status().isCreated)
            .andExpect(jsonPath("$.data.alreadySaved").value(false))
            .andExpect(jsonPath("$.data.item.itemId").value(41))
            .andExpect(jsonPath("$.data.item.originalUrl").value("https://www.coupang.com/vp/1"))
            .andExpect(jsonPath("$.data.item.title").value("쿠팡"))
            .andExpect(jsonPath("$.data.item.platform").value("OTHER"))
            .andExpect(jsonPath("$.data.item.platformName").value("쿠팡"))
            .andExpect(jsonPath("$.data.item.chip").value("PENDING"))
            .andExpect(jsonPath("$.data.item.failReason").value(null as Any?))
            .andExpect(jsonPath("$.data.item.retryable").value(false))
            .andExpect(jsonPath("$.data.item.memoNeeded").value(false))
            .andExpect(jsonPath("$.data.item.reclassifying").value(false))
            .andExpect(jsonPath("$.data.item.requestedAt").value("2026-12-12T03:00:00Z"))
            .andExpect(jsonPath("$.data.item.savedAt").value("2026-12-12T03:00:00Z"))
            .andExpect(jsonPath("$.data.saveLimit.used").value(4))
            .andExpect(jsonPath("$.data.saveLimit.limit").value(20))
            .andExpect(jsonPath("$.data.saveLimit.resetAt").value("2026-12-12T15:00:00Z"))
    }

    @Test
    fun `I-1 이미 저장한 링크면 200 과 기존 저장물의 카드를 준다`() {
        given(itemService.save(42, "https://www.coupang.com/vp/1", null))
            .willReturn(
                ItemSaveResult(
                    alreadySaved = true,
                    card = card(chip = null),
                    saveLimit = ItemDailyLimit(3, 20, RESET_AT),
                ),
            )

        mockMvc.perform(authorized(post("/api/v1/items")).json("""{"url":"https://www.coupang.com/vp/1"}"""))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.data.alreadySaved").value(true))
            .andExpect(jsonPath("$.data.item.chip").value(null as Any?))
            .andExpect(jsonPath("$.data.saveLimit.used").value(3))
    }

    @Test
    fun `I-1 서비스가 거절하면 그 에러 코드의 상태로 응답한다`() {
        listOf(
            AuthError.AUTH_TERMS_AGREEMENT_REQUIRED to 403,
            ItemError.ITEM_INVALID_URL to 400,
            ItemError.ITEM_URL_TOO_LONG to 400,
            ItemError.ITEM_MEMO_TOO_LONG to 400,
            ItemError.ITEM_SAVE_LIMIT_EXCEEDED to 429,
        ).forEach { (error, httpStatus) ->
            willThrow(AppException(error)).given(itemService).save(42, "x", null)

            mockMvc.perform(authorized(post("/api/v1/items")).json("""{"url":"x"}"""))
                .andExpect(status().`is`(httpStatus))
                .andExpect(jsonPath("$.code").value(error.name))
        }
    }

    @Test
    fun `I-4 오늘 남은 한도를 준다`() {
        given(itemService.limits(42)).willReturn(
            ImportLimits(
                save = ItemDailyLimit(3, 20, RESET_AT),
                retry = ItemDailyLimit(0, 5, RESET_AT),
                reclassify = ItemDailyLimit(0, 5, RESET_AT),
            ),
        )

        mockMvc.perform(authorized(get("/api/v1/import/limits")))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.data.save.used").value(3))
            .andExpect(jsonPath("$.data.save.limit").value(20))
            .andExpect(jsonPath("$.data.save.resetAt").value("2026-12-12T15:00:00Z"))
            .andExpect(jsonPath("$.data.retry.used").value(0))
            .andExpect(jsonPath("$.data.retry.limit").value(5))
            .andExpect(jsonPath("$.data.reclassify.limit").value(5))
    }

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

    private fun MockHttpServletRequestBuilder.json(body: String) = contentType(MediaType.APPLICATION_JSON).content(body)

    private fun card(chip: ImportChip? = ImportChip.PENDING) = ImportCard(
        itemId = 41,
        originalUrl = "https://www.coupang.com/vp/1",
        title = "쿠팡",
        platform = Platform.OTHER,
        platformName = "쿠팡",
        chip = chip,
        failReason = null,
        retryable = false,
        memoNeeded = false,
        reclassifying = false,
        requestedAt = SAVED_AT,
        savedAt = SAVED_AT,
    )

    companion object {
        private val SAVED_AT = Instant.parse("2026-12-12T03:00:00Z")
        private val RESET_AT = Instant.parse("2026-12-12T15:00:00Z")
    }
}
