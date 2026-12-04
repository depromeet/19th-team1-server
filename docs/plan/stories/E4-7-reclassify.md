# E4-7 카테고리 재분류

이슈: #135 · 에픽: E4 · 담당: 나현 · 명세: PROCESS-02

## 세부 작업

- [x] LLM 을 부르지 않은 저장물을 미분류로 (LLM 안 부른 저장물 미분류)
  - [x] 테스트: 텍스트도 메모도 없으면 카테고리 · 출처 · 상세 정보 없이 결과를 저장한다(`AnalyzeJobHandlerTest`)
  - [x] 테스트: 정리 완료 · 미분류 저장물이 컬렉션 목록(S-2)과 I-2 미분류 목록에 보인다(실제 DB)
  - [x] `AnalyzeJobHandler` 가 LLM 을 부르지 않으면 카테고리를 비운다
- [x] 재분류 대상 · 버튼 상태 (S-9 409, S-3 reclassify)
  - [x] 테스트: `SavedItem.canReclassify`, `ItemReclassifyState.of` 의 `IN_PROGRESS` · `LIMIT_REACHED` 순서
  - [x] 구현
- [x] 재분류 중 · 하루 횟수 조회 (S-3 · I-2 · I-4 · I-5, 한도)
  - [x] 테스트(실제 DB): 진행 중인 `ANALYZE · CATEGORY_CHANGED` 작업이 있는 저장물 ID, 오늘 만든 재분류 작업 수(지운 저장물 포함, 어제 것 제외)
  - [x] `ProcessingJobRepository` 메서드와 JPA 구현
- [x] S-9 서비스 (403 · 404 · 409 · 429 · 202)
  - [x] 테스트: 판정 순서 403 → 404 → 409 상태 → 409 진행 중 → 429, 성공하면 작업을 만들고 커밋 뒤 발행, 발행 실패해도 202
  - [x] 테스트(실제 DB): 동시에 와도 하루 5회를 넘지 않는다
  - [x] `ItemWriteService.reclassify`(회원 잠금 · 한도 · 작업 생성), `ItemService.reclassify`(발행)
- [x] 화면 값 (S-3 reclassify, I-4 used, I-2 · I-5 카드)
  - [x] 테스트: 상세 `IN_PROGRESS` · `LIMIT_REACHED`, 한도 `used`, 카드 `chip = PROCESSING` · `reclassifying` · `requestedAt`
  - [x] `ItemService.detail` · `limits` · `importList` · `importStatus`, `ImportCard.of`
- [x] S-9 컨트롤러 (202 응답)
  - [x] 테스트: 202 · 본문 모양, 403 · 404 · 409 · 429
  - [x] 501 을 서비스 호출로 바꾼다
- [x] 문서 (docs)
  - [x] `docs/architecture.md` 재분류 흐름, 미분류, OQ-51 문장
- [x] `./gradlew build`

## 참고

- 규칙: `.claude/rules/architecture.md`, `.claude/rules/api.md`, `.claude/rules/storage.md`, `.claude/rules/testing.md`
- 문서: spec `be/api-collection.md` S-3 `reclassify` · S-9 · 5절 4번, spec `be/api-import.md` 2절 카드 · I-4, PRD PROCESS-02 · 4-1 하루 한도, `docs/architecture.md` 7장 처리 작업 상태 전이 · 채팅 · 저장물 구현 규칙
- 결정(사람 확인 12/5): 대상은 정리 완료 · 미분류('링크만' 포함, 메모 여부 보지 않음), 받아들인 요청 1건 = 1회, 재분류 중 철회는 따로 처리하지 않음, 정리 실패 + 메모 분류는 OQ-51 까지 하지 않음, I-2 · I-5 카드 포함, 새 JobType · DB 변경 없음, LLM 을 부르지 않은 저장물은 미분류(기존 ETC 행은 그대로), 다른 세션의 이어 가기 함수와 따로 둔다

## 작업 중 메모

- 판정 순서를 계획(429 → 409 진행 중)에서 409 진행 중 → 429 로 바꿨다. 이미 재분류 중인데 한도도 다 쓴 경우, 화면이 보고 있는 `IN_PROGRESS` 와 맞추려는 것이다
- 기존 테스트 `수집한 텍스트도 메모도 없으면 분석기를 부르지 않고 기타로 둔다` 는 이번 결정(LLM 을 부르지 않으면 미분류)으로 기대가 바뀌어 `미분류로 둔다` 로 고쳤다
- 동시 요청 테스트(`ItemSaveStorageTest` 재분류 2건), 미분류 목록 · 컬렉션 테스트는 구현 뒤에 썼거나 이미 있던 동작을 확인하는 것이라 실패를 먼저 보지 않았다
- #114(승환) 와 겹칠 수 있는 파일(PR 본문에 적는다): `ItemScreenStates.kt`(`ItemRetryState` 옆), `ItemDetail.kt`(`of` 인자), `ImportCard.kt`(`ImportChip.of` · `ImportCard.of` 인자, `requestedAt`), `ItemService.kt`(`limits` · `importList` · `importStatus`), `ItemWriteService.kt`, `ItemServiceFixtures.kt`, `FakeProcessingJobRepository.kt`, `ProcessingJobRepository.kt` · JPA 구현, `docs/architecture.md`(계약 먼저 공개 줄 · 처리 작업 규칙)
- E2-5 스토리 파일(다른 세션)의 "재분류 S-9 검사" 항목은 이 PR 로 끝난다. 그 파일은 고치지 않았다
