# E2-5 외부 AI 전송 동의 철회와 다시 동의

이슈: #79 · 에픽: E2 · 담당: 나현 · 명세: COMMON-03

## 세부 작업

웹 부분 (이번 PR, #105 와 함께)

- [x] 외부 AI 전송 동의 공통 검사 `Member.canSendToExternalAi` · `AuthService.requireExternalAiAllowed` · `AuthService.canSendToExternalAi`, 약관 종류 `AI_TRANSFER`(지금은 필수 아님) (공통 검사, 약관 종류)
- [x] 철회 A-7 `DELETE /api/v1/members/me/terms-agreements/{type}` (철회 · 이력)
  - [x] 테스트: 철회하면 WITHDRAWN 기록을 더한다. 기록이 없던 회원도 철회 기록을 남긴다
  - [x] 테스트: 이미 철회한 상태면 기록하지 않고 204
  - [x] 테스트: `AI_TRANSFER` 가 아닌 종류는 400 `INVALID_INPUT`, 모르는 종류도 400
  - [x] `Member` 철회 기록 메서드, `AuthService` 철회 메서드, 컨트롤러
- [x] 다시 동의는 A-4 그대로. 철회 뒤 A-4 에 `AI_TRANSFER` 를 보내면 동의 기록을 더하는지 테스트 (다시 동의 · 이력)
- [x] 약관 동의 상태 A-6 `GET /api/v1/members/me/terms-agreements` (spec 초안 모양)
  - [x] 테스트: 종류마다 type · required · version · agreed · agreedAt(지금 버전 마지막 동의 시각, 없으면 null)
  - [x] 조회 메서드와 컨트롤러
- [x] 기존 검사를 공통 기준으로 바꾼다. 철회 상태에서 C-2 질문 보내기 · C-4 다시 묻기 403, 채팅 불러오기 · 새 대화 시작은 그대로 (철회 상태 403)
  - [x] 테스트: 채팅 C-2 · C-4 403, C-1 · 새 대화 · 메시지 읽기 통과
  - [x] 테스트: 같은 기준으로 바뀌는 저장 I-1 · 메모 S-6 · 카테고리 S-7 이 철회 상태에서 403, 목록 · 상세 · 원문 열기 · 북마크 · 삭제 · 조회 기록은 통과
  - [x] `ChatService` · `ItemService` · `ItemWriteService` 의 약관 검사를 `Member.canSendToExternalAi` 로
- [x] 문서: `docs/architecture.md` terms_agreements 설명의 "철회 API 는 아직 없다", 인증 설명에 철회 · 상태 조회 · 공통 검사

서버 내부 (다음 PR)

- [ ] 워커가 외부 AI 를 부르기 전에 `AuthService.canSendToExternalAi` 확인, 철회 시 정리 멈춤 · 다시 동의 시 이어 가기, hasProcessingItems
- [ ] 채팅 답변 중 철회 처리
- [ ] 다시 시도 I-3 · 재분류 S-9 검사(승환, E3-1 · E4-7)
- [ ] 웹이 약관 화면에 외부 AI 전송 동의를 붙이면 `AI_TRANSFER` 를 필수로 바꾸고, 철회만으로는 termsAgreementRequired 가 참이 되지 않게 한다
- [ ] 문서: 비동기 처리 흐름, scope.md 결정 대기 11 확인

## 참고

- 규칙: `.claude/rules/architecture.md`, `.claude/rules/api.md`, `.claude/rules/testing.md`
- 문서: spec 레포 `be/api-auth.md` A-4 · A-6 · A-7 · 공통 에러, PRD COMMON-03, `docs/architecture.md` 7장 member · 9장 인증
- 결정(사람 확인 12/4): AI_TRANSFER 는 당분간 필수 아님, 철회 가능한 종류는 AI_TRANSFER 하나, 철회 전용 403 코드 없음, A-6 은 spec 초안대로, #105 와 한 PR

## 작업 중 메모

- 웹 부분은 #105 와 같은 PR. 기존 약관 검사 3곳은 판정 줄만 바꿨다(승환님 PR #126 · 다른 세션과 겹치지 않게). 저장물 철회 테스트는 새 파일 `ItemAiTransferWithdrawalTest`
