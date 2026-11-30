#!/usr/bin/env bash
# 20단계 시연용: 모임 하나를 '어제 끝난 모임'으로 바꿔서 평가(16단계) 흐름을 바로 보여 준다.
# 저장소 루트에서 Git Bash로 실행한다.
#
#   ./deploy/demo-end-room.sh 23      23번 모임을 어제 12:00~13:00 모임으로 바꾼다
#
# 그다음 1분 안에 크론(18단계)이 그 모임을 완료(DONE)로 바꾸고 참여자에게 '모임은 어땠나요?' 알림을 보낸다.
# 앱에서 새로고침하면 홈에 평가 배너가 뜬다. 점수가 매너 점수에 반영되는 건 서버 설정상 평가 60분 뒤다.
#
# 주의: 서버 DB를 직접 바꾼다. 시연용 모임에만 쓴다. 모임 id는 모임 상세 주소(#/rooms/23)의 숫자다.
set -euo pipefail

cd "$(dirname "$0")/.."

ROOM_ID=${1:-}
if ! [[ "$ROOM_ID" =~ ^[0-9]+$ ]]; then
  echo "사용법: ./deploy/demo-end-room.sh <모임 id 숫자>   (모임 상세 주소 #/rooms/23 의 23)" >&2
  exit 1
fi

[ -f deploy/deploy.env ] || { echo "deploy/deploy.env 가 없다 (deploy.env.example 참고)" >&2; exit 1; }
# shellcheck disable=SC1091
source deploy/deploy.env
: "${SERVER_HOST:?deploy.env에 SERVER_HOST를 적는다}"
SSH_OPTS=(-o StrictHostKeyChecking=accept-new -o ConnectTimeout=10)
[ -n "${SSH_KEY:-}" ] && SSH_OPTS+=(-i "$SSH_KEY")

# 서버에서 .env의 DB 계정만 골라 읽어 MySQL에 접속한다 (비밀번호는 화면에 나오지 않는다)
ssh "${SSH_OPTS[@]}" "${SERVER_USER:-ubuntu}@$SERVER_HOST" "sudo bash -s -- $ROOM_ID" <<'REMOTE'
set -euo pipefail
ROOM_ID=$1
env_get() { grep -E "^$1=" /opt/anytime/.env | head -n 1 | cut -d= -f2-; }
DB_USER=$(env_get DB_USER)
DB_PASSWORD=$(env_get DB_PASSWORD)
DB_NAME=$(env_get DB_NAME)
docker exec -i -e MYSQL_PWD="$DB_PASSWORD" anytime-mysql \
  mysql -u"$DB_USER" "$DB_NAME" --default-character-set=utf8mb4 -t -e "
UPDATE rooms SET meet_date = CURDATE() - INTERVAL 1 DAY, start_min = 720, end_min = 780
 WHERE id = $ROOM_ID AND status = 'OPEN';
SELECT ROW_COUNT() AS changed;
SELECT r.id, r.title, r.meet_date, r.status,
       (SELECT COUNT(*) FROM room_members m WHERE m.room_id = r.id AND m.left_at IS NULL) AS members
  FROM rooms r WHERE r.id = $ROOM_ID;"
REMOTE

echo
echo "바뀐 행(changed)이 1이고 members가 2 이상이면 1분 안에 '모임은 어땠나요?' 알림이 간다."
echo "changed가 0이면 이미 끝났거나 취소된 모임이거나 id가 틀린 것이다. members가 1이면 자동 취소된다."
