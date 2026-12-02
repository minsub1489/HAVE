# HAVE 개발 폴더

HAVE(AI 협업 결과물 인간 승인 증명 시스템)를 클라이언트–서버 구조로 만드는 데 필요한 것을 한 폴더에 모았습니다. 소프트웨어공학 9조 · 개발 마감 2026-12-04.

**이 폴더가 개발의 루트입니다.** 문서에서 "저장소 루트"라고 하면 이 폴더를 가리킵니다.

**두 단계로 진행합니다.** 11/30(월) 18시까지는 연락 없이 각자 일하고(1단계), 11/30 저녁에 한 번에 합친 뒤 남은 일을 다시 나눕니다(2단계). 1단계에 지킬 규칙은 가이드라인 8.6에 있습니다. 시작하기 전에 꼭 읽어 주세요.

> **지금은 2단계의 마무리입니다.** 1단계는 11/30에 `main`으로 합쳤고(태그 `phase1-integrated`), 2단계(출발점 태그 `phase2-base`)는 팀장 혼자 `main`에서 묶음 0 ~ 10으로 진행했습니다. **유스케이스 UC01 ~ UC10이 서버와 화면에 모두 구현돼 있습니다.** 어디까지 확인했고 무엇이 남았는지는 `docs/phase2/진행기록.md`, 화면에서 확인할 순서는 `docs/scenario-checklist.md`에 있습니다. 이 README의 2 · 4절은 11/28 착수 때의 기록이라 그대로 두었고, 지금 상태는 아래 "2.1"에 적었습니다.

## 1. 무엇이 들어 있나

| 경로 | 내용 |
| --- | --- |
| `HAVE_최종_개발_가이드라인.md` | 누가 무엇을 맡는지(4절), 계약(5절), 일정(7절), 협업 규칙(8절). **가장 먼저 읽습니다** |
| `docs/api.md` | 모든 REST 주소의 요청 · 응답 예시 JSON |
| `docs/design-changes.md` | 설계와 달라진 점의 기록, 설계서에 답이 없던 18건과 그 결정 |
| `docs/scenario-checklist.md` | 시나리오 S1 ~ S13을 화면에서 누르는 순서와 기대 결과 |
| `docs/test-handoff.md` | 최종 발표 테스트 인수인계 기준(화이트박스 · 코드 검사 · 상태 · 퍼포먼스 · 스트레스) |
| `docs/test-report.md` | **최종 발표 테스트 실행 결과 보고서** (`stub` · `jdbc` 실측, 코드 검사표, 브라우저 검증, 재현 가이드) |
| `docs/phase2/진행기록.md` | 2단계에서 어디까지 했는지, 알려 둘 것 |
| `docs/phase1/A.md` ~ `D.md` | 1단계 메모. 못 끝낸 항목, 공용 파일 변경 요청, 설계 변경 기록, 통합 때 알릴 점을 **자기 파일에만** 적음 |
| `docs/reference/` | 용어 · 상태 통일표 사본 |
| `AGENTS.md` · `CLAUDE.md` | AI 코딩 도구가 먼저 읽는 안내(1단계 규칙, 파일 소유, Spring Boot 4 주의점) |
| `have-server/` | 서버. Java 21 + Spring Boot 4.1.3 + JDBC + PostgreSQL. 공개 검증 페이지도 여기서 내려 줌 |
| `have-chrome-extension/` | 크롬 확장 프로그램 1.2.0(서버 연동판). 구조는 `읽어주세요.md` |
| `tools/` | 시연 데이터(`demo-seed.mjs`), 시나리오 점검(`scenario-check.mjs`), 상태·성능·스트레스·동시성 계측(`perf-stress-driver.mjs`) |
| `run-stub.bat` · `run-jdbc.bat` | 더블클릭으로 서버 실행(DB 없이 / PostgreSQL) |
| `팀원공유용_v3/` | 제출한 설계 산출물. **읽기만 하고 고치지 않습니다** |
| `.env.example` | 서버가 읽는 환경 변수 목록 |

## 2. 이미 되어 있는 것

| 무엇 | 상태 |
| --- | --- |
| 서버 프로젝트(빌드, 실행 프로필 `stub` · `jdbc`) | 빌드되고 두 프로필 모두 서버가 뜸. 구현된 주소는 `GET /api/health` 하나 |
| 공통 오류 응답(`ApiError` · `ApiException`) | 구현됨. 없는 주소도 같은 모양의 404로 응답 |
| 해시 · 키 정렬 JSON(`HashTool` · `CanonicalJson`) | 구현됨. 확장 프로그램의 `core.js`와 같은 값을 냄 |
| 코드 값 enum 18개(`have.common.code`) | DB 문서 부록 A와 같은 값 |
| 서브시스템 사이의 인터페이스 11개와 값 객체 | **11/28 고정.** 1단계 동안 바꾸지 않음(가이드라인 4.8, 5.3) |
| 저장 계약(`TableMapping` · `IPersistence` · `Repository`)과 메모리 구현 `StubPersistence` | 고정 · 구현됨. 자기 Repository를 1단계에 바로 테스트할 수 있음(가이드라인 5.5) |
| 공용 대역(`PlaceholderConfiguration`) | 구현됨. 다른 사람의 구현이 없어도 자기 브랜치에서 서버와 테스트가 뜸. 진짜 구현이 생기면 자동으로 빠짐 |
| 옵서버 등록과 저장 구현 선택(`HaveServerBootstrap`) | 구현됨. `WorkStatusObserver`를 구현한 클래스에 `@Component`만 붙이면 등록되고, 저장 구현은 `@Profile`로 정해짐 |
| 테이블 31개의 스키마 SQL(`db/schema`) | `jdbc` 프로필로 서버를 켜면 자동으로 만들어짐 |
| 확장 프로그램 `app.js` 분리 | 화면별 파일 11개 + `start.js`. 동작은 1.1.0과 같음 |
| `docs/api.md` | 예시 JSON이 모두 있음. 11/28 고정 |
| 설계서에 답이 없던 18건 | 11/28에 모두 결정(`docs/design-changes.md` 2절) |

(11/28 당시) 서비스 · 진입점 · PostgreSQL 저장 구현 · 화면의 서버 연동은 아직 없었습니다. 공용 대역은 2단계에서 지웠습니다.

### 2.1 지금 상태 (2단계)

| 무엇 | 상태 |
| --- | --- |
| 서버 | `docs/api.md`의 모든 주소가 구현됨. `stub`(메모리) · `jdbc`(PostgreSQL) 두 프로필 |
| 확장 프로그램 | 서버 방식. 로그인 → 작업 등록 → 이해 확인 → 검토 → 최종 승인 · 반려 → 증명서 · 공유 링크 → 재제출 · 철회 → 이력 · 알림 · 팝업까지 서버에 연결됨 |
| 공개 검증 페이지 | 구현됨(`/verify/index.html`). 공유 링크의 토큰이나 증명서 번호로 검증 |
| 시연 · 점검 도구 | `node tools/demo-seed.mjs`(상태별 작업 11건), `node tools/scenario-check.mjs`(S1 ~ S12를 REST로 점검), `node tools/perf-stress-driver.mjs`(상태·퍼포먼스·스트레스·동시성 계측) |
| 테스트 | 서버 **336/336**(PostgreSQL 16 연동 10개 포함, 건너뜀 0), 확장 프로그램 · 공개 검증 페이지 **80/80**, `scenario-check` **`stub` 144/144 · `jdbc` 144/144**, `jdbc` `perf-stress-driver` 50~800 req/s 오류율 0% · `RECOVERY` p95 `4.17ms` · 부하 후 해시 체인 `valid: true`, 공개 검증 브라우저 UI 확인 (`docs/test-report.md`) |
| 남은 것 | 실제 Chrome 확장 프로그램(`chrome://extensions`)에서의 수동 화면 확인(팝업·배지 포함, `docs/scenario-checklist.md`) 및 12/4 최종 태그·제출 |

**확인한 것 — 11/28 착수 때**(Linux, JDK 21, Gradle 8.14.3, PostgreSQL 16, Node 22)

- 서버 테스트 17개 통과: 서버 기동, 상태 확인 주소, 404 오류 모양, 해시, 키 정렬 JSON, enum과 CHECK 제약의 일치, `StubPersistence`(자동 번호 · 복합 키 · 조건 · 삭제), 공용 대역(구현이 없을 때만 들어가고 있으면 빠짐)
- 공용 대역을 실제 서버 구성으로도 확인: 다른 서브시스템의 인터페이스를 받는 서비스만 있는 상태에서 서버가 뜨고(대역이 들어감), 진짜 구현을 더하면 그것이 쓰이고 빈이 둘이 되지 않음
- `stub` 프로필로 서버 기동(DB 없음), `jdbc` 프로필로 기동(테이블 31개 · 외래 키 40개 생성, 두 번째 기동에서도 오류 없음)
- 스키마의 제약이 실제로 막는지: 진행 중 검토 요청 1개 제한, 작업마다 검토자 · 최종 승인자 1명, 복합 외래 키, 코드 값 CHECK, 점수 범위
- `app.js`를 나눈 뒤 화면 74개의 출력이 원본과 같고, 등록부터 승인 · 공개 검증 · 철회까지의 클릭 흐름이 원본과 같음
- 확장 프로그램 규칙 테스트 7개 통과

**확인하지 못한 것**

- (11/30에 팀장 PC에서 확인함: Windows · Temurin 21에서 `gradlew.bat test` · `bootRun`이 됨. 단 아래 3.2의 한글 경로 주의) **Windows에서 `gradlew.bat`으로 실행하는 것.** 위 확인은 같은 버전의 Gradle을 직접 설치한 Linux에서 했습니다. 래퍼가 처음 실행될 때 Gradle을 내려받는 과정은 확인 환경의 네트워크 제한 때문에 끝까지 보지 못했습니다. 처음 받는 사람이 3절대로 해 보고, 안 되면 바로 알려 주세요.
- 실제 Chrome에 확장 프로그램을 설치해 눌러 보는 것. 화면 확인은 `app.html`을 브라우저로 직접 열어 자동으로 했습니다.

## 3. 시작하기

### 3.1 준비

| 필요한 것 | 버전 | 쓰임 |
| --- | --- | --- |
| JDK | **21** (Temurin 21 권장) | 서버. 21이 아니면 빌드되지 않습니다. `java -version`이 21로 나오고 `JAVA_HOME`이 그 JDK를 가리켜야 합니다 |
| Chrome | 최신 | 확장 프로그램 |
| Git | — | |
| PostgreSQL | 16 이상 | `jdbc` 프로필에만 필요 |
| Node.js | 18 이상 | 확장 프로그램 테스트, 시연 작업 만들기(`tools/demo-seed.mjs`) |

Gradle은 설치하지 않습니다. `gradlew`가 처음 실행될 때 내려받습니다(몇 분 걸립니다).

### 3.2 서버 실행

**가장 간단한 방법**: `run-stub.bat`을 더블클릭합니다(DB 없이). PostgreSQL로는 `.env.example`을 `.env`로 복사해 값을 채우고 `run-jdbc.bat`(3.4). 명령으로 할 때:

```
cd have-server
gradlew.bat test
gradlew.bat bootRun
```

- macOS · Linux · Git Bash에서는 `./gradlew`를 씁니다. `permission denied`가 나오면 `chmod +x gradlew`를 한 번 실행합니다. PowerShell에서는 `.\gradlew.bat`입니다.
- 브라우저에서 `http://localhost:8080/api/health`를 열어 `{"status":"UP","profile":"stub"}`이 나오면 됩니다.
- 끌 때는 `Ctrl + C`. `stub` 프로필은 DB 없이 메모리에만 저장하므로 서버를 끄면 데이터가 사라집니다.
- 8080 포트를 다른 프로그램이 쓰고 있으면 `gradlew.bat bootRun --args="--server.port=8081"`.
- `bootRun`의 진행 표시는 `80% EXECUTING`에서 멈춘 채로 있습니다. 서버가 떠 있는 동안에는 100%가 되지 않는 것이 정상이고, `Started HaveServerApplication`이 보이면 떠 있는 것입니다.
- **Windows에서 이 폴더의 경로에 한글이 있으면**(예: `바탕 화면\소프트웨어공학\팀플\…`) Gradle 테스트가 전부 `ClassNotFoundException`으로 실패합니다(코드와 무관). 드라이브 문자를 붙여 그 경로에서 실행합니다. 명령 프롬프트(cmd)에서:
  ```
  subst H: "C:\Users\<이름>\Desktop\소프트웨어공학\팀플\<레포 폴더>"
  H:
  cd \have-project\have-server
  gradlew.bat test
  ```
  `subst`는 PC를 다시 켜면 사라지므로 그때 다시 실행합니다. git 명령도 `H:\`에서 하면 됩니다. 가장 간단한 방법은 레포를 한글이 없는 경로(예: `C:\Users\<이름>\HAVE`)에 받는 것입니다.

### 3.3 확장 프로그램 열기

1. Chrome 주소창에 `chrome://extensions`
2. 오른쪽 위 **개발자 모드**를 켬
3. **압축해제된 확장 프로그램을 로드합니다** → `have-chrome-extension` 폴더 선택
4. 툴바의 HAVE 아이콘 → `사이드 패널` 또는 `새 탭에서 열기`

2단계 기반(11/30)부터 서버가 떠 있어야 열립니다(로그인 화면이 먼저 나옵니다). 시연 계정은 `haneul@have.test`(김하늘 · 작성자) · `jieun@have.test`(김지은 · 검토자) · `seoyeon@have.test`(박서연 · 최종 승인자) · `dohyun@have.test` · `woojin@have.test`이고 비밀번호는 모두 `have-demo-1128`입니다(`docs/api.md` 3절). 서버를 띄운 뒤 이 폴더에서 `node tools/demo-seed.mjs`를 실행하면 상태별 시연 작업 11건이 만들어집니다(`--basic`이면 6건). `node tools/scenario-check.mjs`는 통합 시나리오 S1 ~ S12를 REST로 점검하고 통과 수를 출력합니다. 화면 점검표는 `docs/scenario-checklist.md`입니다. 파일을 고친 뒤에는 `chrome://extensions`에서 새로 고침(↻)을 누릅니다. 테스트는 이 폴더에서 `node --test have-chrome-extension/tests/*.test.js have-server/src/test/js/*.test.js`(cmd에서 `*`가 안 풀리면 Git Bash에서 실행).

### 3.4 PostgreSQL로 실행 (`jdbc` 프로필)

1. PostgreSQL 16을 설치하고 `docs/phase1/D-postgresql.md`의 "새 DB 만들기"를 한 번 실행합니다. 감사 이력을 고칠 수 없게 하려고 초기화 계정(`have_init`)과 앱 계정(`have_app`)을 나눕니다.
2. `.env.example`을 `.env`로 복사해 두 계정의 비밀번호와 `HAVE_TOKEN_SECRET`(길고 임의인 값)을 채웁니다. `.env`는 git에 올리지 않습니다.
3. `run-jdbc.bat`을 더블클릭합니다. 명령으로 하려면 같은 환경 변수를 넣고 `have-server`에서 `gradlew.bat bootRun --args="--spring.profiles.active=jdbc"`.

- 서버가 시작할 때 테이블 31개와 시드 계정을 만듭니다(이미 있으면 건너뜀).
- 스키마 SQL을 고친 뒤에는 이미 만들어진 테이블이 바뀌지 않습니다. 개발 중에는 DB를 지우고 다시 만듭니다.
- PostgreSQL을 쓰는 서버 테스트 9개는 `HAVE_D3_TEST_DB_*` 환경 변수가 있을 때만 돕니다(같은 문서의 "권한 확인과 테스트").

## 4. 각자 어디서 시작하나

### 4.1 착수 (11/28 저녁)

1. 팀장이 이 폴더를 레포에 올리고 A~D를 알립니다.
2. 각자 레포를 받고 **같은 커밋에서** 자기 브랜치를 만듭니다: `git switch -c phase1/a`(B는 `phase1/b` …).
3. JDK 21을 설치하고 `have-server`에서 `gradlew.bat test`가 통과하는지 확인합니다.
4. 가이드라인 0절, 4절의 자기 부분, **8.6(1단계 규칙)**을 읽습니다.

### 4.2 1단계 (11/28 ~ 11/30 18시, 연락 없음)

| 담당 | 1단계 점수 | 첫 항목 | 먼저 읽을 곳 |
| --- | --- | --- | --- |
| A 작업 · 버전 · 재제출 | 33.5점 | A10 저장 대응 → A8 `getReviewTarget` → A7 `setWorkStatus` | 가이드라인 4.4 · 5.4 · 5.5, `docs/api.md` 4절 |
| B 검토 · 권한 | 33점 | B3 사용자 · 구성원 대응 → B2 권한 정책 → B1 로그인 | 가이드라인 4.5 · 5.4, `docs/api.md` 3 · 5절 |
| C 승인 · 증명서 · 검증 | 33점 | C10 저장 대응 → C3 `IApprovalStatus` → C1 승인 건 조회 | 가이드라인 4.6, `docs/api.md` 6~8절 |
| D 기반 · 저장 · 이력 · 알림 · 토큰 | 33.5점 | D8 감사 이력 대응 → D19 토큰 · 로그인 주소 → D6 이력 기록 | 가이드라인 4.7 · 5.5, `docs/api.md` 3 · 10절 |

- 목록은 위에서부터 합니다. 앞쪽이 통합 때 다른 사람이 부르는 것입니다.
- 다른 사람의 인터페이스는 테스트에서 Mockito로 대신합니다. main 코드에서 구현하지 않습니다(공용 대역이 이미 있음).
- 고정된 파일(인터페이스, `docs/api.md`, 스키마 등)을 바꿔야 할 것 같으면 바꾸지 말고 `docs/phase1/<담당>.md`에 적습니다.
- 18시까지 `gradlew test`가 통과하는 상태로 브랜치를 원격에 올리고, 메모의 "못 끝낸 항목"을 채웁니다.

### 4.3 통합과 2단계

- **11/30 저녁**: 팀장이 D → B → A → C 순서로 합치고, 서버를 띄워 API로 정상 흐름을 확인합니다(가이드라인 7.2).
- **12/1 오전**: 남은 일을 다시 나눕니다(가이드라인 4.3). 기본안은 4.4~4.7의 "2단계 기본안"입니다.
- **2단계(11/30 변경)**: 위 기본안 대신 `HAVE_2단계_개발_가이드라인.md`대로 했습니다. 팀장 혼자 `main`에서 작업 묶음 0 ~ 10을 순서대로 끝냅니다(12/1 목표 1, 12/2 목표 2, 12/3 18시 기능 동결, 12/4 제출).

## 5. AI 도구로 작업할 때

이 폴더에서 AI 도구를 실행하면 `AGENTS.md`(Claude Code는 `CLAUDE.md` → `AGENTS.md`)를 읽습니다.

**2단계(지금)** 는 팀장이 Claude 데스크톱 앱의 **Code 탭**(Claude Code, 환경 **Local**)으로 진행합니다. 레포를 한글이 없는 경로(예: `C:\Users\<이름>\HAVE`)에 받고, 프로젝트 폴더로 그 안의 `have-project`를 고릅니다(`HAVE_2단계_개발_가이드라인.md` 7.1).

첫 요청 예:

```
docs/phase2/진행기록.md와 HAVE_2단계_개발_가이드라인.md를 읽고 지금 상태와 다음 묶음의 계획을 말해줘.
```

AI 도구가 Spring Boot 3 기준의 코드를 내는 일이 잦습니다. `AGENTS.md` 5절에 Spring Boot 4에서 달라진 이름을 적어 두었습니다.

1단계(11/28 ~ 11/30)에는 각자 "나는 팀원 B이고 지금은 1단계야. 가이드라인 4.5의 B2를 구현하려고 해."처럼 담당과 항목을 알려 주고 시작했습니다.

## 6. 규칙 요약

자세한 내용은 가이드라인 8절과 `AGENTS.md` 4절에 있습니다.

**1단계(11/30 18시까지)**

- 자기 브랜치(`phase1/a` 등)에서만 일하고, 다른 사람의 브랜치를 가져오지 않습니다.
- 자기 패키지 · 자기 파일만 만들고 고칩니다. 공용 파일 목록은 가이드라인 8.6에 있습니다.
- 다른 사람의 인터페이스를 main 코드에서 구현하지 않습니다. 테스트에서 Mockito로 대신합니다.
- 계약에 없는 것이 필요하면 우회하지 말고 메모(`docs/phase1/<담당>.md`)와 `// TODO(통합)`으로 남깁니다.

**언제나**

- 이름은 설계서 그대로. 유스케이스를 늘리지 않습니다. `팀원공유용_v3`를 고치지 않습니다.
- 설계와 달라지면 `docs/design-changes.md`에 기록합니다(1단계에는 각자의 `docs/phase1/<담당>.md`에 적고 통합 때 옮겼습니다).
- 2단계에는 팀장이 `main`에 묶음 단위로 커밋합니다(`HAVE_2단계_개발_가이드라인.md` 4절 결정 12 · 7절). 테스트가 통과한 상태로만 올립니다.
- 비밀번호, DB 접속 값, 서명 키, 업로드된 파일은 올리지 않습니다.
