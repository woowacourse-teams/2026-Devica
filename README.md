<a href="https://devica.co.kr/">
  <img src="docs/images/devica-intro.svg" width="100%" alt="DEVICA 전자제품 추천 서비스. 내 작업에 딱 맞는 노트북. 어떤 도구로 어떻게 일하는지 알려 주면 필요한 사양과 그 이유, 맞는 제품까지 찾아 드려요. Devica로 고르는 법: 01 질문에 답하며 찾아가요, 02 필요한 사양과 그 이유를 받아요, 03 맞는 제품을 최저가로 비교해요. 이유까지 설명해요, 가격은 매일 확인해요, 남은 고민은 함께. Devica를 만든 사람들: BE 밤밤, BE 와이제리, BE 라텔.">
</a>

<p align="center">
  <a href="https://devica.co.kr/"><b>Devica 바로가기 →</b></a>
  &nbsp;·&nbsp;
  <a href="https://github.com/woowacourse-teams/2026-Devica">Devica 깃허브</a>
  &nbsp;·&nbsp;
  <a href="https://github.com/Woohyeon-Hong">밤밤</a>
  &nbsp;·&nbsp;
  <a href="https://github.com/yj9107v">와이제리</a>
  &nbsp;·&nbsp;
  <a href="https://github.com/bin1225">라텔</a>
</p>

<br>

---

## 프로젝트 개요

Devica는 사용 목적과 작업 환경에 맞는 **노트북 권장 사양을 추천**하고, 그 조건에 맞는 **노트북의 가격을 비교**해 주는 서비스입니다.

- 서비스: https://devica.co.kr

### 주요 기능

| 기능          | 설명                                                                                  |
|-------------|-------------------------------------------------------------------------------------|
| 사양 추천 설문    | 직군과 사용 목적을 고르고, 쓰는 개발 도구와 작업 방식에 관한 질문에 답하면 권장 사양이 정해집니다.                          |
| 추천 사양과 그 이유 | 프로세서·메모리·저장 공간마다 왜 그만큼 필요한지 설명합니다. Mac과 Windows 결과를 함께 보여 줍니다.                   |
| 제품 목록·가격 비교 | 추천 사양이 필터로 채워진 채 제품 목록이 열립니다. 쿠팡, Apple, 대학생 스토어, 당근 등 판매처별 가격과 최저가를 비교할 수 있습니다. |
| 가격 최신화      | 판매처 가격을 매일 다시 확인해 최저가를 갱신합니다.                                                        |
| 질문 게시판      | 비슷한 환경의 개발자에게 노트북 선택에 관해 묻고 답할 수 있습니다.                                              |

<br>

## 기술 스택

| 구분             | 기술                                                                        |
|----------------|---------------------------------------------------------------------------|
| Backend        | Java 21, Spring Boot 4.1, Spring Data JPA, QueryDSL, Flyway, Gradle 9.5.1 |
| Frontend       | React 19, TypeScript, Vite 8, wouter, Biome, Vitest                       |
| Database       | MySQL 8.4                                                                 |
| Infrastructure | Docker, Docker Compose, Vercel(프론트엔드), AWS CodePipeline(백엔드 배포)          |

기술을 고른 근거는 [ADR](docs/adr/README.md)에 결정별로 정리되어 있습니다.

<br>

## 로컬에서 실행하기

```
브라우저 ──► Vite 개발 서버 :5173 ──(/api, /actuator 프록시)──► Spring Boot :8080 ──► MySQL :3306 (Docker)
```

### 사전 준비

| 도구                          | 버전              | 확인 명령                    |
|-----------------------------|-----------------|--------------------------|
| JDK                         | 21 (Temurin 권장) | `java -version`          |
| Docker Desktop (Compose V2) | 최신              | `docker compose version` |
| Node.js                     | 22.12 이상        | `node --version`         |

Gradle은 따로 설치하지 않습니다. 저장소의 Gradle Wrapper(`./gradlew`)가 9.5.1을 받아 씁니다.

### 1. 저장소 클론

```bash
git clone https://github.com/woowacourse-teams/2026-Devica.git
```

```bash
cd 2026-Devica
```

### 2. DB 컨테이너 실행

```bash
docker compose up -d
```

개발용 MySQL(`devica`, 포트 3306)과 테스트용 MySQL(`devica_test`, 포트 3307)이 함께 뜹니다. 계정은 `root` / `root`입니다.
`docker compose ps`에서 두 컨테이너가 모두 `(healthy)`가 될 때까지 기다립니다. 처음에는 20~40초 걸립니다.

> 3306 포트를 이미 다른 MySQL이 쓰고 있으면 개발용 컨테이너가 뜨지 않습니다. 그 MySQL을 끄고 다시 실행합니다.

### 3. 백엔드 실행

```bash
./gradlew bootRun
```

Windows에서는 `.\gradlew.bat bootRun`을 씁니다. IntelliJ에서 `DevicaApplication`을 실행해도 됩니다.

- 프로파일을 지정하지 않으면 `local` 프로파일로 실행되고, `src/main/resources/application-local.yml`의 DB 설정을 씁니다.
- 처음 실행하면 Flyway가 스키마와 기본 데이터(설문 질문, 예시 제품 등)를 넣습니다.
- 로그에 `Started DevicaApplication`이 보이면 준비된 것입니다. http://localhost:8080/actuator/health 가 `"status":"UP"`을 돌려줍니다.
- DB가 3306이 아닌 포트에 있으면 `DB_PORT` 환경 변수로 바꿉니다. 예: `DB_PORT=3308 ./gradlew bootRun`

### 4. 프론트엔드 실행

```bash
cd frontend
```

```bash
npm install
```

```bash
npm run dev
```

http://localhost:5173 에서 화면이 뜹니다. 개발 서버가 `/api`, `/actuator` 요청을 `localhost:8080`으로 넘기므로, 데이터를 보려면 3단계의 백엔드가 떠 있어야 합니다.
`npm install`은 커밋 훅(husky)도 함께 설치합니다.

<br>

## 테스트 실행

### 백엔드

테스트는 3307 포트의 테스트용 MySQL을 씁니다. 먼저 `docker compose up -d`로 컨테이너를 띄워 둡니다.

```bash
./gradlew test
```

### 프론트엔드

`frontend` 디렉터리에서 실행합니다.

| 명령                       | 내용                    |
|--------------------------|-----------------------|
| `npx vitest run`         | 컴포넌트 테스트(Vitest)      |
| `npm run test:analytics` | 분석 이벤트 테스트와 Vitest 전체 |
| `npm run lint`           | Biome 린트·포맷 검사        |
| `npm run build`          | 타입 검사와 프로덕션 빌드        |

<br>

## 문서

| 문서                                                                   | 내용                      |
|----------------------------------------------------------------------|-------------------------|
| [백엔드 개발 환경 가이드](docs/백엔드_개발_환경_가이드.md)                               | IDE 설정, 설정 파일이 그렇게 된 이유 |
| [프론트엔드 개발 환경 가이드](docs/프론트엔드_개발_환경_가이드.md)                           | 프론트엔드 세팅과 리뷰 흐름         |
| [아키텍처](docs/아키텍처.md)                                                 | 시스템 구성                  |
| [팀 컨벤션](docs/팀_컨벤션.md)                                               | 커밋·브랜치·PR·이슈 규칙         |
| [ADR](docs/adr/README.md)                                            | 기술 선택의 근거               |
| [전체 문서 목록](docs/README.md)                                           | 유스케이스, 배포·모니터링 가이드 등    |
| [Devica Wiki](https://github.com/woowacourse-teams/2026-Devica/wiki) | 팀 위키                    |
