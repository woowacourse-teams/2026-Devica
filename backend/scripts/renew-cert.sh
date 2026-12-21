#!/usr/bin/env bash
# 인증서를 갱신하고 nginx 가 새 인증서를 읽게 한다. 서버의 systemd 타이머가 하루 한 번 실행한다.
# certbot 은 만료 30일 전부터만 실제로 갱신하므로 매일 실행해도 된다.
set -euo pipefail

cd /opt/app
export COMPOSE_PROJECT_NAME=app

docker compose -f docker-compose.server.yml run --rm certbot renew --quiet
# 갱신되지 않았어도 reload 는 무해하다. 연결을 끊지 않고 설정과 인증서만 다시 읽는다.
docker compose -f docker-compose.server.yml exec -T nginx nginx -s reload
