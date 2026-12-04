# E2-2 회원 탈퇴

이슈: #134 · 에픽: E2 · 담당: 나현 · 명세: COMMON-04

## 세부 작업

- [x] 도메인: `Member.withdraw(now)`가 탈퇴 상태와 시각을 가진 새 회원을 돌려준다. 이미 탈퇴했으면 실패한다 (탈퇴 상태)
  - [x] 테스트(`MemberTest`): 탈퇴하면 WITHDRAWN · withdrawnAt, 탈퇴한 회원은 다시 탈퇴할 수 없다, 탈퇴한 회원은 `canSendToExternalAi`가 거짓이다 (외부 AI 차단)
- [x] 탈퇴 사유 enum `WithdrawalReason` 6개(core `member`). 코드: `ITEMS_POORLY_ORGANIZED`, `CHAT_HARD_TO_FIND`, `ANSWER_INACCURATE`, `USE_LESS_THAN_EXPECTED`, `USING_OTHER_SERVICE`, `OTHER` (사유)
- [x] 카카오 연결 끊기: `OAuthClient.unlink(providerUserId)`, `KakaoOAuthClient`가 `POST /v1/user/unlink`(어드민 키, `target_id_type=user_id`)를 부른다 (카카오 연결 끊기)
  - [x] 테스트(`KakaoOAuthClientTest`, 가짜 HTTP 서버): 성공, 이미 끊긴 계정(카카오 오류 코드 -101)은 성공, 그 밖의 4xx · 5xx · 타임아웃은 `AUTH_OAUTH_UNAVAILABLE`, 키가 비면 카카오를 부르지 않고 건너뛴다
  - [x] `KakaoProperties.adminKey`(`KAKAO_ADMIN_KEY`), `KakaoConfiguration`은 dev · prod에서 비어 있으면 시작 때 경고 로그(기동은 멈추지 않음)
  - [x] `FakeOAuthClient`에 연결 끊기 기록 · 실패 설정
- [x] 저장소: `MemberRepository.withdraw(member, now)`가 회원 행(status, withdrawn_at, updated_at)과 활성 로그인 수단 `revoked_at`을 한 트랜잭션으로 저장한다 (탈퇴 상태)
  - [x] 테스트(`JpaMemberRepositoryTest`): 회원 · 로그인 수단이 함께 바뀐다, 탈퇴 뒤 같은 카카오 계정으로 새로 가입할 수 있다 (재가입)
  - [x] `JpaMemberRepository`, `FakeMemberRepository`
- [x] 서비스: `AuthService.withdraw(memberId, reasons)`. 회원 읽기 → 카카오 연결 끊기(트랜잭션 없음) → `MemberRepository.withdraw` → `RefreshTokenRepository.deleteAllByMemberId` → 행동 이벤트 `member_withdrawn`(`reasons`) (전부)
  - [x] 테스트(`AuthServiceTest`): 탈퇴하면 상태 · 로그인 수단 · 리프레시 토큰이 바뀐다, 카카오 연결 끊기가 실패하면 아무것도 바뀌지 않고 예외, 다시 요청하면 탈퇴된다, 탈퇴 뒤 같은 카카오 계정으로 로그인하면 새 회원이다, 사유가 이벤트로 남는다
  - [x] `BehaviorEventName.MEMBER_WITHDRAWN`
- [x] 요청마다 회원 확인: 새 서비스 `MemberStatusService.requireActive(memberId)`(core `member`). `CurrentMemberIdArgumentResolver`가 회원 번호를 꺼낸 뒤 항상 부른다. 탈퇴했거나 없는 회원이면 401 `AUTH_UNAUTHORIZED` (액세스 토큰)
  - [x] 테스트(`MemberStatusServiceTest`): 활성 회원은 통과, 탈퇴 · 없는 회원은 `AUTH_UNAUTHORIZED`
  - [x] 테스트(`AuthenticationTest`): 탈퇴 회원의 유효한 액세스 토큰은 401
  - [x] `WebConfig`가 `MemberStatusService`를 받는다. `@WebMvcTest` 공통 설정 `TestJwt.DecoderConfig`에 대역(목) 빈을 둔다
  - [x] `docs/architecture.md`에 서비스를 나눈 이유(요청마다 부르므로 회원 저장소만 의존)
- [x] API: `DELETE /api/v1/members/me`, 요청 `{ "reasons": [...] }` (`@NotEmpty`, 모르는 코드는 400), 204 (API)
  - [x] 테스트(`MemberControllerTest`): 204와 서비스 호출, 사유가 비거나 없거나 모르는 코드면 400, 서비스가 `AUTH_OAUTH_UNAVAILABLE`이면 500
- [ ] 문서 (문서)
  - [ ] `.env.example`에 `KAKAO_ADMIN_KEY` (권한 설정으로 에이전트가 고칠 수 없음, 사람이 추가)
  - [x] `docs/deployment.md` 환경변수 표에 `KAKAO_ADMIN_KEY`
  - [x] `docs/architecture.md` 9장 인증(탈퇴 · 요청마다 회원 확인), 회원 관계 표의 "탈퇴 처리는 E2-2"
  - [x] `docs/metrics.md`에 `member_withdrawn` 이벤트와 `reasons`
- [ ] 마무리: `./gradlew build`, `doc-check`, PR 본문 "spec 반영 필요"(필수, 6개 코드, 여러 개 선택 가능, 400 조건), 이 파일 지우기

## 참고

- 규칙: `.claude/rules/architecture.md`, `.claude/rules/api.md`, `.claude/rules/external.md`, `.claude/rules/storage.md`, `.claude/rules/testing.md`
- 문서: spec 레포 `be/api-auth.md` A-8 · 4절 5~7번, PRD COMMON-04, `docs/architecture.md` 7장 member · 9장 인증, `docs/metrics.md`, `docs/deployment.md` 환경변수
- 결정(사람 확인 12/5): 사유는 PRD대로 필수(spec 4절 5번은 PR 본문으로 반영 요청), 요청마다 회원 확인으로 탈퇴 뒤 액세스 토큰 차단, 카카오 연결 끊기는 어드민 키 방식이고 키가 없으면 건너뛰고 경고, dev · prod에서 키가 비면 시작 때 경고, 서버 `.env`는 사람이 넣음, 30일 뒤 삭제 예약 작업은 후속

## 작업 중 메모

- 다른 세션: 동의 철회 서버 내부(#79, 워커 · 채팅 답변), 재분류(E4-7). 이 스토리는 워커 · 채팅 · 저장물 코드를 고치지 않는다. 겹칠 수 있는 곳은 `AuthService.kt`, `AuthServiceTest.kt`, `FakeMemberRepository.kt`, `docs/architecture.md` 9장
- 동의 철회 세션(`feat/79-ai-transfer-resume`, 12/5 커밋 전)은 `core/member/MemberConsentService`를 만들고 `AuthService.canSendToExternalAi` · `requireExternalAiAllowed`를 그리로 옮긴다. 이름을 피해 `MemberStatusService`로 둔다. 그쪽이 먼저 main 에 머지되면 origin/main 위로 리베이스한다
- 요청마다 회원 확인은 빈이 없으면 건너뛰지 않는다(사람 확인 12/5). 설정이 틀어지면 조용히 꺼지기 때문이다
- 카카오 -101: 에러 코드 표에 "400, 해당 앱에 카카오계정 연결이 완료되지 않은 사용자가 호출한 경우"로 있다. 연결 끊기 문서가 이 코드를 따로 적지는 않아, 400 + -101만 이미 끊긴 것으로 본다(PR 본문에 적기)
- `AuthService` 생성자에 `BehaviorEventService`를 더해 `WorkerSwitchTest` · `AuthTokenTest` · `AuthServiceFixtures`도 고쳤다. 동의 철회 세션이 `WorkerSwitchTest` · `AuthServiceTest`를 고치고 있어 리베이스 때 충돌이 날 수 있다
