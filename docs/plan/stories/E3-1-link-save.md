# E3-1 링크 저장 · 오늘 남은 한도 API

이슈: #108 · 에픽: E3 · 담당: 승환 · 명세: IMPORT-01, IMPORT-02, IMPORT-03

## 세부 작업

- [x] 1. 한국 시간 하루 경계를 core 공용 함수로 둔다 (하루 경계 공용 함수)
  - [x] 테스트: 자정 직전 · 직후, UTC 날짜가 다른 시각의 하루 시작 · `resetAt`
  - [x] `core/common`에 둔다. `ChatDailyLimit` · `LlmUsageSettings`는 바꾸지 않는다(나현)
- [x] 2. 저장 요청 입력값 해석 (링크 뽑기, 2,048자, 메모)
  - [x] 테스트: 글이 섞인 입력에서 첫 `http://` · `https://` 링크를 뽑음, 링크 없음 · 빈 값 → `ITEM_INVALID_URL`, 2,048자 초과 → `ITEM_URL_TOO_LONG`, 메모 앞뒤 공백 제거 · 200자 초과 → `ITEM_MEMO_TOO_LONG` · 공백만 → `null`
  - [x] 메모 셈법은 S-6과 같게 한다. S-6은 아직 없으니 이 스토리에서 정한 함수를 E3-5가 쓰게 둔다
- [x] 3. 링크 정규화와 주소 규칙 (정규화 · 같은 링크, 플랫폼, 유튜브 시작 시점, `platformName`)
  - [x] 테스트: PRD 4-1 '같은 링크로 보는 범위'의 경우를 하나씩(utm 등 추적 값, http · https, www, 끝 `/`, `#` 뒤, 네이버 블로그 모바일 · PC, 유튜브 짧은 · 모바일 주소, 시작 시점만 다름), '다른 링크로 보는 것'(단축 링크, 그 밖의 쿼리 값)
  - [x] 테스트: 플랫폼 · 수집 수준을 도메인으로 정함(수집기와 같은 결과), 유튜브 `t` · `start`(`90`, `1m30s` 형태) → 초, `platformName` 아는 도메인 · 모르는 도메인(등록 도메인의 이름 부분)
  - [x] core의 순수 함수로 둔다. 원문에 접속하지 않는다
  - [x] 수집기(`HttpLinkContentFetcher`)의 도메인 표 · 네이버 블로그 주소 변환 · 유튜브 영상 판별을 core로 옮기고 수집기가 그것을 쓰게 한다. 수집기 테스트는 그대로 통과해야 한다
  - [x] 테스트: 짝퉁 도메인(`coupang.com.evil.xyz`, `fake-coupang.com`)은 표에 걸리지 않음, 표에 없으면 등록 도메인의 이름 부분(`blog.example.com` → `example`, 표의 사이트와 같은 이름이면 `coupang.shop`처럼 접미사까지, 정할 수 없으면 `www.`만 뗀 호스트), IDN은 `xn--` 그대로, IP · `localhost`는 `null`
  - [x] 지원하지 않는 링크(요청하지 않는 도메인)는 저장할 때 `title`에 사이트 이름을 넣는다
- [x] 4. 저장 판정과 저장 (판정 순서, 중복, 지운 저장물, 저장물 + 첫 작업 한 트랜잭션, 커밋 뒤 발행)
  - [x] 테스트(Fake): 필수 약관 미동의 → 403, 입력 오류 → 400, 이미 저장 → 200 기존 저장물 · 메모 그대로 · 작업 없음, 지운 저장물의 링크 → 201, 새로 저장 → 201 · ANALYZE · PENDING · INITIAL 작업 · 발행 호출, 한도 다 씀 + 이미 저장 → 200, 한도 다 씀 + 새 링크 → 429
  - [x] `ItemService`(또는 트랜잭션 경계 때문에 나누면 이유를 `docs/architecture.md`에 적는다)에 저장을 둔다. 저장물 · 작업은 `@Transactional` 한 메서드, 발행은 커밋 뒤
- [x] 5. 하루 저장 한도 (20개, 지운 것도 셈, 동시 요청에도 넘지 않음)
  - [x] 저장소에 "회원의 오늘 만든 저장물 수(지운 것 포함)"를 더한다
  - [x] 마이그레이션 `V10`: `saved_item (member_id, created_at)` 인덱스(지운 것도 세므로 조건 없음)
  - [x] 동시성: 저장 트랜잭션 처음에 `member` 행을 `for update`로 잠근다(약관 검사 조회와 합침). 실제 DB 테스트로 같은 회원이 동시에 21개 이상 보내도 20개만 생기는지 확인
  - [x] 실제 DB 테스트: 같은 링크 동시 요청 → 저장물 하나, 나머지 `alreadySaved`(기존 `ON CONFLICT`로 되는지 확인)
- [x] 6. 정리 상태 카드 변환 (응답 `item`, E3-7이 같은 변환을 씀)
  - [x] 테스트: 저장 직후 카드(`chip` PENDING, `memoNeeded` · `reclassifying` 거짓, `requestedAt` · `savedAt`), 이미 저장한 저장물의 카드(DONE이면 `chip` null 등)
  - [x] core에 카드 조회 모델과 변환을 둔다(`ItemScreenStates.kt` 규칙 재사용)
- [x] 7. `platformName`을 컬렉션 카드(S-1 · S-2)와 상세(S-3)에도 채운다
  - [x] 테스트: `ItemCard` · `ItemDetail`이 주소로 정한 이름을 준다. 컨트롤러 테스트의 `null` 기대값을 고친다
- [x] 8. I-4 오늘 남은 한도 (save · retry · reclassify의 used · limit · resetAt)
  - [x] 테스트: save.used가 오늘 만든 저장물 수(지운 것 포함), retry · reclassify used 0, limit 5, resetAt 한국 시간 다음 자정
  - [x] 한도 값은 설정으로 둔다(저장 20 · 다시 정리 5 · 재분류 5)
- [x] 9. API 연결 (501 제거, Swagger 문구)
  - [x] 컨트롤러 테스트: I-1 201 · 200 · 400 · 403 · 429 응답 모양, I-4 응답 모양
  - [x] `ImportController`의 I-1 · I-4를 서비스 호출로 바꾸고 "지금은 501" 문구를 지운다. I-2 · I-3 · I-5는 501 그대로
  - [x] 429 분류가 에러 응답 변환에 있는지 확인하고 없으면 더한다
- [ ] 10. 문서 · 확인
  - [x] `docs/architecture.md` · `.claude/rules/`에 바뀐 구조가 있으면 고친다. 환경변수를 더하면 `.env.example`과 `docs/deployment.md`
  - [x] `./gradlew build` (doc-check는 PR 전에)
  - [ ] 개발 서버 흐름 확인 방법을 PR에 적는다(저장 → 카드 → 이미 저장 팝업 → 남은 한도)

## 참고

- 규칙: `.claude/rules/architecture.md`, `testing.md`, `storage.md`(저장소 쿼리), `api.md`(컨트롤러 · DTO)
- 문서: spec `be/api-import.md` 2절(정리 상태 카드, 하루 한도) · I-1 · I-4, spec `be/api-collection.md` `platformName`, `.spec/PRD.md` 4-1 예외 상황 · 데이터(플랫폼별 정리 결과), `docs/plan/scope.md` "링크 정규화" · "하루 한도" · "플랫폼별 수집 수준", `docs/architecture.md` 8장 비동기 처리 흐름
- 결정: scope.md 결정 대기 13(하루 한도), 14(지원하지 않는 링크의 제목)
- 코드: `infra/.../external/link/HttpLinkContentFetcher.kt`의 도메인 표(`NOT_REQUESTED_DOMAINS` · `BLOG_DOMAINS` · `NOTION_DOMAINS` · `YOUTUBE_DOMAINS`, 네이버 블로그 주소 변환), `JpaSavedItemRepository.insert`(`ON CONFLICT`), `ChatService.requireTermsAgreed`

## 작업 중 메모

- 12/3 승환 결정
  - 하루 한도 동시성: 회원 행 잠금(`for update`). 채팅(`ChatWriteService`)과 같은 방식. advisory lock · 개수 테이블 · SERIALIZABLE은 쓰지 않는다
  - 하루 개수 인덱스: 먼저 추가한다. `V10__add_saved_item_daily_count_index.sql`(DDL 최종 확인 필요)
  - 도메인 규칙: core로 옮기고 수집기도 core를 쓴다
  - 지원하지 않는 링크의 제목: 저장할 때 사이트 이름을 채운다. 수집기 세션(`link-collector-design-plan`)에 NOT_REQUESTED 때 제목을 덮지 않도록 전달함
  - `platformName`: 표에 있으면 이름, 없으면 등록 도메인의 이름 부분(`example`, 12/3 승환). 짝퉁 도메인은 정확히 맞을 때만 표에 걸리게 하고 실제 주인 이름이 보인다(`coupang.com.evil.xyz` → `evil`). 표의 사이트 이름을 쓴 표 밖 도메인은 `coupang.shop`처럼 접미사까지 보인다. spec(모르면 `null`)과 달라서 spec `be/api-import.md` 수정이 필요하다
  - 등록 도메인 계산: core 인터페이스(`RegistrableDomains`) + infra Guava 구현(B안). core는 지금까지 Spring · slf4j 말고 라이브러리를 쓰지 않았고 라이브러리는 infra에서 감싸 왔다(jsoup · AWS SDK). 그 방식을 따른다
  - 유튜브 같은 링크 범위: 영상이 같으면 같은 링크(A안). PRD 4-1 문구 수정 필요
- 수집기 세션 답(12/3): `saveAnalysisResult`(`updateAnalysisResult`)는 지금 `title`을 조건 없이 덮는다. 정리가 끝나면 저장 때 넣은 사이트 이름이 `null`이 될 수 있다. 지금은 부르는 곳이 없다(ANALYZE 핸들러는 E4-6 나현). 막는 방법은 (a) 쿼리를 `coalesce(:title, e.title)`로, (b) 분석기가 기존 제목을 결과에 싣는 것 중 하나이고, 승환 · 나현이 정한다
- 수집기 세션 답: 수집기는 리다이렉트된 최종 주소로 다시 판정하므로 저장 때 플랫폼과 정리 뒤 플랫폼이 다를 수 있다(단축 주소 등). `platformName`은 저장 때 넣은 주소로 그때그때 계산하고 저장하지 않는다
- 정규화: 유튜브 영상은 영상 ID만 남긴다(`list`, `si` 등 다른 쿼리 값이 달라도 같은 링크). 네이버 블로그 글은 PC 글 주소로 맞춘다. PRD 4-1 문구('그 밖의 값이 다른 주소는 다른 링크')보다 넓게 같은 링크로 보는 부분이라 PR에 적는다
- `requestedAt`은 다시 정리(E3-7) · 재분류(E4-7) 전까지 저장한 시각이다
