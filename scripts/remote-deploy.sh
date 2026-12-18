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

# 앱 이미지는 최근 것부터 이 개수만 남긴다. 직전 태그는 개수와 상관없이 남긴다.
KEEP_RECENT_IMAGES=5

# 배포에 성공한 뒤에만 부른다. 기간이 아니라 개수로 남기므로 오래 배포하지 않았다가
# 배포해도 직전 이미지가 지워지지 않는다. 다음 배포가 실패하면 이 직전 이미지로 되돌린다.
cleanup_images() {
  local count=0 tag
  # 최근에 만든 이미지부터 나온다.
  for tag in $(docker image ls devica --format '{{.Tag}}'); do
    count=$((count + 1))
    if [ "${tag}" = "${NEW_TAG}" ] || [ "${tag}" = "${PREV_TAG}" ] || [ "${count}" -le "${KEEP_RECENT_IMAGES}" ]; then
      continue
    fi
    docker image rm "devica:${tag}" >/dev/null || echo "devica:${tag} 를 지우지 못했다. 다음 배포 때 다시 시도한다."
  done
  # 태그가 없는 이미지만 지운다. nginx·mysql·alloy 의 옛 버전 이미지는 버전을 올릴 때만 생기므로 그때 지운다.
  docker image prune -f >/dev/null
}

if bash "${RELEASE_DIR}/scripts/deploy.sh" && bash "${RELEASE_DIR}/scripts/validate.sh"; then
  echo "배포 완료: ${NEW_TAG}"
  cleanup_images || echo "이미지 정리에 실패했다. 배포는 성공했다."
  exit 0
fi

echo "배포 또는 헬스체크 실패. 직전 이미지로 되돌린다."
if [ -z "${PREV_TAG}" ] || [ "${PREV_TAG}" = "${NEW_TAG}" ]; then
  echo "되돌릴 직전 태그가 없다. 수동 확인이 필요하다."
  exit 1
fi
# 성공한 배포 뒤에만 이미지를 정리하고 직전 태그는 남기므로, 직전 이미지는 서버에 있다.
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
