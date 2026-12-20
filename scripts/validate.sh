#!/usr/bin/env bash
# CodeDeploy 의 ValidateService 훅. 새 컨테이너가 실제로 요청을 받는지 확인한다.
#
# 실패하면 exit 1 만 한다. 롤백은 여기서 하지 않는다.
# 배포그룹의 "배포 실패 시 롤백"이 이전 성공 리비전을 재배포하는데, 그 번들에는 그때의
# image-tag.txt 가 들어 있어 정확히 이전 이미지로 돌아간다. 직접 구현하는 것보다 정확하다.
set -euo pipefail

# 앱을 직접 본다. 80 은 nginx 가 HTTPS 로 리다이렉트하고, 443 은 인증서 문제와 앱 문제를 구분하지 못한다.
# compose 가 앱의 8080 을 호스트 루프백에만 연다.
# Actuator 는 호스트에 열지 않는 관리 포트에 있으므로 메인 포트의 readiness 경로를 쓴다.
HEALTH_URL="http://127.0.0.1:8080/readyz"
MAX_ATTEMPTS=20
INTERVAL=3

for i in $(seq 1 "$MAX_ATTEMPTS"); do
  if body="$(curl -fsS --max-time 5 "$HEALTH_URL" 2>/dev/null)" \
     && printf '%s' "$body" | grep -q '"status":"UP"'; then
    echo "헬스체크 통과 ($i번째 시도): $body"
    exit 0
  fi
  echo "헬스체크 대기 중 ($i/$MAX_ATTEMPTS)"
  sleep "$INTERVAL"
done

echo "헬스체크 실패. $((MAX_ATTEMPTS * INTERVAL))초 동안 UP 응답이 없었다."
echo "--- 앱 컨테이너 로그 (마지막 50줄) ---"
docker logs --tail 50 devica-app 2>&1 || true
exit 1
