# E4-10 처리 흐름 뼈대 연결

이슈: #127 · 에픽: E4 · 담당: 나현 · 명세: IMPORT-04, CHAT-01

## 세부 작업

- [ ] 작업 흐름 보강 (ANALYZE 뒤 EMBED 발행, 정리 상태 전이)
  - [ ] `JobHandler`에 시작 · 최종 실패 훅, `JobResult.save()`가 이어서 발행할 작업 ID를 돌려줌. 테스트 먼저
  - [ ] `ProcessingJobService`가 커밋 뒤 이어지는 작업을 발행
- [ ] 분석 (ANALYZE 작업, fail_code 셋)
  - [ ] `core/item`: `ItemAnalyzer` 인터페이스, `AnalyzeJobHandler`(PROCESSING 전이, 삭제면 `ITEM_DELETED`, 수집 → 분석 → 결과 · 주제어 · EMBED 작업 저장, 실패 매핑). 테스트 먼저
  - [ ] 텍스트 없음: 메모만 분석(요약 없음), 메모도 없으면 LLM 없이 기타(AI)
  - [ ] `infra/external/llm`: `LlmItemAnalyzer`(실험 프롬프트, JSON 해석). 테스트 먼저
  - [ ] 동의 확인 자리 TODO
- [ ] 벡터 · 정리 완료 (임베딩 경계, 768차원 저장, 벡터 저장 때 완료)
  - [ ] `core/llm`: `EmbeddingClient`, `LlmService.embed`(상한 검사 · 사용량 기록 EMBED). 테스트 먼저
  - [ ] `infra/external/llm/gemini`: `GeminiEmbeddingClient`. 테스트 먼저
  - [ ] `core/item`: `EmbedJobHandler`(재료 없으면 벡터 없이 완료, PROCESSING일 때만 DONE, 최종 실패면 TEMPORARY). 테스트 먼저
  - [ ] 동의 확인 자리 TODO
- [ ] 검색 (내 저장물만, 삭제 제외, 기준값 설정)
  - [ ] 저장소 `findEmbeddings(memberId)`, 실제 DB 테스트(다른 회원 · 삭제 제외)
  - [ ] `ItemService.searchRelated`, 기준값 `item.search.min-similarity` 기본 0.62
- [ ] 답변 (실제 답변기, 없으면 LLM 없이 없음, 최대 5개, 채팅 타임아웃)
  - [ ] `ChatAnswerService`가 검색 뒤 후보가 없으면 LLM 없이 "찾지 못함". 테스트 먼저
  - [ ] `infra/external/llm`: `LlmChatAnswerer`, `TemporaryChatAnswerer` 삭제. 테스트 먼저
  - [ ] 채팅 LLM 타임아웃 설정(기본 25초)
  - [ ] 동의 확인 자리 TODO
- [ ] 문서: architecture.md(경계 인터페이스, 상태 전이, 꺼내기), deployment.md · .env.example 환경변수
- [ ] 마무리: #32 · #76 · #80 · #77 코멘트, 개발 서버 확인 방법

## 참고

- 규칙: `.claude/rules/architecture.md`, `testing.md`, `storage.md`, `external.md`, `worker.md`
- 문서: `docs/architecture.md` 7장 처리 작업 상태 전이 · 채팅 · 저장물 구현 규칙, 8장 경계 인터페이스 · 비동기 처리 흐름. `docs/llm-evaluation.md` 9절 임베딩 검색
- 결정: 재료 없는 저장물은 벡터 없이 완료, LLM 안 부른 저장물은 기타(AI), 임베딩 토큰 수가 없으면 0 기록

## 작업 중 메모

