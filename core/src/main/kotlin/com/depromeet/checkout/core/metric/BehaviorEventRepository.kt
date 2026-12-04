package com.depromeet.checkout.core.metric

interface BehaviorEventRepository {
    fun save(event: BehaviorEvent)
}
