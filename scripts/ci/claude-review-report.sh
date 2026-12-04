#!/usr/bin/env bash
# Claude 리뷰 결과(JSON)를 PR 댓글·실행 요약용 마크다운으로 바꾼다. .github/workflows/claude-review.yml 이 실행한다.
# 결과는 scripts/ci/claude-review.py 가 쓰고, review 칸의 형식은 .github/claude/review.schema.json 이다. 규칙과 이유는 docs/ci.md 6장.
#
# 사용: scripts/ci/claude-review-report.sh <결과 JSON 파일>
# 환경변수
#   REPO     owner/name. 지적한 줄을 PR head 커밋의 파일로 링크한다. 없으면 위치만 적는다
#   COMPACT  true 면 지적마다 제목과 위치만 적는다. 댓글 길이 한도를 넘을 때 워크플로가 쓴다
#   RUN_URL  COMPACT 일 때 전체 내용이 있는 실행 주소
set -euo pipefail

result="$1"
REPO=${REPO:-}
COMPACT=${COMPACT:-false}
RUN_URL=${RUN_URL:-}

# 첫 줄은 PR 댓글을 찾아 고쳐 쓰는 표시다.
echo "<!-- claude-review -->"
if jq -e '.rereview == true' "$result" > /dev/null 2>&1; then
  echo "## Claude 다시 리뷰"
  echo
  echo "이전 리뷰에서 지적한 것은 고쳐졌든 아니든 빼고, 새로 찾은 문제만 적었습니다."
else
  echo "## Claude 리뷰"
fi
echo

if ! jq -e '.status | type == "string"' "$result" > /dev/null 2>&1; then
  echo "리뷰하지 못했습니다: 결과가 없습니다. 실행 로그를 확인해 주세요."
  exit 0
fi

# Claude 가 쓴 글은 리뷰 대상 PR 의 영향을 받을 수 있다. @ 뒤에 폭 없는 공백을 넣어 사람을 호출(멘션)하지 못하게 한다.
# shellcheck disable=SC2016 # jq 프로그램이라 셸이 펼치지 않는다
defs='def safe: gsub("@"; "@\u200b");'

jq -r "$defs"'
  "기준 커밋 `\(.head_sha[0:7] // "?")` (`\(.base_ref // "?")` 대상)"
  + (if .model then " · \(.model) · effort \(.effort)" else "" end)
  + (if .usage then " · 토큰 입력 \(.usage.input_tokens) / 출력 \(.usage.output_tokens)" else "" end)
' "$result"
echo

if ! jq -e '.status == "ok" and (.review.findings | type == "array")' "$result" > /dev/null; then
  jq -r "$defs"' "리뷰하지 못했습니다: \(.message // "결과 형식이 맞지 않습니다" | safe)"' "$result"
  echo
  echo "<sub>다시 리뷰받으려면 이 PR에 \`/claude-review\` 댓글을 쓰세요.</sub>"
  exit 0
fi

jq -r "$defs"' "> " + (.review.summary | safe | gsub("\r?\n"; "\n> "))' "$result"
echo

total=$(jq '.review.findings | length' "$result")
if ((total == 0)); then
  if jq -e '.rereview == true' "$result" > /dev/null; then
    echo "**새로 찾은 문제가 없습니다.**"
  else
    echo "**의미 있는 문제를 찾지 못했습니다.**"
  fi
else
  jq -r '
    [.review.findings[].severity] as $s
    | "| 반드시 수정 | 권장 | 확인 필요 |\n| :---: | :---: | :---: |\n| \($s | map(select(. == "must")) | length) | \($s | map(select(. == "recommend")) | length) | \($s | map(select(. == "question")) | length) |"
  ' "$result"
  # 등급마다 절을 나눈다. 순서는 고정하고, 지적이 없는 등급은 절을 뺀다. 번호는 전체에서 이어서 매긴다.
  if [[ "$COMPACT" == "true" ]]; then
    echo
    echo "댓글 길이 한도를 넘어 지적마다 제목과 위치만 적었습니다. 설명·깨지는 경우·고치는 방향은 [실행 요약]($RUN_URL)에 있습니다."
  fi
  jq -r --arg repo "$REPO" --arg compact "$COMPACT" "$defs"'
    . as $r
    | [["must", "🔴 반드시 수정", "머지 전에 고쳐야 합니다."],
       ["recommend", "🟡 권장", "지금 깨지지는 않지만 고치면 좋습니다."],
       ["question", "⚪ 확인 필요", "문제인지 판단하려면 확인이 필요합니다."]] as $sections
    | [$sections[] as $sec | $r.review.findings[] | select(.severity == $sec[0])] as $ordered
    | $sections[] as $sec
    | [$ordered | to_entries[] | select(.value.severity == $sec[0])] as $items
    | select($items | length > 0)
    | "\n### \($sec[1])\n\($sec[2])\n",
      ($items[] | .key as $i | .value
        | (if .line > 0 then "\(.file):\(.line)" else .file end) as $at
        | (if .file as $f | ($r.deleted // []) | index($f) then "`\($at)` (이 PR에서 지운 파일)"
           elif $repo == "" then "`\($at)`"
           else "[`\($at)`](https://github.com/\($repo)/blob/\($r.head_sha)/\(.file)\(if .line > 0 then "#L\(.line)" else "" end))" end) as $loc
        # 코드 블록 울타리는 인용 안의 가장 긴 백틱 줄보다 길게 한다. 짧으면 인용이 블록을 닫고 밖으로 나온다.
        | ("`" * ([(.quote | [match("`+"; "g").length] | max // 0) + 1, 3] | max)) as $fence
        | "#### \($i + 1). \(.title | safe | gsub("\r?\n"; " "))\n\($loc)\n"
          + (if $compact == "true" then ""
             else "\n\(.explanation | safe)\n\n**이렇게 되면 깨집니다**: \(.scenario | safe)\n\n**고치는 방향**: \(.suggestion | safe)\n"
               + (if (.quote | length) > 0 then "\n<details><summary>해당 코드</summary>\n\n\($fence)\n\(.quote | safe)\n\($fence)\n\n</details>\n" else "" end)
             end))
  ' "$result"
fi

echo
if jq -e '(.omitted // []) | length > 0' "$result" > /dev/null; then
  jq -r '"<sub>전체 내용을 보내지 않고 diff 만 본 파일: \(.omitted | map("`\(.)`") | join(", "))</sub>\n"' "$result"
fi
echo "<sub>머지를 막지 않습니다. 다시 리뷰받으려면 이 PR에 \`/claude-review\` 댓글을 쓰세요. 이전에 지적한 것을 빼고 새로 생긴 문제만 찾아 새 댓글로 남깁니다.</sub>"
