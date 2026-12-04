package com.depromeet.checkout.worker.job

import com.depromeet.checkout.core.chat.ChatAnswerRunner
import com.depromeet.checkout.core.chat.ChatAnswerService
import org.slf4j.LoggerFactory
import java.time.Duration
import java.util.concurrent.ExecutorService
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit

/**
 * 채팅 답변을 같은 프로세스의 스레드에서 만든다. 동시에 만드는 수는 [concurrency] 를 넘지 않고, 넘은 답변은 칸이 빌 때까지 기다린다.
 * 기다리다 30초가 지나면 예약 작업이나 읽기가 그 답변을 실패로 끝내고, 차례가 와도 [ChatAnswerService.generate] 가 건너뛴다.
 */
class ExecutorChatAnswerRunner(
    private val service: ChatAnswerService,
    concurrency: Int,
    private val executor: ExecutorService,
) : ChatAnswerRunner {
    init {
        require(concurrency >= 1) { "동시 실행 수는 1 이상이다" }
    }

    private val slots = Semaphore(concurrency)

    override fun start(messageId: Long, attempt: Int) {
        executor.execute {
            slots.acquire()
            try {
                service.generate(messageId, attempt)
            } catch (e: Exception) {
                // 실패로 기록하지 못한 답변은 30초 뒤 실패로 끝난다. 예외 메시지에 사용자 데이터가 있을 수 있어 종류만 남긴다.
                log.warn("답변 실행 중 오류: messageId={}, cause={}", messageId, e.javaClass.simpleName)
            } finally {
                slots.release()
            }
        }
    }

    /** 새 실행을 받지 않고, 진행 중인 실행을 [wait] 만큼 기다린 뒤 멈춘다. 끝나지 못한 답변은 30초 뒤 실패로 끝난다. */
    fun shutdown(wait: Duration) {
        executor.shutdown()
        if (!executor.awaitTermination(wait.toMillis(), TimeUnit.MILLISECONDS)) executor.shutdownNow()
    }

    /** 애플리케이션이 멈출 때 Spring 이 부른다. */
    fun close() = shutdown(SHUTDOWN_WAIT)

    companion object {
        private val SHUTDOWN_WAIT: Duration = Duration.ofSeconds(10)
        private val log = LoggerFactory.getLogger(ExecutorChatAnswerRunner::class.java)
    }
}
