#!/usr/bin/env bash
# 20단계: 배포된 서버를 밖에서 빠르게 점검한다 (로그인 없이 확인할 수 있는 것만).
# 저장소 루트에서 Git Bash로 실행한다.
#
#   ./deploy/smoke-test.sh                                         deploy.env의 SERVER_HOST로 점검
#   ./deploy/smoke-test.sh http://anytime-chatssl.duckdns.org      다른 주소도 같이 점검 (여러 개 가능)
#
# 점검 항목 (주소마다)
#   1. 화면: / 가 200이고 앱 HTML(id="root")이 온다         → 프론트가 jar에 들어갔는지
#   2. 서버: /api/health 가 {"status":"ok"}                    → Spring이 떠 있는지
#   3. 인증: 토큰 없이 /api/rooms 를 부르면 401 + {code}         → 보안 설정이 살아 있는지
#   4. 채팅: 그 주소에서 /ws/chat 웹소켓 연결이 101로 열린다   → WS_ALLOWED_ORIGINS에 그 주소가 있는지
#   5. 채팅: 모르는 주소(Origin)에서는 403으로 막힌다            → 아무 사이트나 붙지 못하는지
set -uo pipefail

cd "$(dirname "$0")/.."

BASES=()
if [ -f deploy/deploy.env ]; then
  # shellcheck disable=SC1091
  source deploy/deploy.env
  [ -n "${SERVER_HOST:-}" ] && BASES+=("http://$SERVER_HOST")
fi
for a in "$@"; do BASES+=("${a%/}"); done
if [ ${#BASES[@]} -eq 0 ]; then
  echo "점검할 주소가 없다. deploy/deploy.env에 SERVER_HOST를 적거나 주소를 인자로 준다" >&2
  exit 1
fi

PASS=0
FAIL=0
ok()  { echo "  [통과] $1"; PASS=$((PASS + 1)); }
bad() { echo "  [실패] $1"; FAIL=$((FAIL + 1)); }

code_of() { curl -s -o /dev/null -w '%{http_code}' --max-time 10 "$@" || true; }

ws_code() {
  # 101이면 curl은 연결을 붙잡고 있다가 3초 뒤 끊는다 (그래서 || true)
  curl -s -o /dev/null -w '%{http_code}' --http1.1 --max-time 3 \
    -H 'Connection: Upgrade' -H 'Upgrade: websocket' -H 'Sec-WebSocket-Version: 13' \
    -H 'Sec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==' -H "Origin: $2" "$1/ws/chat" || true
}

for BASE in "${BASES[@]}"; do
  echo "== $BASE"

  html=$(curl -s --max-time 10 "$BASE/" || true)
  if [ "$(code_of "$BASE/")" = 200 ] && grep -q 'id="root"' <<<"$html"; then ok "화면이 뜬다"; else bad "화면(/)이 안 뜬다 → 배포할 때 SKIP_FRONTEND를 썼는지, deploy.sh 프론트 빌드 로그 확인"; fi

  health=$(curl -s --max-time 10 "$BASE/api/health" || true)
  if grep -q '"ok"' <<<"$health"; then ok "서버가 살아 있다 (/api/health)"; else bad "/api/health 응답 없음 → ssh로 'sudo journalctl -u anytime -n 60' 확인"; fi

  body=$(curl -s --max-time 10 "$BASE/api/rooms" || true)
  code=$(code_of "$BASE/api/rooms")
  if [ "$code" = 401 ] && grep -q '"code"' <<<"$body"; then ok "토큰 없이 부르면 401 {code, message}"; else bad "토큰 없는 /api/rooms 가 $code (401이어야 함)"; fi

  c=$(ws_code "$BASE" "$BASE")
  if [ "$c" = 101 ]; then ok "이 주소에서 채팅(웹소켓) 연결이 열린다"; else bad "이 주소에서 웹소켓이 $c (101이어야 함) → 서버 .env의 WS_ALLOWED_ORIGINS에 $BASE 가 있는지 확인"; fi

  c=$(ws_code "$BASE" "http://evil.example")
  if [ "$c" = 403 ]; then ok "모르는 주소에서는 채팅 연결이 막힌다 (403)"; else bad "모르는 Origin 웹소켓이 $c (403이어야 함)"; fi
done

echo
echo "통과 $PASS / 실패 $FAIL"
[ "$FAIL" -eq 0 ]
