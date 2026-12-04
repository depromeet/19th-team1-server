package com.depromeet.checkout.core.metric

/** 메모리에 이벤트를 쌓는 [BehaviorEventRepository]. [failing] 이 참이면 저장할 때 예외를 던진다(DB 장애 흉내). */
class FakeBehaviorEventRepository : BehaviorEventRepository {
    private val events = mutableListOf<BehaviorEvent>()
    var failing = false

    override fun save(event: BehaviorEvent) {
        check(!failing) { "행동 이벤트 저장 실패(테스트)" }
        events += event
    }

    /** 테스트 확인용: 저장한 이벤트 전체. */
    fun all(): List<BehaviorEvent> = events.toList()
}
