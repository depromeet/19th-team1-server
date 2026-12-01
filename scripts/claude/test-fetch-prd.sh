#!/usr/bin/env bash
# fetch-prd.sh 를 가짜 gh 로 검사한다: 받기 성공, gh 없음, 로그인 전, 받기 실패, 시간 초과.
# 실행: scripts/claude/test-fetch-prd.sh
set -euo pipefail

here="$(cd "$(dirname "$0")" && pwd)"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
failures=0

fail() { echo "FAIL: $1" >&2; failures=$((failures + 1)); }
expect_contains() { grep -qF -- "$2" <<<"$1" || fail "$3: '$2' 가 없음"; }
expect_one_line() { [ "$(wc -l <<<"$1" | tr -d ' ')" = 1 ] || fail "$2: 한 줄이 아님: '$1'"; }

sha=0123456789abcdef0123456789abcdef01234567

# 가짜 gh: 요청 경로를 보고 정해진 출력을 낸다.
#   FAKE_GH_LOGGED_OUT=1  auth status 실패
#   FAKE_GH_FAIL=<경로 조각>  그 경로를 포함한 api 요청 실패
#   FAKE_GH_SLOW=1        api 요청이 오래 걸림
mkdir -p "$work/bin"
cat >"$work/bin/gh" <<SH
#!/usr/bin/env bash
if [ "\$1" = auth ]; then
  [ "\${FAKE_GH_LOGGED_OUT:-}" = 1 ] && { echo "not logged in" >&2; exit 1; }
  echo "Token: gho_가짜토큰"   # 실제 gh 처럼 출력해도 스크립트가 버려야 한다
  exit 0
fi
[ "\$1" = api ] || exit 1
[ "\${FAKE_GH_SLOW:-}" = 1 ] && sleep 5
[ -n "\${FAKE_GH_FAIL:-}" ] && [[ "\$2" == *"\${FAKE_GH_FAIL}"* ]] && exit 1
case "\$2" in
  repos/depromeet/19th-team1-spec/commits*) echo "$sha 2026-12-01T13:51:37Z" ;;
  repos/depromeet/19th-team1-spec/contents/PRD.md?ref=$sha) echo "# PRD 새 내용" ;;
  repos/depromeet/19th-team1-spec/contents/AGENTS.md*) echo "# AGENTS 새 내용" ;;
  *) exit 1 ;;
esac
SH
chmod +x "$work/bin/gh"

fetch() { PATH="$work/bin:$PATH" PRD_DIR="$work/spec" "$here/fetch-prd.sh" "$@" 2>&1; }

# --- 성공: 파일 두 개와 커밋 한 줄
out="$(fetch)"; code=$?
[ "$code" = 0 ] || fail "성공: 종료 코드 $code"
expect_one_line "$out" "성공"
expect_contains "$out" "PRD 커밋 0123456 2026-12-01T13:51:37Z" "성공 출력에 커밋 해시와 날짜"
expect_contains "$(cat "$work/spec/PRD.md")" "# PRD 새 내용" "PRD.md 저장"
expect_contains "$(cat "$work/spec/AGENTS.md")" "# AGENTS 새 내용" "AGENTS.md 저장"
grep -rqF "gho_" "$work/spec" && fail "인증 정보가 파일에 남음"
grep -qF "gho_" <<<"$out" && fail "인증 정보가 출력됨"
[ -z "$(find "$work/spec" -name '.tmp.*')" ] || fail "성공: 임시 폴더가 남음"

# 이후 실패 검사에서 이전 파일이 그대로인지 보려고 표시를 남긴다
echo "# PRD 이전 내용" >"$work/spec/PRD.md"

check_failure() { # check_failure <이름> <출력> <종료 코드>
  [ "$3" = 0 ] || fail "$1: 종료 코드 $3"
  expect_one_line "$2" "$1"
  expect_contains "$2" "[PRD] 받지 못함" "$1"
  expect_contains "$2" "이전 파일을 그대로 쓴다: 0123456" "$1: 이전 버전 안내"
  expect_contains "$(cat "$work/spec/PRD.md")" "# PRD 이전 내용" "$1: 이전 PRD 유지"
  expect_contains "$(cat "$work/spec/AGENTS.md")" "# AGENTS 새 내용" "$1: 이전 AGENTS 유지"
  [ -z "$(find "$work/spec" -name '.tmp.*')" ] || fail "$1: 임시 폴더가 남음"
}

# --- gh 없음: 필요한 명령만 둔 PATH
nogh="$work/nogh"
mkdir -p "$nogh"
for cmd in bash dirname cat mkdir mktemp rm mv; do
  ln -s "$(command -v "$cmd")" "$nogh/$cmd"
done
set +e
out="$(PATH="$nogh" PRD_DIR="$work/spec" "$nogh/bash" "$here/fetch-prd.sh" 2>&1)"; code=$?
set -e
check_failure "gh 없음" "$out" "$code"
expect_contains "$out" "gh 없음" "gh 없음 사유"

# --- 로그인 전
set +e
out="$(FAKE_GH_LOGGED_OUT=1 fetch)"; code=$?
set -e
check_failure "로그인 전" "$out" "$code"

# --- 받기 실패: 커밋 조회 실패, PRD 실패, AGENTS 실패 (하나라도 실패하면 아무것도 바꾸지 않는다)
for part in commits contents/PRD.md contents/AGENTS.md; do
  set +e
  out="$(FAKE_GH_FAIL="$part" fetch)"; code=$?
  set -e
  check_failure "받기 실패($part)" "$out" "$code"
done

# --- 시간 초과: 제한 시간 안에 끝난다
start=$SECONDS
set +e
out="$(FAKE_GH_SLOW=1 PRD_TIMEOUT=1 fetch)"; code=$?
set -e
check_failure "시간 초과" "$out" "$code"
[ $((SECONDS - start)) -le 3 ] || fail "시간 초과: $((SECONDS - start))초 걸림"

# --- 받아 둔 파일이 없을 때 실패
set +e
out="$(PATH="$nogh" PRD_DIR="$work/없는-폴더" "$nogh/bash" "$here/fetch-prd.sh" 2>&1)"; code=$?
set -e
[ "$code" = 0 ] || fail "처음 실패: 종료 코드 $code"
expect_contains "$out" "받아 둔 파일이 없다" "처음 실패 안내"

if [ "$failures" -gt 0 ]; then
  echo "$failures 건 실패" >&2
  exit 1
fi
echo "모두 통과"
