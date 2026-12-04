# E4-10 처리 흐름 뼈대 연결

이슈: #127 · 에픽: E4 · 담당: 나현 · 명세: IMPORT-04, CHAT-01

## 세부 작업

- [x] 작업 흐름 보강 (ANALYZE 뒤 EMBED 발행, 정리 상태 전이)
  - [x] `JobHandler`에 시작 · 최종 실패 훅, `JobResult.save()`가 이어서 발행할 작업 ID를 돌려줌. 테스트 먼저
  - [x] `ProcessingJobService`가 커밋 뒤 이어지는 작업을 발행
- [x] 분석 (ANALYZE 작업, fail_code 셋)
  - [x] `core/item`: `ItemAnalyzer` 인터페이스, `AnalyzeJobHandler`(PROCESSING 전이, 삭제면 `ITEM_DELETED`, 수집 → 분석 → 결과 · 주제어 · EMBED 작업 저장, 실패 매핑). 테스트 먼저
  - [x] 텍스트 없음: 메모만 분석(요약 없음), 메모도 없으면 LLM 없이 기타(AI)
  - [x] `infra/external/llm`: `LlmItemAnalyzer`(실험 프롬프트, JSON 해석). 테스트 먼저
  - [x] 동의 확인 자리 TODO (`AuthService.canSendToExternalAi`, feat/79 머지 뒤 붙임)
- [x] 벡터 · 정리 완료 (임베딩 경계, 768차원 저장, 벡터 저장 때 완료)
  - [x] `core/llm`: `EmbeddingClient`, `LlmService.embed`(상한 검사 · 사용량 기록 EMBED). 테스트 먼저
  - [x] `infra/external/llm/gemini`: `GeminiEmbeddingClient`. 테스트 먼저
  - [x] `core/item`: `EmbedJobHandler`(재료 없으면 벡터 없이 완료, PROCESSING일 때만 DONE, 최종 실패면 TEMPORARY). 테스트 먼저
  - [x] 동의 확인 자리 TODO (`AuthService.canSendToExternalAi`, feat/79 머지 뒤 붙임)
- [x] 검색 (내 저장물만, 삭제 제외, 기준값 설정)
  - [x] 저장소 `findEmbeddings(memberId)`, 실제 DB 테스트(다른 회원 · 삭제 제외)
  - [x] `ItemService.searchRelated`, 기준값 `item.search.min-similarity` 기본 0.62
- [x] 답변 (실제 답변기, 없으면 LLM 없이 없음, 최대 5개, 채팅 타임아웃)
  - [x] `ChatAnswerService`가 검색 뒤 후보가 없으면 LLM 없이 "찾지 못함". 테스트 먼저
  - [x] `infra/external/llm`: `LlmChatAnswerer`, `TemporaryChatAnswerer` 삭제. 테스트 먼저
  - [x] 채팅 LLM 타임아웃 설정(기본 25초)
  - [x] 동의 확인 자리 TODO (`AuthService.canSendToExternalAi`, feat/79 머지 뒤 붙임)
- [x] 문서: architecture.md(경계 인터페이스, 상태 전이, 꺼내기), deployment.md 환경변수
- [ ] .env.example에 새 환경변수 이름 추가(에이전트 권한으로 읽기 · 쓰기가 막혀 있음)
- [ ] 마무리: #32 · #76 · #80 · #77 코멘트, 개발 서버 확인 방법

## 참고

- 규칙: `.claude/rules/architecture.md`, `testing.md`, `storage.md`, `external.md`, `worker.md`
- 문서: `docs/architecture.md` 7장 처리 작업 상태 전이 · 채팅 · 저장물 구현 규칙, 8장 경계 인터페이스 · 비동기 처리 흐름. `docs/llm-evaluation.md` 9절 임베딩 검색
- 결정: 재료 없는 저장물은 벡터 없이 완료, LLM 안 부른 저장물은 기타(AI), 임베딩 토큰 수가 없으면 0 기록

## 작업 중 메모

- 작업 수행 구현(`AnalyzeJobHandler`, `EmbedJobHandler`)은 core의 서비스가 아니라 `@Service`를 붙이지 않고 `worker/job/JobHandlerConfig`에서 빈으로 만든다(ArchitectureTest).
- version이 어긋나면 다시 시도할 실패로 돌려 새로 읽은 저장물로 다시 분석한다. 사용자 카테고리는 덮지 않는다.
- 임베딩 `outputDimensionality` 위치가 공식 문서끼리 달라 최상위에 두고, 받은 차원이 768이 아니면 실패로 본다. 개발 서버에서 실제 응답으로 확인해야 한다.
- 결정 29(임베딩 실패는 재생성)와 예약 작업 표의 재생성 행은 #80에서 고친다. 지금은 처음 정리 중 벡터 실패가 정리 실패가 된다.
