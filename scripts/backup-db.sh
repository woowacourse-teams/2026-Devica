#!/usr/bin/env bash
# 서버 안의 MySQL 을 덤프해 S3 백업 버킷에 올린다. systemd 타이머가 매일 한 번 실행한다.
# 버킷 이름은 레포에 두지 않고 서버 .env 의 BACKUP_BUCKET 에서 읽는다.
# 서버 역할에는 삭제 권한이 없으므로, 오래된 백업은 버킷의 수명 주기 규칙이 지운다.
set -euo pipefail

APP_DIR="${APP_DIR:-/opt/app}"
MYSQL_CONTAINER="${MYSQL_CONTAINER:-devica-mysql}"
AWS_REGION="${AWS_REGION:-ap-northeast-2}"

# .env 는 셸 문법이 아닐 수 있어 source 하지 않고 필요한 값만 읽는다.
env_value() {
  grep -E "^$1=" "$APP_DIR/.env" | tail -n 1 | cut -d= -f2- || true
}

BACKUP_BUCKET="$(env_value BACKUP_BUCKET)"
ENVIRONMENT="$(env_value SPRING_PROFILES_ACTIVE)"
: "${BACKUP_BUCKET:?.env 에 BACKUP_BUCKET 이 없다}"
: "${ENVIRONMENT:?.env 에 SPRING_PROFILES_ACTIVE 가 없다}"

STAMP="$(date +%Y-%m-%dT%H%M)"
KEY="${ENVIRONMENT}/devica-${STAMP}.sql.gz"
DUMP_FILE="$(mktemp "${TMPDIR:-/tmp}/devica-backup.XXXXXX")"
trap 'rm -f "$DUMP_FILE"' EXIT

# 비밀번호는 컨테이너 안의 환경 변수로만 넘겨, 서버의 프로세스 목록에 드러나지 않게 한다.
# --single-transaction 은 서비스를 멈추지 않고 한 시점의 일관된 InnoDB 데이터를 뜬다.
docker exec "$MYSQL_CONTAINER" sh -c \
  'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysqldump -uroot \
     --single-transaction --routines --triggers --events --set-gtid-purged=OFF \
     --databases "$MYSQL_DATABASE"' \
  | gzip > "$DUMP_FILE"

# mysqldump 는 끝까지 쓴 경우에만 마지막 줄에 완료 표시를 남긴다. 잘린 덤프는 올리지 않는다.
LAST_LINE="$(gzip -dc "$DUMP_FILE" | tail -n 1)"
if [[ "$LAST_LINE" != "-- Dump completed"* ]]; then
  echo "덤프가 끝까지 쓰이지 않았다. 업로드하지 않는다." >&2
  exit 1
fi

aws s3 cp "$DUMP_FILE" "s3://${BACKUP_BUCKET}/${KEY}" --region "$AWS_REGION" --only-show-errors
echo "백업 완료: s3://${BACKUP_BUCKET}/${KEY} ($(du -h "$DUMP_FILE" | cut -f1))"
