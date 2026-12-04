package com.depromeet.checkout.worker.schedule

import com.depromeet.checkout.core.chat.ChatAnswerService
import org.springframework.context.annotation.Conditional
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component

/**
 * 30초 넘게 만드는 중인 채팅 답변을 ERROR 로 끝낸다. 서버 재시작으로 사라진 답변도 여기서 끝난다.
 * 꺼져 있어도 채팅 화면을 읽을 때 같은 판정을 한다.
 */
@Component
@Conditional(SchedulerEnabledCondition::class)
class ChatStaleAnswerScheduler(private val chatAnswerService: ChatAnswerService) {
    @Scheduled(fixedDelayString = "\${chat.stale-answer-check-interval}")
    fun failStale() {
        chatAnswerService.failStale()
    }
}
