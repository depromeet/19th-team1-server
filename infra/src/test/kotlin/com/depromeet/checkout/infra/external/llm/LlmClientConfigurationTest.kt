package com.depromeet.checkout.infra.external.llm

import com.depromeet.checkout.core.common.error.AppException
import com.depromeet.checkout.core.llm.LlmClient
import com.depromeet.checkout.core.llm.LlmError
import com.depromeet.checkout.core.llm.LlmRequest
import com.depromeet.checkout.infra.external.llm.gemini.GeminiLlmClient
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@ExtendWith(OutputCaptureExtension::class)
class LlmClientConfigurationTest {
    // 실행 환경에 키 환경변수가 있어도 각 경우를 확인하도록 키는 테스트마다 직접 채우거나 비운다.
    private val runner = ApplicationContextRunner().withUserConfiguration(LlmClientConfiguration::class.java)

    @Test
    fun `키가 둘 다 있으면 Claude 에서 Gemini 로 넘어가는 구현 하나를 띄운다`() {
        runner
            .withInitializer { it.environment.setActiveProfiles("dev") }
            .withPropertyValues("anthropic.api-key=dummy-claude", "gemini.api-key=dummy-gemini")
            .run { context ->
                assertNull(context.startupFailure)
                assertEquals(1, context.getBeansOfType(LlmClient::class.java).size)
                assertIs<FallbackLlmClient>(context.getBean(LlmClient::class.java))
            }
    }

    @Test
    fun `Claude 키만 있으면 dev 에서도 기동하고 Claude 만 부른다`(output: CapturedOutput) {
        MockWebServer().use { claudeServer ->
            MockWebServer().use { geminiServer ->
                claudeServer.start()
                geminiServer.start()
                claudeServer.enqueue(
                    MockResponse.Builder()
                        .code(402)
                        .addHeader("Content-Type", "application/json")
                        .body("""{"type":"error","error":{"type":"billing_error","message":"m"}}""")
                        .build(),
                )
                runner
                    .withInitializer { it.environment.setActiveProfiles("dev") }
                    .withPropertyValues(
                        "anthropic.api-key=dummy-claude",
                        "anthropic.base-url=${claudeServer.url("/").toString().removeSuffix("/")}",
                        "gemini.api-key=",
                        "gemini.base-url=${geminiServer.url("/").toString().removeSuffix("/")}",
                    )
                    .run { context ->
                        assertNull(context.startupFailure)
                        assertEquals(1, context.getBeansOfType(LlmClient::class.java).size)

                        // 소진돼도 넘길 곳이 없으니 Gemini 를 부르지 않고, 소진 예외 대신 연동 실패로 끝난다.
                        val error = assertFailsWith<AppException> {
                            context.getBean(LlmClient::class.java).generate(LlmRequest(null, "프롬프트"))
                        }
                        assertEquals(LlmError.LLM_UNAVAILABLE, error.errorCode)
                        assertEquals(1, claudeServer.requestCount)
                        assertEquals(0, geminiServer.requestCount)
                    }
            }
        }

        assertTrue(output.out.contains("GEMINI_API_KEY"))
        assertFalse(output.out.contains("dummy-claude"), "키 값이 로그에 남았다")
    }

    @Test
    fun `Gemini 키만 있으면 dev 에서도 기동하고 Gemini 클라이언트 하나만 띄운다`(output: CapturedOutput) {
        runner
            .withInitializer { it.environment.setActiveProfiles("dev") }
            .withPropertyValues("anthropic.api-key=", "gemini.api-key=dummy-gemini")
            .run { context ->
                assertNull(context.startupFailure)
                assertEquals(1, context.getBeansOfType(LlmClient::class.java).size)
                assertIs<GeminiLlmClient>(context.getBean(LlmClient::class.java))
            }

        assertTrue(output.out.contains("ANTHROPIC_API_KEY"))
        assertFalse(output.out.contains("dummy-gemini"), "키 값이 로그에 남았다")
    }

    @Test
    fun `dev 와 prod 에서는 키가 둘 다 비어 있으면 기동하지 않는다`() {
        for (profile in listOf("dev", "prod")) {
            runner
                .withInitializer { it.environment.setActiveProfiles(profile) }
                .withPropertyValues("anthropic.api-key=", "gemini.api-key=")
                .run { context -> assertNotNull(context.startupFailure, "$profile 프로필은 기동에 실패해야 한다") }
        }
    }

    @Test
    fun `local 에서는 키가 둘 다 없어도 기동하고 경고를 남긴다`(output: CapturedOutput) {
        runner
            .withInitializer { it.environment.setActiveProfiles("local") }
            .withPropertyValues("anthropic.api-key=", "gemini.api-key=")
            .run { context ->
                assertNull(context.startupFailure)
                assertNotNull(context.getBean(LlmClient::class.java))
            }

        assertTrue(output.out.contains("ANTHROPIC_API_KEY"))
        assertTrue(output.out.contains("GEMINI_API_KEY"))
    }
}
