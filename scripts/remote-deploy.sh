#!/usr/bin/env bash
# 배포 워크플로(.github/workflows/deploy.yml)가 SSM 으로 실행한다. 번들은 이미 /opt/app/release 에 풀려 있다.
# 배포하고 헬스체크한다. 실패하면 직전 이미지 태그로 되돌린 뒤 실패로 끝낸다.
# CodeDeploy 의 "배포 실패 시 롤백"을 대신한다.
set -euo pipefail

APP_DIR=/opt/app
RELEASE_DIR="${APP_DIR}/release"
export COMPOSE_PROJECT_NAME=app

# deploy.sh 가 .env 의 IMAGE_TAG 를 새 태그로 바꾸므로, 바꾸기 전에 기억해 둔다.
PREV_TAG="$(grep -E '^IMAGE_TAG=' "${APP_DIR}/.env" | cut -d= -f2 || true)"
NEW_TAG="$(cat "${RELEASE_DIR}/image-tag.txt")"
echo "직전 태그: ${PREV_TAG:-없음} → 배포할 태그: ${NEW_TAG}"

if bash "${RELEASE_DIR}/scripts/deploy.sh" && bash "${RELEASE_DIR}/scripts/validate.sh"; then
  echo "배포 완료: ${NEW_TAG}"
  exit 0
fi

echo "배포 또는 헬스체크 실패. 직전 이미지로 되돌린다."
if [ -z "${PREV_TAG}" ] || [ "${PREV_TAG}" = "${NEW_TAG}" ]; then
  echo "되돌릴 직전 태그가 없다. 수동 확인이 필요하다."
  exit 1
fi
# deploy.sh 는 일주일치 이미지를 남기므로 직전 이미지는 서버에 있다.
if ! docker image inspect "devica:${PREV_TAG}" >/dev/null 2>&1; then
  echo "서버에 devica:${PREV_TAG} 이미지가 없다. 수동 실행으로 그 태그를 다시 배포한다."
  exit 1
fi

sed -i "s|^IMAGE_TAG=.*|IMAGE_TAG=${PREV_TAG}|" "${APP_DIR}/.env"
cd "${APP_DIR}"
docker compose -f docker-compose.server.yml up -d app
if bash "${RELEASE_DIR}/scripts/validate.sh"; then
  echo "직전 이미지 ${PREV_TAG} 로 되돌렸다."
else
  echo "직전 이미지 ${PREV_TAG} 로도 헬스체크에 실패했다. 수동 확인이 필요하다."
fi
exit 1
