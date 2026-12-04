package com.depromeet.checkout.core.item

/** 재분류 요청(S-9) 결과. [reclassify] 는 받아들였으므로 늘 [ItemReclassifyState.IN_PROGRESS] 다. */
data class ItemReclassifyResult(val reclassify: ItemReclassifyState, val limit: ItemDailyLimit)

/** [ItemWriteService.reclassify] 가 만든 재분류 작업과 이 요청까지 센 오늘 재분류 횟수. */
data class ItemReclassifyOutcome(val jobId: Long, val used: Int)
