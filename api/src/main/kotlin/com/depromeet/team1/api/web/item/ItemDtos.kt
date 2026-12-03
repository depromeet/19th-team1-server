package com.depromeet.team1.api.web.item

import com.depromeet.team1.core.item.Category
import com.depromeet.team1.core.item.Platform
import com.depromeet.team1.core.item.ProcessStatus
import com.fasterxml.jackson.annotation.JsonProperty
import io.swagger.v3.oas.annotations.media.ArraySchema
import io.swagger.v3.oas.annotations.media.Schema
import java.time.Instant

// 컬렉션 · 저장물 상세 API(spec `be/api-collection.md`)의 요청 · 응답 모양. 동작은 E3-2 ~ E3-6 · E4-7에서 채운다.

/** S-2 목록의 필터. 세 목록 모두 저장한 시각 순이다. */
enum class ItemFilter { ALL, UNCONFIRMED, BOOKMARKED }

/** 저장물 카드 유형 (PRD 4-3). 서버가 정한다. */
enum class ItemCardType {
    /** 제목 + 썸네일 */
    A,

    /** 제목만 */
    B,

    /** 제목 없음(링크만). S-3 linkOnly 와 같은 기준 */
    C,
}

/** S-3 [다시 정리하기] 버튼 상태. 위에 있는 값이 먼저다. */
enum class ItemRetryState {
    /** 버튼 없음: 정리 실패가 아님, 원문 접근 제한(ACCESS_DENIED) */
    HIDDEN,

    /** 비활성과 이유: 하루 한도 초과(DAILY_LIMIT)로 실패한 날. 한국 시간 자정에 풀린다 */
    WAIT_NEXT_DAY,

    /** 비활성과 이유: 오늘 다시 정리 5번을 다 씀 */
    LIMIT_REACHED,

    /** 누를 수 있음: 일시적 오류, 하루 한도 초과로 실패하고 날이 지남 */
    AVAILABLE,
}

/** S-3 재분류 버튼 상태. 위에 있는 값이 먼저다. */
enum class ItemReclassifyState {
    /** 버튼 없음: 카테고리를 직접 고름, AI 가 분류함, 정리 실패 */
    HIDDEN,

    /** 비활성과 안내: 정리 전 · 정리 중 */
    NOT_READY,

    /** 로딩 "분류 중", 비활성: 재분류 중 */
    IN_PROGRESS,

    /** 비활성과 이유: 오늘 재분류 5번을 다 씀 */
    LIMIT_REACHED,

    /** 누를 수 있음: 정리가 끝난 미분류 저장물('링크만' 포함) */
    AVAILABLE,
}

@Schema(description = "저장물 카드 (ItemCard). 카테고리와 원문 주소는 넣지 않는다")
data class ItemCardResponse(
    val itemId: Long,
    @Schema(description = "A 제목 + 썸네일, B 제목만, C 제목 없음(링크만). 서버가 정한다")
    val cardType: ItemCardType,
    @Schema(description = "없으면 null")
    val title: String?,
    @Schema(description = "없으면 null(대체 이미지)")
    val thumbnailUrl: String?,
    @Schema(description = "C 유형 카드의 플랫폼 이름에 쓴다")
    val platform: Platform,
    @Schema(description = "저장한 시각")
    val savedAt: Instant,
    @Schema(description = "없으면 null. C 유형 카드가 보여 준다")
    val memo: String?,
    @Schema(description = "거짓이면 \"미확인\" 표시")
    val confirmed: Boolean,
    val bookmarked: Boolean,
)

data class ItemSummaryResponse(
    val unconfirmed: ItemUnconfirmedSummaryResponse,
    @Schema(description = "전체 개수. 0 이면 0개 화면을 그린다")
    val total: ItemCountResponse,
    val bookmarked: ItemCountResponse,
    @Schema(description = "최근 저장한 정보. 최근 저장순 최대 4개, 기간 조건 없음")
    val recent: List<ItemCardResponse>,
)

data class ItemUnconfirmedSummaryResponse(
    val count: Long,
    @Schema(description = "미확인 저장물 중 가장 최근에 저장한 시각. 미확인이 없으면 null")
    val lastSavedAt: Instant?,
    @ArraySchema(
        arraySchema = Schema(
            description = "가장 최근 미확인 저장물 2개의 썸네일, 최근 것부터. 이미지가 없는 저장물 자리는 null(대체 이미지). " +
                "미확인이 2개보다 적으면 그 개수만",
        ),
        schema = Schema(types = ["string", "null"]),
    )
    val thumbnailUrls: List<String?>,
)

data class ItemCountResponse(val count: Long)

data class ItemCardPageResponse(
    @Schema(
        description = "이 필터의 전체 개수. 첫 페이지(cursor 없이 부름)에만 주고, 이어 받는 페이지는 null 이다",
    )
    val count: Long?,
    @Schema(description = "최근 저장순")
    val items: List<ItemCardResponse>,
    @Schema(description = "다음 페이지 커서. null 이면 끝이다. 웹은 해석하지 않고 그대로 돌려보낸다")
    val nextCursor: String?,
)

@Schema(description = "카테고리")
data class CategoryResponse(
    val code: Category,
    @Schema(description = "화면에 보여 줄 이름", example = "맛집·장소")
    val name: String,
)

data class ItemDetailResponse(
    val itemId: Long,
    val title: String?,
    val thumbnailUrl: String?,
    val platform: Platform,
    val savedAt: Instant,
    @Schema(
        description = "원문 보기로 여는 주소. 시작 시점이 있는 유튜브 영상이면 서버가 t=N(초)을 붙여서 준다. " +
            "주소에 이미 t 가 있으면 그대로 둔다",
    )
    val originalUrl: String,
    val confirmed: Boolean,
    val bookmarked: Boolean,
    val memo: String?,
    @Schema(description = "null 이면 \"미분류\"")
    val category: CategoryResponse?,
    @Schema(
        description = "PENDING 정리 전, PROCESSING 정리 중, DONE 정리 완료(재분류 중 포함), FAILED 정리 실패. " +
            "동의를 철회한 동안 정리 중이던 저장물은 PENDING 이다",
    )
    val processStatus: ProcessStatus,
    @Schema(description = "정리 실패 원인. 정리 실패가 아니면 null")
    val failReason: ItemFailReason?,
    @Schema(description = "[다시 정리하기] 버튼 상태. 동의를 철회해도 그대로다")
    val retry: ItemRetryState,
    @Schema(
        description = "참이면 \"링크만 저장된 자료예요\". 정리가 끝났는데 제목이 없는 저장물이다. " +
            "목록의 C 유형과 같은 기준이고, 정리 실패 저장물은 거짓이다",
    )
    val linkOnly: Boolean,
    @Schema(description = "재분류 버튼 상태. 동의를 철회해도 그대로다")
    val reclassify: ItemReclassifyState,
)

data class ItemOpenRequest(
    @Schema(
        description = "누른 곳. DETAIL 저장물 상세의 원문 보기, CHAT 채팅의 관련 저장물. 모르는 값이어도 확인은 하고 기록만 건너뛴다",
        example = "DETAIL",
        requiredMode = Schema.RequiredMode.REQUIRED,
    )
    val entryPath: String,
)

data class ItemMemoRequest(
    // null 은 지우기다. 키가 없는 요청과 나누려고 키를 필수로 둔다(없으면 400 INVALID_INPUT).
    @param:JsonProperty(required = true)
    @Schema(
        description = "새 메모. 앞뒤 공백을 뺀 뒤 200자까지. null, 빈 문자열, 공백만이면 지운다. 키가 없으면 400 INVALID_INPUT",
        example = "주말에 갈 곳",
        requiredMode = Schema.RequiredMode.REQUIRED,
        nullable = true,
    )
    val memo: String?,
)

data class ItemMemoResponse(
    @Schema(description = "저장된 메모. 앞뒤 공백을 뺀 값이고, 지웠으면 null")
    val memo: String?,
)

data class ItemCategoryRequest(
    @Schema(
        description = "S-8 의 code 중 하나. 미분류로 되돌릴 수는 없다",
        requiredMode = Schema.RequiredMode.REQUIRED,
    )
    val category: Category,
)

data class ItemCategoryResponse(val category: CategoryResponse)

data class CategoryListResponse(
    @Schema(description = "고정 8개. 이 순서로 보여 준다")
    val categories: List<CategoryResponse>,
)

data class ItemReclassifyResponse(
    @Schema(
        description = "요청을 받아들인 직후라 항상 IN_PROGRESS. 이 값이 아니게 될 때까지 S-3 을 5초마다 다시 부른다",
        allowableValues = ["IN_PROGRESS"],
    )
    val reclassify: ItemReclassifyState,
    @Schema(description = "재분류 한도(하루 5번)")
    val reclassifyLimit: ItemDailyLimitResponse,
)

data class ItemViewRequest(
    @Schema(
        description = "들어온 곳. DASHBOARD 현황의 최근 저장한 정보, COLLECTION 목록, IMPORT_DETAIL 가져오기 탭(제안). " +
            "모르는 값이면 기록만 건너뛰고 204 다",
        example = "COLLECTION",
        requiredMode = Schema.RequiredMode.REQUIRED,
    )
    val entryPath: String,
)
