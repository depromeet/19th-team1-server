#!/usr/bin/env bash
# spec 레포(depromeet/19th-team1-spec) main 의 PRD.md 와 AGENTS.md(상태·표기 규칙)를 레포의 .spec/ 에 받아 온다.
# SessionStart 훅(session-start.sh)이 부르고, 다시 받으려면 직접 실행한다: scripts/claude/fetch-prd.sh
#
# - 받으면 한 줄을 출력한다: PRD 를 마지막으로 바꾼 커밋의 해시와 날짜
# - gh 가 없거나, 로그인 전이거나, 조회에 실패하거나, 시간을 넘기면 경고 한 줄만 출력하고 0으로 끝난다.
#   이전에 받은 파일은 그대로 둔다. 두 파일을 모두 받았을 때만 바꾼다.
# - 인증 정보는 출력하거나 파일에 쓰지 않는다. gh 의 출력은 받은 파일 내용 말고는 버린다.
#
#   PRD_DIR       받을 폴더 (기본: 레포의 .spec)
#   PRD_TIMEOUT   전체 제한 시간, 초 (기본: 8). SessionStart 훅 제한 시간(.claude/settings.json) 안에 끝나야 한다
# 테스트: scripts/claude/test-fetch-prd.sh

here="$(cd "$(dirname "$0")" && pwd)"
dir="${PRD_DIR:-$(cd "$here/../.." && pwd)/.spec}"
spec_repo="depromeet/19th-team1-spec"
deadline=$((SECONDS + ${PRD_TIMEOUT:-8}))
tmp=""

warn() {
  local prev="받아 둔 파일이 없다"
  [ -f "$dir/PRD.md" ] && prev="이전 파일을 그대로 쓴다"
  [ -f "$dir/PRD.md" ] && [ -f "$dir/PRD.version" ] && prev="이전 파일을 그대로 쓴다: $(cat "$dir/PRD.version")"
  [ -n "$tmp" ] && rm -rf "$tmp"
  echo "[PRD] 받지 못함 ($1). $prev"
  exit 0
}

# gh 를 남은 시간 안에서 실행한다. 표준 출력은 첫 인자 파일로, 표준 에러는 버린다.
run_gh() {
  local out="$1" left pid watcher code
  shift
  left=$((deadline - SECONDS))
  [ "$left" -gt 0 ] || return 124
  gh "$@" >"$out" 2>/dev/null &
  pid=$!
  # 감시 프로세스의 출력을 닫아 둬야 훅이 이 프로세스를 기다리지 않는다
  (sleep "$left" && kill "$pid") >/dev/null 2>&1 &
  watcher=$!
  wait "$pid"
  code=$?
  kill "$watcher" 2>/dev/null
  wait "$watcher" 2>/dev/null
  return "$code"
}

command -v gh >/dev/null 2>&1 || warn "gh 없음"
mkdir -p "$dir" 2>/dev/null || warn "$dir 를 만들 수 없음"
tmp="$(mktemp -d "$dir/.tmp.XXXXXX" 2>/dev/null)" || { tmp=""; warn "임시 폴더를 만들 수 없음"; }

run_gh "$tmp/auth" auth status || warn "gh 로그인 안 됨 또는 시간 초과"

run_gh "$tmp/commit" api "repos/$spec_repo/commits?sha=main&path=PRD.md&per_page=1" \
  --jq '.[0] | .sha + " " + .commit.committer.date' || warn "PRD 커밋 조회 실패"
read -r sha date <"$tmp/commit"
[[ "$sha" =~ ^[0-9a-f]{40}$ ]] && [ -n "$date" ] || warn "PRD 커밋 조회 결과가 비어 있음"

run_gh "$tmp/PRD.md" api "repos/$spec_repo/contents/PRD.md?ref=$sha" -H "Accept: application/vnd.github.raw" ||
  warn "PRD.md 받기 실패"
run_gh "$tmp/AGENTS.md" api "repos/$spec_repo/contents/AGENTS.md?ref=main" -H "Accept: application/vnd.github.raw" ||
  warn "AGENTS.md 받기 실패"
[ -s "$tmp/PRD.md" ] && [ -s "$tmp/AGENTS.md" ] || warn "받은 파일이 비어 있음"

version="${sha:0:7} $date"
echo "$version" >"$tmp/PRD.version"
mv -f "$tmp/PRD.md" "$tmp/AGENTS.md" "$tmp/PRD.version" "$dir/" || warn "파일을 옮기지 못함"
rm -rf "$tmp"
echo "[PRD] ${dir##*/}/PRD.md 받음: $spec_repo main, PRD 커밋 $version"
exit 0
