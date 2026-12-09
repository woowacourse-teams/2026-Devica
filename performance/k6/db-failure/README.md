# DB 장애 전파 실험

DB가 멈춘 동안 DB를 쓰지 않는 API(설문, 추천)가 계속 응답하는지 잰다.

## 부하

API마다 `constant-arrival-rate`로 일정한 속도의 요청을 보낸다. 응답이 늦어도 예정된 요청은 계속 나간다. 1배는 예상 트래픽(ADR 0042)의 피크(분당 78명 방문)를 실험 내내 유지한 것이다.

| 묶음 | API | 방문당 호출 | 1배 분당 요청 |
| --- | --- | --- | --- |
| DB 안 씀 (`nodb_`) | 설문 | 0.33 | 26 |
| DB 안 씀 (`nodb_`) | 추천 | 0.52 | 41 |
| DB 씀 (`db_`) | 최저가 `products/min-price` | 1.12 | 87 |
| DB 씀 (`db_`) | 브랜드 `brands` | 0.51 | 40 |
| DB 씀 (`db_`) | 제품 상세 | 0.19 | 15 |
| DB 씀 (`db_`) | 검색어 있는 제품 목록 (캐시하지 않음) | 0.01 | 1 |
| DB 씀 (`db_`) | 게시판 목록 | 0.38 | 30 |
| DB 씀 (`db_`) | 게시글 상세, 댓글 | 각 0.30 | 각 23 |
| 캐시 (`cache_`) | 제품 목록 (`product-list`와 같은 조건, 0~2페이지) | 1.52 | 119 |

요청 제한 시간은 60초다. 커넥션 대기(30초) 뒤의 500과 클라이언트 타임아웃을 구분하기 위해서다.

## 실행

```bash
cd performance/k6/db-failure
K6_CSV_TIME_FORMAT=unix_milli BASE_URL=http://api.dev.devica.co.kr LOAD_SCALE=1 DURATION=15m \
  k6 run --out csv=../../results/db-failure-x1-$(date +%Y%m%d-%H%M).csv load.js
```

| 환경 변수 | 기본값 | 뜻 |
| --- | --- | --- |
| `LOAD_SCALE` | 1 | 모든 API의 RPS에 곱하는 배수 |
| `DURATION` | 15m | 장애 전 3분 + 장애 + 복구 후 5분이 들어가는 길이 |

시작 시 제품 목록과 게시판 목록에서 상세 요청에 쓸 제품 id와 게시글 id를 받는다. DB가 멈춘 뒤에 시작하면 이 단계에서 실패한다.

## 집계

```bash
python3 summarize.py ../../results/<파일>.csv --outage <재부팅 시각> <DB 복구 시각> --bucket 10
```

- 묶음별·API별 상태 코드 분포, 오류율, p50·p95·max, 첫 오류·마지막 오류 시각을 낸다.
- `--outage`를 주면 장애 전·중·후로 나눠 집계한다. 시각은 KST `HH:MM:SS`다.
- 상태 `timeout`은 60초 안에 응답이 없던 요청, `conn-error(코드)`는 연결 자체가 실패한 요청이다.
- 시각은 요청을 보낸 시각이다. `load.js`가 요청마다 `sent_ms` 태그로 남긴다.
