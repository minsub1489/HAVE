# HAVE 2단계 개발 가이드라인 (11/30 밤 ~ 12/4, 단독 개발)

9조 · AI 협업 결과물 인간 승인 증명 시스템 · 2026-11-30 작성 · 같은 날 16시 개정 · 팀장

**11/30 16시에 계획을 바꿨습니다.** 2단계를 네 명이 나눠 연락 없이 진행하려던 계획을 접고, **팀장 혼자 남은 개발을 모두 끝냅니다.** 이 문서는 그 계획입니다. 1절에 지금까지 진행된 사항, 6절에 남은 일을 순서대로 묶은 작업 묶음 10개, 7 · 8절에 일하는 방법과 일정이 있습니다.

- 1단계 문서(`HAVE_최종_개발_가이드라인.md`)의 구조 · 계약 · 코딩 표준은 그대로 유효합니다. 일정과 분담(4.4 ~ 4.7 "2단계 기본안", 7.1의 12/1 이후, 8.6 · 8.7)은 이 문서로 대체합니다.
- 두 문서가 다르면 이 문서를 따릅니다.
- 선택지가 있던 일은 정해서 적었습니다(4절).

---

## 0. 한눈에 보기

| 항목 | 내용 |
| --- | --- |
| 지금 상태 | 1단계를 `main`에 합침(태그 `phase1-integrated`). 같은 날 C가 2단계 일부를 올림(PR #6: 반려 · 철회 · 발급 재시도 · 링크 중지 · 이력 조회 서버, 최종 승인 · 증명서 · 이력 화면. PR #7: 증명서 번호로 공개 검증). 그 위에 2단계 기반 작업을 합침(묶음 0): 서버 테스트 252개 · 화면 쪽 테스트 48개 통과, 로그인하면 모든 화면이 서버 데이터로 그려짐 |
| 남은 일 | ① 화면의 버튼을 서버에 연결(등록 · 이해 확인 · 검토 · 재제출 · 알림. 최종 승인 · 증명서 · 이력은 C가 연결함) ② 서버의 2단계 주소 5개(재제출 · 수정 요청 · 취소 · 답변 임시 저장 · 검토 임시 저장. 반려 · 철회 · 발급 재시도 · 링크 중지 · 이력 조회 3개, 모두 7개는 C가 구현함) ③ 시나리오 점검 · 테스트 보충 · 정리 |
| 하는 사람 | 팀장 혼자, Claude 데스크톱 앱의 **Code 탭(Claude Code, Local)** 으로(7.1). 브랜치를 나누지 않고 `main`에 묶음 단위로 커밋 |
| 묶는 방법 | 담당별이 아니라 **유스케이스 흐름 순서로 묶음 10개.** 한 묶음에서 서버와 화면을 함께 끝내고 바로 화면에서 확인 |
| 중간 목표 | **목표 1**(묶음 4까지): 정상 흐름(S1)이 화면에서 끝까지. **목표 2**(묶음 7까지): 유스케이스 10개가 전부 화면에서 |
| 일정 | 11/30 밤 시작 → 12/1 목표 1 → 12/2 목표 2 → 12/3 점검 · 정리, **18시 기능 동결** → 12/4 제출 |
| 기록 | `docs/phase2/진행기록.md`(묶음별 상태), 설계와 달라진 점은 그때그때 `docs/design-changes.md` |

| 묶음 | 내용 | 유스케이스 · 시나리오 | 예정 |
| --- | --- | --- | --- |
| 0 | 기반 커밋 올리기(C의 PR #6 · #7과 합치기) | — | 11/30 밤 |
| 1 | 작업 등록 → 검토 요청 | UC01 · UC02 · UC03 / S1 앞부분, S11 | 11/30 밤 |
| 2 | 이해 확인, 검토 요청 취소 | UC03 / S5 | 12/1 |
| 3 | 검토: 시작 · 통과 · 수정 요청 | UC04 / S6 | 12/1 |
| 4 | 최종 승인, 증명서, 공유 링크 확인(C가 구현) → **목표 1** | UC06 · UC07 · UC08 / S1, S8, S9, S10 | 12/1 |
| 5 | 수정본 재제출과 재검토 | UC05 / S2, S3 | 12/2 |
| 6 | 반려, 승인 철회 확인(C가 구현) | UC06 · UC10 / S4, S7 | 12/2 |
| 7 | 이력 확인(C가 구현), 알림, 팝업 → **목표 2** | UC09 / S12 | 12/2 |
| 8 | 시나리오 점검 도구, 시연 데이터, 실행 파일 | S1 ~ S13 전체 | 12/3 |
| 9 | 테스트 보충, PostgreSQL 확인 | — | 12/3 |
| 10 | 정리와 마감 준비 | — | 12/3 ~ 12/4 |

---

## 1. 지금까지 진행된 사항

### 1.1 걸어온 길

| 날짜 | 한 일 |
| --- | --- |
| ~ 11/23 | 모델링 · 설계 산출물 완성(`팀원공유용_v3`): 유스케이스 10개, 클래스 · 순서 · 상태 · 활동 · 패키지 · 컴포넌트 다이어그램, 디자인 패턴 4종, HCI(확장 프로그램 1.1.0 로컬 시연판), DB 설계 |
| 11/25 | 최종 개발 가이드라인 초안. 기술 스택 결정(Java 21 · Spring Boot 4.1.3 · JDBC · PostgreSQL, 확장 프로그램은 순수 JS MV3) |
| 11/28 | 개발 폴더 `have-project`를 레포에 올림: 서버 뼈대, 고정 인터페이스와 값 객체, 코드 값 enum 18개, 스키마 SQL 6개, `docs/api.md`, 화면별로 나눈 확장 프로그램, `AGENTS.md`. 열린 항목 18개를 모두 결정(검토자 · 최종 승인자는 작업마다 한 명 등). 가이드라인을 "1단계(연락 없이 각자) → 통합 → 2단계"로 바꿈 |
| 11/28 ~ 11/30 | **1단계.** 네 명이 연락 없이 자기 브랜치에서 작업. 모두 마감(11/30 18시) 전에 끝내고 푸시 |
| 11/30 15시 | **통합.** D → B → A → C 순서로 `main`에 합침. git 충돌 없음. 테스트 파일 7개만 손봄. 태그 `phase1-integrated` |
| 11/30 15 ~ 16시 | **C가 2단계 일부를 올림**(PR #6, 16:05 병합. 1.8). 같은 시간에 팀장은 **2단계 기반 작업.** 2단계에 필요한 서버 계약 추가, 확장 프로그램을 서버 방식으로 전환(읽기), 문서 정리(1.7) |
| 11/30 16시 | **계획 변경.** 2단계를 네 명이 나누지 않고 팀장 혼자 끝내기로 함(2절). 작업 도구는 채팅에서 Claude 데스크톱 앱의 Code 탭으로 옮기고, 레포를 한글 없는 경로에 새로 받기로 함(7.1) |
| 11/30 17시 | **기반 작업과 C의 PR #6 · #7을 합침**(묶음 0, 1.8) |

### 1.2 1단계에 만든 것

| 담당 | 브랜치(마지막 푸시) | 만든 것 | 규모 |
| --- | --- | --- | --- |
| A | `phase1/a` (11/30 11:26) | 02 Work 전부: 엔티티 10개 · 저장 대응 · `WorkRepository` · `RevisionRepository`, `StorageFileStore`, `IWorkVersion` 구현(`getReviewTarget` · `setWorkStatus` · `createRevision`), 상태 전이표를 가진 `WorkStatusSubject`, 작업 생성 · 버전 등록 · 기여 기록 · 근거자료 · 작업 목록 · 상세 · 파일 내려받기 | main 60개 파일, 테스트 77개 |
| B | `phase1/b` (11/29 03:02) | 01 Auth: `AuthorizationPolicy`(로그인 · 권한 · 구성원), 시드 계정 5명. 03 Review: 엔티티 11개 · `ReviewRepository`, 위험 분석과 전략 패턴(`GatePolicy` · 등급별 Gate 3종), 검토 요청 · 과제 조회 · 답변 제출 · 내게 온 요청 · 검토 시작 · 검토 통과, `IReviewResult`. 2단계 항목인 해시 불일치 중지(B16)까지 | main 53개 파일, 테스트 74개 |
| C | `phase1/c` (11/29 23:04) | 04 Approval: 승인 건 조회(조건 5개) · 멱등 승인. 05 Certificate: 정규화 JSON 스냅샷, Ed25519 서명 · 키 관리, 발급 옵서버와 서명 작업자, 증명서 조회, 공유 링크. 06 Verification: 공개 검증(세 판정 분리) | main 35개 파일, 테스트 4개 |
| D | `phase1/d` (11/30 13:37) | 08 Persistence: `JdbcPersistence` · 연결 풀(싱글턴), 초기화 계정과 앱 계정 분리(감사 이력은 추가만 가능). 07 Audit: 해시 사슬 이력 기록 · 이력 옵서버 · 알림 옵서버 · 알림 조회와 읽음 처리. 로그인 토큰(HMAC, 12시간)과 요청 인증. 확장 프로그램 `HaveApi` · 로그인 화면. 공개 검증 웹 페이지 | main 26개 파일, 테스트 70개 + JS 25개 |

- 서버 진입점은 28개가 구현돼 있습니다. `docs/api.md`에서 "2단계"로 표시한 12개(4.7, 5.4, 5.6, 5.10, 5.12, 6.3, 6.4, 7.2, 7.4, 9.1 ~ 9.3)가 남았습니다.
- 디자인 패턴 4종은 모두 코드에 들어 있습니다: 싱글턴(`DatabaseConnectionPool`), 브리지(`Repository` ↔ `IPersistence`의 stub · jdbc), 옵서버(`WorkStatusSubject` → 이력 · 알림 · 증명서 발급), 전략(`GatePolicy`). 옵서버의 네 번째 구독자 `ReReviewObserver`만 2단계에 들어옵니다(B14).

### 1.3 11/30 통합 결과

| 단계 | 합친 뒤 테스트 | 실패 | 손본 곳 |
| --- | --- | --- | --- |
| D | 87개 | 없음 | — |
| B | 161개 | 없음 | — |
| A | 238개 | 15개 | A의 진입점 테스트 4개와 `WorkFlowTest`에 `TokenService` 대역 추가, B의 `ReviewApiFlowTest` 대역 형식 한 줄 |
| C | 242개 | 6개 | D의 `AuthControllerTest`에서 C의 진짜 주소와 겹치는 시험용 주소 제거 |

- 실패는 모두 **테스트 코드끼리 부딪친 것**이었고 기능 코드의 결함은 없었습니다. 각자 브랜치에는 서로의 진짜 구현이 없어서 미리 알 수 없던 문제입니다. 2단계에는 같은 일이 생기지 않게 규칙을 하나 둡니다(4절 결정 10).
- 합친 서버를 띄워 김하늘 · 김지은 · 박서연 계정으로 **로그인 → 작업 생성 → 버전 등록 → 기여 · 근거 → 위험 분석 → 검토 요청 → 답변 제출 → 검토 시작 · 통과 → 최종 승인(같은 키로 두 번) → 증명서 발급 완료 → 공유 링크 → 로그인 없이 공개 검증**까지 REST 30개 호출이 모두 통과했습니다(stub 프로필, 팀장 PC).
- 공개 검증은 원본 해시에 "파일 일치", 다른 해시에 "파일 불일치"를 따로 판정했고, 공개 검증 페이지(`/verify/index.html#<토큰>`)에 승인 유효 · 최신 버전 · 서명 통과 · 파일 미확인이 따로 표시됐습니다.
- 알림은 역할대로 갔습니다. 작성자: 검토 통과 · 승인 · 증명서 발급. 검토자: 검토 요청 · 답변 제출 · 승인. 최종 승인자: 검토 통과.
- PostgreSQL(jdbc 프로필)로도 같은 흐름을 돌렸습니다. 테스트 242개가 건너뜀 없이 통과했고, 감사 이력 13건의 해시 사슬이 처음부터 끝까지 이어졌습니다. B의 시드 SQL은 D의 설정이 자동으로 읽습니다.

### 1.4 지금 되는 것과 아직 안 되는 것

| 범위 | 서버 | 확장 프로그램 화면 | 남은 일 |
| --- | --- | --- | --- |
| 로그인 | 됨 | 됨. 로그인해야 열림 | — |
| UC01 · UC02 작업 등록, 결과물 · 기여 · 근거 | 됨 | 서버 데이터로 그려짐. 등록 버튼은 연결 전 | 묶음 1 |
| UC03 위험 분석 · 검토 요청 · 이해 확인 답변 | 됨. 취소 · 답변 임시 저장은 없음 | 그려짐. 버튼 연결 전 | 묶음 1 · 2 |
| UC04 검토 시작 · 통과 · 해시 불일치 중지 | 됨. 수정 요청 · 검토 임시 저장은 없음 | 그려짐. 버튼 연결 전 | 묶음 3 |
| UC05 수정본 재제출 | 없음 | 연결 전 | 묶음 5 |
| UC06 최종 승인 · 반려 | 됨(반려는 C) | 됨(C의 화면) | 묶음 4 · 6에서 확인 |
| UC07 증명서 조회 · 공유 링크 | 됨(발급 재시도 · 공유 중지 · 만료 · QR은 C) | 됨(C의 화면) | 묶음 4에서 확인 |
| UC08 공개 검증 | 됨 | 서버가 내려 주는 공개 페이지 됨 | — |
| UC09 이력 · 알림 | 됨(이력 조회 · 해시 사슬 확인은 C) | 이력은 됨(C의 화면). 알림은 그려지지만 읽음 처리 연결 전 | 묶음 7 |
| UC10 승인 철회 | 됨(C) | 됨(C의 화면) | 묶음 6에서 확인 |

정리하면 **서버의 정상 흐름과 화면의 읽기, 승인 이후(최종 승인 · 반려 · 철회 · 증명서 · 이력)는 끝났고**, 남은 것은 ① 등록 · 이해 확인 · 검토 · 재제출 화면의 쓰기 연결 ② 수정 요청 · 재제출 · 취소 · 임시 저장 서버 ③ 점검 · 정리입니다.

### 1.5 1단계 메모에서 넘어온 일

| 넘어온 일 | 적은 사람 | 처리 |
| --- | --- | --- |
| 수정 회차(REVISION)가 어느 버전 것인지 찾을 방법이 없음. `revisionRound`가 항상 `null` | A | 기반 작업에서 `revision.version_id` 열 추가(결정 1). 묶음 5에서 채움 |
| 재제출 때 보완 항목 목록을 02가 읽을 방법이 없음 | A | 기반 작업에 `IReviewResult.getFeedbackItems` 추가(결정 2) |
| 승인 조건 문구에 검토 점수 · 기준 · 체크리스트 수를 보여 줄 값이 없음 | C | 기반 작업에 `ConfirmedResult` 필드 추가(결정 3). 묶음 3에서 채우고 묶음 4에서 표시 |
| `HaveApi`에 `Idempotency-Key` 헤더와 PDF 내려받기(바이너리 응답) 옵션이 필요 | D | 기반 작업에 추가(결정 8) |
| `/api/works/abc`처럼 형식이 틀린 주소가 500이 됨 | A | 기반 작업에서 400으로 고침 |
| Windows에서 레포 경로에 한글이 있으면 테스트가 전부 실패 | A | `README.md`에 안내 추가. 2단계는 레포를 한글 없는 경로에 새로 받아 진행(7.1) |
| 새 오류 문장(A 19개, B 11개), 설계 변경 기록 후보(A 9건 · B 6건 · C 3건 · D 3건) | 전원 | 기반 작업에서 `docs/api.md` · `docs/design-changes.md`로 옮김 |
| 내게 온 검토 요청 목록이 요청마다 파일 해시를 다시 계산함 | B | 시연 규모에서는 문제없어 그대로 둠 |
| C의 테스트가 흐름 테스트 4개뿐임(서비스별 예외 · 진입점 테스트 없음) | 통합 확인 | 묶음 9에서 보충 |

### 1.6 1단계에서 배운 것

- **계약을 코드로 고정해 두면 따로 만든 것도 맞물립니다.** 인터페이스 · 값 객체 · `docs/api.md`를 미리 고정한 덕에 git 충돌이 없었고, 합친 서버가 한 번에 끝까지 돌았습니다. 혼자 할 때도 `docs/api.md`를 기준으로 서버와 화면을 맞춥니다.
- **서버 전체를 띄우는 테스트에서 다른 서브시스템의 빈을 대역으로 바꾸면 나중에 부딪칩니다.** 통합 때 실패한 21개가 전부 이것이었습니다. 이제는 `DemoFlow`로 진짜 흐름을 만듭니다(결정 10).
- **Windows의 한글 경로는 Gradle 테스트를 전부 실패시킵니다.** 1단계에는 `subst`로 영문 드라이브를 만들어 피했고, 2단계는 레포를 한글 없는 경로에 두고 진행합니다(7.1).
- **기록이 다음 작업을 빠르게 합니다.** 1단계의 `docs/phase1/*.md` 덕에 통합 때 맞물림을 따로 확인하지 않았습니다. 2단계에는 `docs/phase2/진행기록.md` 하나에 적습니다.

### 1.7 2단계 기반 작업 (11/30 15 ~ 16시)

남은 일의 출발점입니다. PC 레포의 `have-project`에 들어가 있고, 묶음 0에서 커밋합니다. 설계와 달라진 점은 `docs/design-changes.md` 1.4에 적었습니다.

**서버**

| 넣은 것 | 내용 | 쓰는 곳 |
| --- | --- | --- |
| `revision.version_id` 열 | 수정 회차가 걸린 버전. `createRevision(versionId, …)`이 받은 값을 저장함. `RevisionRepository.getByVersion(versionId)` | 묶음 5 |
| `IReviewResult.getFeedbackItems(reviewId)` | 그 검토의 보완 항목 목록(`FeedbackPoint`: 항목 ID · 대상 구간 · 내용). B의 `ReviewService`에 구현까지 넣음 | 묶음 5 |
| ~~`ConfirmedResult`의 수치 필드~~ | 넣었다가 C의 `getSummary()`와 겹쳐 합칠 때 뺌(1.8) | — |
| `ApiExceptionHandler` | 주소의 숫자 자리에 글자가 오면 400 `VALIDATION_ERROR` | — |
| 테스트 도우미 `have.support.DemoFlow`(test) | 시드 계정으로 로그인해 토큰을 얻고, REST로 원하는 상태(`SUBMITTED` ~ `APPROVED`)의 작업을 만듦. 서버 전체를 띄우는 테스트에서 씀. 만든 작업의 ID들은 `DemoWork`(workId · versionId · requestId · caseId · approvalId · certificateId)로 받음. 쓰는 예는 `DemoFlowTest` | 모든 묶음의 서버 전체 테스트 |

**확장 프로그램**

| 넣은 것 | 내용 |
| --- | --- |
| `HaveApi.request` 옵션 | `{ body, form, headers, binary }`. `headers`는 추가 헤더(`Idempotency-Key`), `binary: true`면 `{ blob, fileName }`을 돌려줌 |
| API 모듈 6개(원시 호출) | `HaveWorkApi` · `HaveReviewApi` · `HaveApprovalApi` · `HaveCertificateApi` · `HaveHistoryApi` · `HaveNotificationApi`. `docs/api.md`의 주소마다 함수 하나, 이름은 서버 오퍼레이션과 같음(`HaveReviewApi.cancelRequest(requestId, body)`). 2단계 주소의 함수도 미리 들어 있음. `HaveAuthApi.getUsers(keyword)` 추가 |
| 서버 상태 만들기 `HaveServerState` | 로그인한 사용자의 작업을 서버에서 불러와 **1.1.0과 같은 모양의 `state`**로 만듦. 1단계 서버가 주는 데이터 전부(작업 · 버전 · AI 신고 · 기여 · 근거 · 위험 분석 · 검토 요청 · 과제와 답변 · 검토 · 승인 건과 조건 · 승인 · 증명서 · 알림) |
| 화면 틀(`app.js` · `role.js` · `login.js`) | 로그인 필수(로컬 시연 모드 없음). 현재 사용자는 로그인한 사용자. "역할 시연" 선택 상자 제거: "검토할 작업 · 승인할 작업"은 로그인한 사용자의 것만. `reload()`와 `runCommand()` 제공(5.2). 화면을 옮길 때마다 서버에서 다시 불러오고, 오른쪽 위에 새로 고침 버튼이 있음. 서버에 연결하지 않은 버튼을 누르면 "아직 서버에 연결되지 않았어요"를 보여 줌(`persist()`가 그렇게 바뀌어 있음). "내 작업"은 내가 작성자인 작업만(`getMyState()`) |
| 테스트 | `tests/api-options.test.js`(옵션 4개), `tests/server-state.test.js`(서버에서 기록한 응답 `tests/fixtures/server-state.json`으로 `state`를 만들어 보는 9개) |
| 스타일 파일 | `styles/phase2.css`(빈 파일, `app.html`에 연결돼 있음). 2단계에 더하는 스타일은 여기에 |
| `tools/demo-seed.mjs` | 서버에 시연 작업 6건을 상태별로 만들고 화면 주소를 출력함(`SUBMITTED` ~ `APPROVED`). `node tools/demo-seed.mjs` |

기반 커밋 상태에서 로그인하면 **모든 화면이 서버 데이터로 그려집니다**(세 계정으로 화면 35곳을 열어 확인). 다만 버튼(등록 · 답변 제출 · 검토 · 승인 등)은 아직 서버에 연결돼 있지 않습니다. 그 연결이 6절의 묶음 1 ~ 7입니다. **화면 파일에서 `persist(`를 부르는 곳(지금 14곳)이 모두 `runCommand`로 바뀌면 연결이 끝난 것입니다.**

기반 커밋에 남겨 둔 것:

- 알림 화면의 "시연 계정" 선택 상자와 팝업(`popup.js`)은 1.1.0의 로컬 방식 그대로입니다 → 묶음 7.
- 서버가 주지 않아 비어 있는 값: 파일 크기(화면에 "—"), 검토 시작 · 결정 시각(`review.startedAt` · `decidedAt`), 공유 링크를 만든 시각. 묶음 10의 선택 항목입니다(응답에 필드를 더하고 `docs/api.md`를 함께 고침).
- 버전이 아직 없는 작업(작업만 만들고 파일을 올리지 않음)은 `state.pendingWorks`에 따로 담깁니다. 묶음 1에서 "등록을 이어서 하기"로 보여 줍니다.

**문서**

- `docs/api.md`: 1단계에 새로 생긴 오류 문장, 4.2 · 4.3의 보충 규칙, 2단계 결정에 따른 2.2 · 4.7의 보충
- `docs/design-changes.md`: 1단계 메모의 설계 변경 기록 후보 21건(1.3), 기반 작업의 변경(1.4)
- `AGENTS.md`: "2단계 규칙" 절. `README.md`: 지금 상태, Windows 한글 경로 안내
- `have-chrome-extension/읽어주세요.md`: 서버 연동 방식, `state`의 모양(필드 표), 버튼 연결 예시
- `docs/phase2/진행기록.md`: 묶음별 진행 기록

확인한 것: 서버 테스트 246개(PostgreSQL 포함, 건너뜀 없음), 화면 쪽 테스트 45개, 세 계정으로 화면 35곳 그리기, 서버 명령의 성공 · 409 · 404 처리, 로그아웃 후 계정 전환. **실제 Chrome에 확장 프로그램으로 설치해 눌러 본 것은 아닙니다**(화면 파일을 브라우저에서 직접 여는 방식으로 확인). 묶음 0에서 한 번 열어 봅니다.

### 1.8 C의 PR #6 · #7과 합치기 (11/30)

C가 계획 변경(16시) 전에 2단계 작업을 `phase2/c` 브랜치로 올렸고, 16:05에 PR #6으로 `main`에 병합됐습니다. 기반 작업을 올리려다 이것을 발견해 묶음 0에서 함께 합쳤습니다.

| C가 올린 것 | 내용 |
| --- | --- |
| 서버 | 반려(6.3) · 승인 철회(6.4) · 발급 재시도(7.2) · 공유 링크 중지(7.4) · 이력 조회 · 최신 상태 · 해시 사슬 확인(9.1 ~ 9.3, `HistoryController` · `HistoryService`), 공유 링크 QR(`com.google.zxing:core`), `IAuthorization.getUser`, `ConfirmedResult.getSummary`(승인 조건에 점수 · 체크리스트 요약) |
| 화면 | `screens/c-remote.js`: 로그인하면 최종 승인 · 증명서 · 이력 화면(`#approval-queue` · `#certificates` · `#work-history` · `#work/N/approval|certificate|history`)을 서버 응답으로 직접 그림. 승인 · 반려 · 철회 · 발급 재시도 · 공유 링크 만들기(QR) · 중지 · 이력 필터 · 사슬 확인 · PDF 받기 |
| 테스트 | `ApprovalFlowTest` 보강, `HistoryServiceTest`, `QRCodeTest`, `tests/c-api.test.js` |

합치면서 정한 것:

- `ConfirmedResult`는 C의 요약 문자열(`getSummary`)을 씁니다. 기반 작업의 수치 필드 5개는 뺐습니다(결정 3).
- API 모듈(`approval-api.js` · `certificate-api.js` · `history-api.js`)은 기반 작업의 구조(서버 상태 로더 포함)에 **C의 함수 모양**을 그대로 맞췄습니다. 예: `HaveApprovalApi.approve(caseId, expectedRevision, idempotencyKey)`. `HaveApi.request`는 두 쪽 옵션(`headers` · `binary`, `idempotencyKey` · `responseType`)을 모두 받습니다.
- 최종 승인 · 증명서 · 이력 화면은 **C의 화면을 그대로 씁니다**(결정 17). 그 주소에서는 1.1.0의 승인 · 증명서 · 이력 화면이 쓰이지 않습니다.
- 그 뒤 17:02에 C가 **PR #7**(증명서 번호로 공개 검증, `phase2/c-serial-lookup`)을 `main`에 병합해 이것도 함께 합쳤습니다. 공개 검증 요청에 `serial`을 받고(`docs/api.md` 8.1, C가 고침), `certificate.serial` 열과 인덱스를 더합니다(`04_approval.sql`의 `ALTER TABLE … IF NOT EXISTS`). 번호 검증은 사용 중인 공유 링크가 있을 때만 됩니다. 그래서 결정 16을 바꿨습니다.

---

## 2. 계획이 바뀌며 달라진 것

| 무엇 | 이전 계획(네 명, 연락 없이 이틀) | 지금(혼자) |
| --- | --- | --- |
| 일을 나누는 기준 | 담당 A ~ D의 항목 목록 | 유스케이스 흐름 순서의 묶음 10개(6절). 한 묶음 = 서버 + 화면 + 테스트 + 화면 확인 |
| 브랜치 | `phase2/a` ~ `phase2/d`, 12/2 밤에 통합 | `main` 하나. 묶음이 끝날 때마다 커밋 · 푸시. 통합 단계가 없음 |
| 파일 소유 · "아무도 고치지 않는 파일" | 있음 | 없음. 필요한 파일을 고침(`role.js` · `review-ui.js` · `app.js` · `model.js` 포함) |
| 계약(`docs/api.md` · 인터페이스) | 이틀 동안 고정, 바꾸려면 메모 | 기준인 것은 같음. 바꿔야 하면 **코드와 문서를 같은 커밋에서** 함께 고침 |
| 메모 | `docs/phase2/<담당>.md` 네 개 | `docs/phase2/진행기록.md` 하나. 설계 변경은 `docs/design-changes.md`에 바로 |
| 확인 시점 | 다른 사람의 서버 항목이 필요한 화면은 통합 뒤에 | 묶음마다 서버와 화면을 함께 만들어 바로 확인 |
| 줄이는 순서 | 담당별로 판단 | 한 사람이 전체를 보고 결정 11의 순서로 |
| 팀원에게 알릴 것 | 시작 알림 | 없음. 원하면 12/3에 화면 점검(`docs/scenario-checklist.md`)을 부탁할 수 있음 |

코드 주석과 설계 문서의 "담당 A ~ D", 항목 번호(A14 · B13 …)는 **서브시스템과 일의 이름표**로 그대로 씁니다(1단계 문서 4절의 표와 찾아보기 쉽게). 누가 하는지를 뜻하지 않습니다.

---

## 3. 2단계의 목표

12/4 제출 때 다음이 되어 있어야 합니다.

1. 유스케이스 UC01 ~ UC10이 **확장 프로그램 화면에서** 서버와 함께 동작한다(정상 흐름과 대표 예외).
2. `docs/api.md`의 주소가 모두 구현돼 있고 문서와 같다.
3. 통합 시나리오 S1 ~ S13(1단계 문서 9절)을 점검 스크립트와 화면에서 확인했다.
4. `gradlew test` 전체와 `node --test`가 통과한다. PostgreSQL(jdbc 프로필)에서도 같은 흐름이 돈다.
5. 설계와 달라진 점이 `docs/design-changes.md`에 모두 있다.

---

## 4. 고정한 결정

| 번호 | 정할 것 | 결정 | 이유 |
| --- | --- | --- | --- |
| 1 | 수정 회차가 어느 버전 것인지 찾는 방법 | `revision` 테이블에 `version_id`(UNIQUE, `work_version` 참조)를 더함(기반 작업) | 02가 03 · 04의 테이블을 읽지 않고 찾을 수 있음. 한 버전은 수정 요청을 한 번만 받으므로 UNIQUE |
| 2 | 재제출이 보완 항목 목록을 얻는 방법 | `IReviewResult.getFeedbackItems(reviewId)`(03 → 02 제공, 기반 작업) | 보완 항목은 03의 데이터. 화면은 `GET /api/versions/{versionId}/review-request`(5.3)의 `review.feedback.items`로 받음 |
| 3 | 승인 조건 문구의 수치 | `ConfirmedResult.getSummary()`(예: "4/4점 (기준 3점) · 치명 오류 없음 · 체크리스트 4/4")를 승인 조건 문구에 붙임. C가 구현(1.8) | `docs/api.md` 2.5의 예시와 같게. 기반 작업의 수치 필드안은 C의 구현으로 갈음 |
| 4 | `StatusChange.isResubmission()`의 뜻 | 재제출로 생긴 버전에서는 **모든 전이에서 참** | 알림 옵서버가 "근거를 바꾼 재제출의 답변 제출"을 `RESUBMITTED`로 알릴 때 이 값을 봄 |
| 5 | `RESUBMIT` 이력의 사유 | `v{직전 번호} 피드백 {N}건 답변 · {변경 요약}`. 근거가 바뀌었으면 뒤에 ` · 근거 변경 → 이해 확인 다시`. 반려로 열린 회차는 `v{직전 번호} 반려 사유 답변 · {변경 요약}` | 이력 탭의 문구가 1.1.0과 같아짐 |
| 6 | 재제출된 버전의 검토 요청을 누가 만드나 | 03의 `ReReviewObserver`. 02는 새 버전과 상태 변경만 함. 옵서버 사이의 실행 순서에 기대지 않음 | 설계서(옵서버 패턴)와 같음 |
| 7 | 화면 연동 방식 | **서버 상태 어댑터 방식.** 화면을 그리는 코드는 1.1.0 그대로 두고, `state`를 서버 응답으로 다시 만듦. 쓰기는 "API 호출 → 다시 불러오기"(5절) | 화면 코드를 가장 덜 고침. 클라이언트가 다음 상태를 추측하지 않음 |
| 8 | 멱등 키 | 승인 · 반려 · 철회는 화면이 대화 상자를 열 때 `crypto.randomUUID()`로 만들고, 같은 요청을 다시 보낼 때 같은 키를 씀 | 두 번 눌러도 한 번만 처리 |
| 9 | 로컬 시연 모드 | 없음. 로그인해야 화면이 열림 | 서버와 로컬 데이터가 섞이면 확인할 수 없음 |
| 10 | 서버 전체를 띄우는 테스트 | 다른 서브시스템의 빈을 `@MockitoBean`으로 바꾸지 않음. `have.support.DemoFlow`로 진짜 흐름을 만듦. 서비스 단위 테스트와 `@WebMvcTest`의 Mockito는 그대로 | 1단계 통합의 실패 원인 |
| 11 | 시간이 모자라면 줄이는 순서 | ① 선택 항목(비어 있는 값 채우기 · QR · 브라우저 알림) ② 임시 저장(답변 · 검토) ③ 발급 재시도 · 링크 만료 ④ 팝업 · 배지 ⑤ 시연 데이터 확장 ⑥ 테스트 보충의 진입점 테스트. **재제출 · 수정 요청 · 반려 · 철회 · 취소 · 이력 조회는 줄이지 않음** | 유스케이스의 본 흐름은 지킴(1단계 문서 4.3) |
| 12 | 브랜치와 커밋 | `main`에 직접. 묶음 하나 = 커밋 하나 이상(메시지는 `묶음 3: …`), 테스트가 통과한 상태로만 커밋하고 바로 푸시 | 혼자라 브랜치를 나눌 이유가 없고, 푸시가 백업이 됨 |
| 13 | 태그 | `phase2-base`(묶음 0), `phase2-m1`(목표 1), `phase2-m2`(목표 2), `v1.2.0`(제출) | 문제가 생기면 돌아갈 자리 |
| 14 | 계약을 바꿔야 할 때 | 주소 · 본문 · 오류 문장을 바꾸거나 더하면 그 커밋에서 `docs/api.md`를 함께 고침. 인터페이스 · 스키마 · 설계서에 없는 클래스를 더하면 `docs/design-changes.md`에 한 줄 | 문서와 코드가 어긋나지 않게 |
| 15 | 등록 마법사의 "임시 저장" | 서버에 두지 않고 브라우저(`chrome.storage.local`, 사용자별)에 둠. 파일은 저장하지 않고 다시 고르게 함 | 서버에 초안 주소가 없고(계약 밖), 유스케이스를 늘리지 않음 |
| 16 | 공개 검증의 증명서 번호 조회 | ~~만들지 않음~~ → **C가 PR #7로 구현해 그대로 씀**(11/30 17:02). 토큰 또는 증명서 번호 중 하나로 검증, 번호는 사용 중인 공유 링크가 있을 때만 | UC08 명세에 증명서 번호가 나옴. 이미 `main`에 들어와 테스트까지 있음 |
| 17 | 최종 승인 · 증명서 · 이력 화면 | **C의 화면(`screens/c-remote.js`)을 씀.** 다듬을 것이 있으면 이 파일을 고침. 1.1.0의 해당 화면(`approval.js` · `certificate.js` · `history.js`의 그리기, `role.js`의 승인 결정)은 묶음 10에서 쓰지 않는 코드로 정리 | 이미 서버에 연결돼 동작함. 1.1.0 화면으로 다시 연결하는 것은 같은 일을 두 번 하는 것 |

---

## 5. 확장 프로그램 연동 방식

### 5.1 구조

```
[서버 REST] ──읽기──▶ HaveServerState.load() ──▶ state (1.1.0 모양) ──▶ show…() 화면 그리기 (1.1.0 코드 그대로)
     ▲                                                                        │
     └────────── Have…Api.명령() ◀── runCommand() ◀── 버튼 · 양식 처리 (묶음마다 연결) ◀┘
```

- **읽기는 기반 커밋에 있습니다.** `reload()`를 부르면 서버에서 `state`를 다시 만들고 화면을 다시 그립니다. `showWorkList()` · `showChallenge()` 같은 그리기 함수는 1.1.0처럼 `state`를 읽습니다.
- **쓰기를 묶음마다 연결합니다.** 1.1.0의 버튼 처리는 `persist(M.어떤규칙(state, …))`로 브라우저 안에서 새 상태를 계산했습니다. 이것을 "API 호출 → `reload()`"로 바꿉니다. 클라이언트가 다음 상태를 추측하지 않습니다.
- **2단계 서버 항목이 새로 주는 데이터의 읽기**는 그 묶음에서 해당 API 모듈의 로더에 더합니다(5.3의 "더할 것").

### 5.2 버튼 하나를 서버에 연결하는 법

`runCommand(run, { message, form })`는 `run()`(API 호출)을 실행하고, 성공하면 `reload()` 뒤에 `message`를 토스트로 보여 주고 `run()`의 결과(없으면 `true`)를 돌려줍니다. 실패하면 서버의 오류 문장을 `form`(있으면 그 양식 안의 `.review-error` · `.form-error` 자리, 없으면 토스트)에 보여 주고 `false`를 돌려줍니다. 그때의 오류는 `commandError`(`status` · `code` · `message` · `fields`)에 남습니다. 처리 중에 다시 부르면 아무것도 하지 않고 `false`를 돌려줍니다.

```js
// 1.1.0 — 브라우저에서 새 상태를 계산
addAction('cancel-request', async (button, work) => {
  const reason = await promptDialog('검토 요청을 취소할까요?', '…', '취소 사유', '요청 취소');
  if (reason === null) return;
  if (await persist(M.cancelRequest(state, work.id, reason))) { await go(getWorkRoute(work)); showToast('검토 요청을 취소했어요.'); }
});

// 2단계 — 서버에 명령을 보내고 다시 불러옴
addAction('cancel-request', async (button, work) => {
  const reason = await promptDialog('검토 요청을 취소할까요?', '…', '취소 사유', '요청 취소');
  if (reason === null) return;
  const request = M.getLatestVersion(work).request;
  if (await runCommand(() => HaveReviewApi.cancelRequest(request.requestId, { reason }), { message: '검토 요청을 취소했어요.' })) await go(getWorkRoute(work));
});
```

- 입력 검사는 화면이 먼저 하고(1.1.0의 `get…Errors` 그대로), 서버가 같은 규칙으로 다시 합니다. 서버가 400을 주면 `HaveApiError.fields`의 문장을 그 칸에 보여 줍니다.
- 409(상태가 그사이 바뀜)와 404는 `reload()`로 최신 상태를 다시 그린 뒤 문장을 토스트로 보여 줍니다. `runCommand`가 해 줍니다.
- **검토 · 승인 화면의 결정**(`review.js` · `approval.js`의 `addRoleDecision`)은 1.1.0에서 `{ next, message }`를 돌려줬습니다. 이제 **`{ run, message, done }`**을 돌려주면 `role.js`가 `runCommand(run, { message, form })`로 실행합니다. `run`은 API를 부르는 함수, `done`(선택)은 성공해서 다시 불러온 뒤에 부를 함수입니다(예: 승인 뒤 증명서 발급 상태를 다시 조회하기 시작). `{ next }`를 돌려주면 "아직 서버에 연결되지 않았어요"가 나옵니다.

  ```js
  addRoleDecision('review', async (form, decision, work) => {
    setReviewFromPage();                                  // 입력 읽기 · 검사 · 확인 창은 1.1.0 그대로
    const v = M.getLatestVersion(work);
    if (!(await confirmDialog(…))) return;
    const body = getReviewBody(reviewDraft, v);           // docs/api.md 5.11 · 5.12의 본문으로 바꾸는 함수(review.js에 만듦)
    return decision === 'PASS'
      ? { run: () => HaveReviewApi.submitReview(v.request.requestId, body), message: '검토 통과 기록을 저장했어요.' }
      : { run: () => HaveReviewApi.requestRevision(v.request.requestId, body), message: '수정 요청 기록을 저장했어요.' };
  });
  ```
- `state`를 직접 고치지 않습니다(다음 `reload()`에서 사라집니다). 입력 중인 값(초안)은 1.1.0처럼 화면 파일의 변수(`reviewDraft` · `answerDraft` 등)에 둡니다.
- `model.js` · `review-model.js`의 규칙 함수(`M.cancelRequest` 등)는 **지우지 않습니다.** 부르지 않게만 바꿉니다. 정리는 묶음 10에서 한 번에 합니다.

### 5.3 `state`의 모양과 슬라이스

`state.works[]`의 작업 객체는 1.1.0과 같은 모양이고, 서브시스템별로 채우는 부분(슬라이스)이 나뉩니다. 로더는 슬라이스마다 API 모듈 파일에 있습니다. 필드 전체는 `have-chrome-extension/읽어주세요.md`에 있습니다.

| 슬라이스 | 1.1.0의 자리 | 서버에서 오는 곳 | 로더가 있는 파일 | 더할 것 |
| --- | --- | --- | --- | --- |
| 작업 · 버전 | `work.id · title · owner · myRoles`, `version.n · status · file · disclosure · contributions · evidence · revision` | `GET /api/works`, `GET /api/works/{id}` | `work-api.js` | `version.revisionRound`(묶음 5) |
| 검토 | `version.risk · request(challenges 포함) · review` | `GET /api/versions/{id}/review-request`, `…/challenges` | `review-api.js` | 취소된 요청 · 임시 저장한 답변(묶음 2), 임시 저장한 평가(묶음 3), 과제의 `reference`(묶음 5) |
| 승인 · 증명서 | `version.approvalCase(conditions 포함) · approval · certificate` | `GET /api/versions/{id}/approval-case`, `GET /api/certificates?approvalId=` | `approval-api.js` · `certificate-api.js` | 공유 링크 상태(묶음 4), `version.revocation`(묶음 6) |
| 이력 | `work.events` | `GET /api/works/{id}/history` | `history-api.js` | 전부(묶음 7). 기반 커밋에서는 빈 배열 |
| 알림 | `state.notifications` | `GET /api/notifications` | `notification-api.js` | — |

- **ID는 두 가지를 함께 둡니다.** 1.1.0의 키(`work.id` · `version.id` 등, 문자열)는 화면 주소와 기존 코드가 쓰고, 서버의 키(`workId` · `versionId` · `requestId` · `caseId` · `approvalId` · `certificateId` · `challengeId` · `feedbackItemId` · `evidenceId` · `linkId`, 숫자)는 API를 부를 때 씁니다.
- **사람은 이름과 ID를 함께 둡니다.** 1.1.0처럼 이름(`request.reviewer`)으로 그리고, API에는 ID(`request.reviewerId`)를 보냅니다. 현재 사용자는 `serverUser`(`{ userId, name, email }`)입니다.
- 로더를 고칠 때는 필드를 **더하기만** 하고, 있던 필드의 이름 · 형식은 바꾸지 않습니다(다른 화면이 읽고 있습니다). 고치면 `tests/server-state.test.js`가 통과하는지 봅니다.

### 5.4 화면에서 확인하는 법

1. 서버를 띄웁니다(stub 프로필, DB 없음). 끄면 데이터가 사라지므로 언제든 처음부터 다시 할 수 있습니다.
   ```
   cd have-project\have-server
   gradlew.bat bootRun
   ```
   `Started HaveServerApplication`이 보이면 떠 있는 것입니다. 진행 표시가 80%에 머무는 것은 정상입니다.
2. 다른 창에서 시연 작업을 만듭니다(Node 18 이상).
   ```
   cd have-project
   node tools/demo-seed.mjs
   ```
3. Chrome의 `chrome://extensions`에서 `have-chrome-extension` 폴더를 다시 불러오고 로그인합니다.

| 계정 | 이메일 | 시연 작업에서의 역할 |
| --- | --- | --- |
| 김하늘 | `haneul@have.test` | 작성자 |
| 김지은 | `jieun@have.test` | 검토자 |
| 박서연 | `seoyeon@have.test` | 최종 승인자 |
| 이도현 · 정우진 | `dohyun@have.test` · `woojin@have.test` | 구성원이 아닌 사람(403 확인용) |

비밀번호는 모두 `have-demo-1128`입니다. 세 역할을 한 PC에서 보려면 로그아웃 후 다른 계정으로 로그인하거나 Chrome 프로필을 나눠 씁니다.

- stub 서버는 끄면 데이터가 사라집니다. 화면 확인 중에 상태가 꼬이면 서버를 껐다 켜고 `demo-seed`를 다시 실행하면 됩니다.

---

## 6. 할 일 — 작업 묶음

위에서부터 합니다. 한 묶음은 **서버 항목 → 화면 연결 → 테스트 → 화면 확인 → 커밋**까지입니다. 서버 항목의 요청 · 응답 · 오류 문장은 `docs/api.md`의 해당 절이 기준이고, 화면 연결은 5절의 방식입니다. 괄호 안은 1단계 문서의 항목 번호입니다.

### 묶음 0 — 기반 커밋 올리기 (11/30 밤)

코드는 바탕 화면의 예전 레포 폴더에 다 들어가 있습니다. 거기서 확인하고 올린 뒤, 작업 장소를 옮깁니다.

1. 예전 폴더에서(`subst H:` 드라이브) `gradlew.bat test` → `BUILD SUCCESSFUL`
2. 커밋. 푸시가 거절되면(원격에 C의 PR #6이 있음) `git pull --no-rebase origin main`으로 합치고, 충돌은 1.8대로 정리한 뒤 테스트 → 커밋 → 푸시 · 태그 `phase2-base`
3. 레포를 한글 없는 경로에 새로 받음(`git clone … C:\Users\eman2\HAVE`)
4. Chrome의 확장 프로그램을 새 경로의 `have-chrome-extension`으로 다시 불러옴
5. Code 탭에서 새 경로의 `have-project`로 첫 세션을 열고, 서버 · 시연 데이터를 띄워 Chrome에서 `haneul@have.test`로 로그인. 작업 6건이 보이면 됨

### 묶음 1 — 작업 등록에서 검토 요청까지 (UC01 · UC02 · UC03 앞부분)

| 구분 | 할 일 |
| --- | --- |
| 서버 | 없음(1단계에 끝남) |
| 화면 `register.js` · `registration.js` (A11) | 등록 마법사의 마지막 단계에서 `createWork → uploadVersion → addContribution(여러 번) → addEvidence(여러 번) → assessRisk → requestReview` 순서로 호출. 중간에 실패하면 어디까지 저장됐는지 보여 주고 그 단계부터 다시 시도. 검토자 · 최종 승인자는 `HaveAuthApi.getUsers`로 고르고, v2부터는 작업의 `reviewer` · `approver`로 고정해 보여 줌. 임시 저장은 결정 15 |
| 화면 `works.js` (A12) | PDF 열기 · 내려받기(`HaveWorkApi.getVersionFile`, 바이너리). "새 버전 등록"은 최신 버전이 `APPROVED`일 때만. 버전이 아직 없는 작업(`state.pendingWorks`)은 "등록을 이어서 하기"로 표시 |
| 테스트 | `tests/work-api.test.js`(등록 순서, 중간 실패 뒤 이어 하기). `tools/scenario-check.mjs`를 만들고 S1의 등록 부분과 S11(PDF 아님 · 20 MB 초과 400, 같은 파일 409)을 넣음 |
| 화면 확인 | 김하늘로 새 작업을 등록 → 목록에 "이해 확인 대기"로 보임. PDF가 아닌 파일 · 같은 파일을 올리면 오류 문장. 등록한 PDF가 열림 |

### 묶음 2 — 이해 확인과 검토 요청 취소 (UC03)

| 구분 | 할 일 |
| --- | --- |
| 서버 (B15) | 검토 요청 취소(`docs/api.md` 5.4): 검토 시작 전에만, 요청을 `CANCELED`로, `setWorkStatus(workId, SUBMITTED, 사유)`. 답변 임시 저장(5.6) |
| 화면 `challenge.js` (B10) | 답변 임시 저장 · 제출(20자 이상, 확신 정도), 검토 요청 취소 |
| 화면 `register.js`의 "검토 다시 요청" | 취소한 작업에서 위험 분석과 검토 요청을 다시(v1은 검토자 · 최종 승인자를 바꿀 수 있음) |
| 로더 | 취소된 요청(`version.canceledRequests`), 임시 저장한 답변 |
| 테스트 | 취소 · 임시 저장의 서비스 · 진입점 테스트, 서버 전체 테스트는 `DemoFlow`로. `scenario-check`에 S5 |
| 화면 확인 | 답변을 임시 저장하고 새로 고쳐도 남아 있음 → 제출하면 "검토 대기". 다른 작업에서 요청 취소 → "제출 완료"로 돌아가고 다시 요청할 수 있음. 검토가 시작된 작업은 취소가 거절됨(409 문장) |

### 묶음 3 — 검토 (UC04)

| 구분 | 할 일 |
| --- | --- |
| 서버 (B13) | 수정 요청(5.12): 보완 항목 1개 이상과 기한 → Feedback `REVISION_REQUIRED` · FeedbackItem 저장 → `IWorkVersion.createRevision(versionId, reviewId, null, dueDate)` → `setWorkStatus(workId, REVISION_REQUIRED, 사유)`. 평가 · 체크리스트는 채운 만큼만 저장 |
| 서버 (B15) | 검토 임시 저장(5.10). (B17 승인 조건 요약은 C가 `getSummary`로 끝냄) |
| 화면 `review.js` · `review-ui.js` (B11) | 검토 시작(응답의 `halted`가 참이면 위 · 변조 경고), 임시 저장, 통과(400이면 `fields`의 사유를 모두 표시), 수정 요청(보완 항목 · 기한). 결정 버튼은 `{ run, message }` 방식(5.2) |
| 로더 | 임시 저장한 평가 · 체크 |
| 테스트 | 수정 요청 · 임시 저장의 서비스 · 진입점 테스트. `ReviewApiFlowTest`를 `DemoFlow`로 바꿔 대역 없이. `scenario-check`에 S6(저장된 파일을 바꾼 뒤 검토 시작 → `HALTED`)과 S10의 자기 검토 차단 |
| 화면 확인 | 김지은으로 검토 시작 → 점수 · 체크리스트를 채워 통과 → "승인 대기". 다른 작업에서 수정 요청 → 김하늘에게 "수정 필요"와 알림. 통과 조건이 모자라면 사유가 모두 보임 |

### 묶음 4 — 최종 승인, 증명서, 공유 링크 확인 (UC06 정상 · UC07 · UC08) → 목표 1

서버와 화면은 C가 만들었습니다(1.8). 이 묶음은 **확인하고 빈 곳을 메우는 일**입니다.

| 구분 | 할 일 |
| --- | --- |
| 서버 확인 (C16) | 발급 재시도 · 공유 링크 중지 · 만료가 `docs/api.md` 7.2 · 7.4대로인지(만료 · 중지된 링크는 공개 검증에서 구분 없이 404). 빠진 진입점 테스트를 더함 |
| 화면 확인 (C11 · C12, `c-remote.js`) | 승인(멱등 키 · `expectedRevision`, 발급 완료까지 자동 새로 고침), 공유 링크 만들기(7일 · 30일 · 만료 없음, 주소와 QR은 만든 직후 한 번만), 중지, 발급 재시도. 1.1.0 화면과 어긋나 보이는 곳(제목 줄의 버튼 두 줄 등)은 이 파일에서 다듬음 |
| 화면 정리 | 로컬 공개 검증 화면(`verify.js`, `#verify/`) 제거. 공개 검증은 서버 페이지(`/verify/index.html#<토큰>`) |
| 테스트 | `scenario-check`에 S1 끝까지, S8, S9, S10(자기 승인 차단, 비구성원 403, 같은 멱등 키) |
| 화면 확인 | 박서연으로 승인 → 증명서가 "발급 완료"로 바뀜 → 김하늘로 공유 링크를 만들어 새 탭에서 공개 검증("승인 유효 · 서명 통과") → 링크를 중지하면 그 주소는 "찾을 수 없어요" |

**목표 1 확인**: 새 작업 하나를 등록부터 공개 검증까지 화면만으로 끝냅니다(S1). 되면 태그 `phase2-m1`.

### 묶음 5 — 수정본 재제출과 재검토 (UC05)

| 구분 | 할 일 |
| --- | --- |
| 서버 (A14) | `POST /api/works/{workId}/resubmissions`(4.7). 아래 "재제출 상세" |
| 서버 (B14) | `ReReviewObserver`: `StatusChange.isNewVersion()`이고 `isResubmission()`인 통지에서, 직전 버전(`getPreviousVersionId()`)의 가장 최근 위험 평가 · 검토 요청 · 과제를 새 버전에 복사. 새 상태가 `REVIEW_PENDING`이면 답변도 복사(제출된 상태로), `CHALLENGE_PENDING`이면 답변을 비우고 과제 조회(5.5)의 `reference`에 이전 버전의 답변을 실음. 평가는 복사하지 않음. 검토자 · 최종 승인자는 그대로 |
| 화면 `revise.js` (A15) | 보완 항목(`version.review.feedbackItems`)마다 반영 여부와 답변, 반려면 `approvalCase.rejectionReason`에 대한 답변. 근거를 바꿀 때만 `basis`를 보냄. 응답의 `basisChanged`로 안내 문구를 나눔 |
| 화면 `challenge.js` | 근거를 바꾼 재제출이면 과제마다 "v1 답변 · 참고" 표시 |
| 로더 | `version.revisionRound`, 과제의 `reference` |
| 테스트 | 재제출 서비스 · 진입점 테스트, 옵서버 테스트, 서버 전체 테스트(수정 요청 → 재제출 → 재검토). `WorkFlowTest`를 `DemoFlow`로. `scenario-check`에 S2 · S3 |
| 화면 확인 | 묶음 3에서 수정 요청한 작업을 김하늘이 재제출 → v2가 "검토 대기"(근거 그대로) 또는 "이해 확인 대기"(근거 변경, 이전 답변이 참고로 보임) → 김지은에게 "재제출" 알림 → v2를 통과 |

**재제출 상세**

- `RevisionService.resubmit`과 진입점 `RevisionController`. 최신 버전이 `REVISION_REQUIRED`일 때만(아니면 409), 직전 버전과 같은 파일이면 409, 파일 검사는 버전 등록과 같음.
- 수정 회차는 `RevisionRepository.getByVersion(직전 버전 ID)`로 찾습니다(결정 1).
- `isAllResolved`: 수정 요청으로 열린 회차는 `IReviewResult.getFeedbackItems(reviewId)`의 모든 항목에 `applied`와 답변(1 ~ 1,000자)이 있어야 합니다. 반려로 열린 회차는 `responses`가 비어 있고 `response`(1 ~ 2,000자)가 있어야 합니다.
- 한 트랜잭션으로: 새 버전 v(N+1)을 `DRAFT`로 저장 → AI 신고와 근거자료를 이어받거나(`basis`가 `null`) 새로 저장 → `FeedbackResponse` 저장 → 수정 회차를 `SUBMITTED`로, `submitted_version_id` · 변경 요약 · 답변 저장 → `isBasisChanged`에 따라 `setWorkStatus(workId, REVIEW_PENDING 또는 CHALLENGE_PENDING, 사유)`. 사유는 결정 5의 형식.
- `WorkStatusSubject`: 재제출로 생긴 버전(`RevisionRepository.getBySubmittedVersion`이 있음)이면 모든 전이에서 `isResubmission()`이 참(결정 4).
- `VersionService.getVersionDetail`의 `revisionRound`를 채우고 `TODO(통합)`을 지웁니다. `source`는 `reviewId`가 있으면 `REVIEW`, `caseId`가 있으면 `REJECTION`.

### 묶음 6 — 반려와 승인 철회 확인 (UC06 대안 · UC10)

서버와 최종 승인 화면의 반려 · 철회는 C가 만들었습니다(1.8). 재제출(묶음 5)이 생긴 뒤에야 끝까지 확인할 수 있습니다.

| 구분 | 할 일 |
| --- | --- |
| 서버 확인 (C14 · C15) | 반려: 사유 필수, `createRevision(versionId, null, caseId, null)`, `REVISION_REQUIRED`. 철회: 상태는 `APPROVED` 그대로, `REVOKE` 이력과 `APPROVAL_REVOKED` 알림, 그 승인을 한 사람만. 빠진 서비스 · 진입점 테스트를 더함 |
| 화면 | 반려된 작업의 재제출 화면(`revise.js`, 묶음 5)에 반려 사유 표시. 철회된 승인을 작업 목록 · 상세(`works.js`)에 표시, 철회 뒤 새 버전 등록 |
| 로더 | `version.revocation`(작업 목록 · 상세용) |
| 테스트 | 서버 전체 테스트(반려 → 재제출, 승인 → 철회 → 새 버전). `scenario-check`에 S4 · S7 |
| 화면 확인 | 박서연이 반려 → 김하늘이 반려 사유에 답하며 재제출 → 다시 검토 · 승인. 승인한 작업을 박서연이 철회 → 공개 검증에 "승인 철회", 새 버전을 등록하면 "후속 버전 있음" |

### 묶음 7 — 이력 확인, 알림, 팝업 (UC09) → 목표 2

| 구분 | 할 일 |
| --- | --- |
| 서버 확인 (C17) | 이력 조회 · 최신 상태 · 해시 사슬 확인(9.1 ~ 9.3)은 C가 만듦. 문서와 같은지, DB에서 한 행을 고치면 "이상 있음"이 나오는지 확인하고 빠진 테스트를 더함 |
| 화면 이력 (C18) | C의 이력 화면(`c-remote.js`)을 확인. 작업 상세의 "버전 · 이력" 탭에서 이 화면으로 이어지는지 |
| 화면 `notifications.js` (D15) | "시연 계정" 선택 상자를 없앰(로그인한 사용자의 알림만). 읽음 처리(10.2), 모두 읽음, 알림을 누르면 그 작업으로 이동 |
| 화면 `popup.js` · `background.js` (D15) | 팝업을 서버 방식으로(로그인 전이면 로그인 안내), 배지는 내 확인이 필요한 작업 수 |
| 테스트 | 이력 조회 · 사슬 확인의 서비스 · 진입점 테스트(한 행을 고치면 "이상 있음"). `scenario-check`에 S12 |
| 화면 확인 | 작업의 "버전 · 이력" 탭에 등록부터 승인까지의 이력이 시간 역순으로, 사슬 "이상 없음". 알림을 누르면 읽음으로 바뀌고 그 작업으로 이동. 팝업에 할 일 수 |

**목표 2 확인**: `persist(`를 부르는 화면 코드가 남아 있지 않고(C의 화면이 대신하는 `approval.js` · `certificate.js`의 것은 묶음 10에서 정리), UC01 ~ UC10이 화면에서 됩니다. 되면 태그 `phase2-m2`.

### 묶음 8 — 시나리오 점검 도구와 시연 준비 (D13 · D16)

- `tools/scenario-check.mjs`: 묶음 1 ~ 7에서 더해 온 S1 ~ S12에 S13(서버를 끈 상태의 공개 검증은 화면 확인만)을 정리하고, 한 번에 돌려 통과 수를 출력
- `docs/scenario-checklist.md`: S1 ~ S13을 화면에서 누르는 순서와 기대 결과(12/3 점검과 시연 리허설에 씀)
- `tools/demo-seed.mjs` 확장: 1.1.0 시연 데이터와 같은 구성(수정 필요, 승인 철회 뒤 v2, 승인 대기 v2 등)
- `run-stub.bat` · `run-jdbc.bat`(더블클릭으로 서버 실행), `README.md`의 실행 안내

### 묶음 9 — 테스트 보충과 PostgreSQL 확인 (D12 · C13 · A13 · B12)

- 저장 공통 테스트: `RepositoryStorageContract`에 모든 저장 대응(테이블 29개)을 더해 stub과 jdbc에서 같은 검사
- 04 · 05 · 06의 1단계 보충: 승인 · 증명서 · 검증 서비스의 메서드마다 정상 1개 · 예외 1개 이상, 진입점은 `@WebMvcTest`로 주소마다 정상 1개(1단계 문서 8.3의 최소선)
- `addMember`에 없는 사용자 ID가 오면 400
- jdbc 프로필로 서버를 띄워 `scenario-check` 전체 실행. 감사 이력을 DB에서 한 행 고쳐 사슬 경고 확인(S12)

### 묶음 10 — 정리와 마감 준비 (D17)

- 서버: 공용 대역 `PlaceholderConfiguration`과 그 테스트 삭제(진짜 구현이 모두 있음)
- 확장 프로그램: 쓰지 않게 된 `model.js` · `review-model.js`의 규칙 함수, `storage.js`, `seed.js` 삭제(라벨 · 화면용 계산은 남김). `manifest.json` 버전 1.2.0과 설명 문구
- 확장 프로그램: C의 화면이 대신하는 1.1.0의 최종 승인 · 증명서 · 이력 그리기 코드(`approval.js` · `certificate.js` · `history.js`의 화면 부분, `role.js`의 승인 결정)를 쓰지 않는 코드로 정리(결정 17)
- 문서: `읽어주세요.md` · `README.md` · `AGENTS.md`를 최종 상태로, `docs/design-changes.md`의 "반영" 칸과 산출물 역반영 목록, `docs/api.md`의 "2단계" 표시 제거
- 코드 검사(1단계 문서 8.4): 이름 규칙, 남은 `TODO`, 쓰지 않는 코드
- **선택(시간이 남으면)**: 서버가 주지 않아 비어 있는 값 채우기(파일 크기, 검토 시작 · 결정 시각, 공유 링크를 만든 시각), 공유 링크 QR, 브라우저 알림

---

## 7. 일하는 방법

### 7.1 묶음 하나의 순서 — Claude 데스크톱 앱의 Code 탭으로 진행

11/30 16시 40분부터 남은 일은 **팀장 PC의 Claude 데스크톱 앱 → Code 탭(Claude Code)** 으로 진행합니다. 실행 환경은 **Local**(내 PC에서 실행)입니다. Claude Code가 레포에서 직접 코드를 고치고, 테스트 · 서버 실행 · 커밋 · 푸시까지 명령을 실행합니다. 팀장은 승인하고, Chrome에서 화면을 눌러 확인합니다.

**레포 위치 — 한글이 없는 경로**

Windows에서 레포 경로에 한글이 있으면 Gradle 테스트가 전부 실패합니다(1.6). 1단계에는 `subst` 드라이브로 피했지만, 데스크톱 앱은 세션마다 폴더를 기억하는데 `subst`는 PC를 다시 켜면 사라집니다. 그래서 **묶음 0을 올린 뒤 레포를 한글이 없는 경로에 새로 받아** 그곳에서 진행합니다(팀장 PC: `C:\Users\eman2\HAVE`). 바탕 화면의 예전 폴더는 더 이상 고치지 않습니다.

**세션 시작**

1. Claude 데스크톱 앱 → **Code** 탭
2. 입력창 아래 줄의 환경 선택에서 **Local**
3. 프로젝트 폴더로 **`<레포>\have-project`** 를 고름(팀장 PC: `C:\Users\eman2\HAVE\have-project`). 레포 맨 위가 아니라 `have-project`여야 `CLAUDE.md`(→ `AGENTS.md`)를 처음부터 읽습니다.
4. 권한 모드는 **Accept edits**(파일 수정은 자동, 그 밖의 명령은 물음). `git push`가 묻지 않고 실행되는 모드(Bypass permissions)는 쓰지 않습니다.

- 이어서 하려면 왼쪽 목록에서 그 세션을 엽니다. 새 세션은 **+ New**(`Ctrl+N`). 세션이 길어지면 새 세션을 열고 진행기록부터 읽게 합니다.
- 직접 명령을 칠 때는 Code 탭의 **Terminal** 창(`` Ctrl+` ``)을 씁니다. 같은 폴더에서 열립니다.
- 앱은 PowerShell 프로필을 읽지 않습니다. Node.js처럼 새로 설치한 프로그램이 안 잡히면 앱을 완전히 종료했다가 다시 엽니다.

**묶음 하나**

1. Code 탭에서 "묶음 N 진행해줘"라고 요청합니다. 새 세션이면 "`docs/phase2/진행기록.md`를 읽고 다음 묶음을 진행해줘".
2. Claude Code가 계획을 말하고 구현합니다. 서버 테스트, 화면 쪽 테스트(`node --test …`), `scenario-check`까지 돌립니다.
3. Claude Code가 서버를 백그라운드로 띄우고 시연 데이터를 만든 뒤, 그 묶음의 "화면 확인" 항목을 알려 줍니다.
4. 팀장이 Chrome에서 확장 프로그램을 새로 고치고 눌러 봅니다. 이상하면 화면 캡처나 오류 문장을 Code 탭에 붙입니다.
5. 확인이 끝나면 Claude Code가 `docs/phase2/진행기록.md`를 고치고 커밋합니다. 푸시 전에 `git pull --no-rebase origin main`으로 원격 변경을 받고(팀원이 올린 것이 있을 수 있음), 받은 것이 있으면 테스트를 다시 돌린 뒤 푸시합니다. 태그는 목표 1 · 2와 제출 때만.

- 확장 프로그램 화면은 Chrome에 설치한 것으로 확인합니다. 공개 검증 페이지(`http://localhost:8080/verify/…`)는 Claude Code가 Code 탭의 Browser 창에서 직접 열어 확인할 수 있습니다.
- 한 묶음이 크면(묶음 5) 서버와 화면을 두 번으로 나눠 커밋해도 됩니다. 커밋할 때마다 테스트는 통과해야 합니다.
- PC에는 PostgreSQL이 없으므로 jdbc 테스트는 건너뜁니다(테스트 결과의 "skipped"). 묶음 9 전에 설치합니다(8절).

### 7.2 지킬 것

1. 이름은 설계서 그대로. 유스케이스를 늘리지 않습니다(UC01 ~ UC10). 오퍼레이션 이름은 `is` · `get` · `set` · `show` 규칙(업무 동작은 동사).
2. `팀원공유용_v3`는 고치지 않습니다. 설계와 달라진 점은 `docs/design-changes.md`에 적습니다.
3. 상태가 바뀌는 일은 `setWorkStatus`로만 하고, 이력 · 알림은 옵서버가 남깁니다(상태가 바뀌지 않는 철회 · 공유 링크만 직접 기록).
4. 다른 서브시스템의 테이블을 직접 읽지 않고 인터페이스로 얻습니다. 인터페이스에 메서드를 더해야 하면 더하고 결정 14대로 기록합니다.
5. 화면은 `state`를 직접 고치지 않고 `runCommand`로 서버에 보낸 뒤 다시 불러옵니다.
6. 비밀번호, DB 접속 값, 서명 키, 업로드된 파일은 커밋하지 않습니다.

### 7.3 명령 (직접 할 때)

보통은 Claude Code가 실행합니다. 직접 할 때는 Code 탭의 Terminal 창이나 명령 프롬프트에서 씁니다. 아래는 명령 프롬프트(cmd) 기준이고, 레포가 `C:\Users\eman2\HAVE`에 있다고 봅니다.

```
cd /d C:\Users\eman2\HAVE\have-project\have-server
gradlew.bat test
```

서버 실행(창을 하나 더 열어서). `Started HaveServerApplication`이 보이면 떠 있는 것이고, 진행 표시가 80%에 머무는 것은 정상입니다. 끌 때는 `Ctrl + C`.

```
cd /d C:\Users\eman2\HAVE\have-project\have-server
gradlew.bat bootRun
```

시연 작업 만들기(서버가 떠 있을 때, 또 다른 창에서).

```
cd /d C:\Users\eman2\HAVE\have-project
node tools\demo-seed.mjs
```

커밋 · 푸시와 태그.

```
cd /d C:\Users\eman2\HAVE
git status
git add have-project
git commit -m "묶음 1: 등록 마법사와 작업 목록을 서버에 연결"
git push origin main
git tag phase2-m1
git push origin phase2-m1
```

---

## 8. 일정

| 때 | 할 일 | 끝났다는 표시 |
| --- | --- | --- |
| 11/30(월) 밤 | 묶음 0(기반 커밋), 묶음 1 | 태그 `phase2-base`, 화면에서 새 작업 등록 |
| 12/1(화) | 묶음 2 · 3 · 4 | **목표 1**: 등록 → 공개 검증이 화면에서 끝까지. 태그 `phase2-m1` |
| 12/2(수) | 묶음 5 · 6 · 7 | **목표 2**: UC01 ~ UC10 전부 화면에서. 태그 `phase2-m2` |
| 12/3(목) | (오전 전에 PostgreSQL 16 설치, `docs/phase1/D-postgresql.md`) 묶음 8 · 9 · 10. 실제 Chrome에서 `docs/scenario-checklist.md`대로 S1 ~ S13. **18시 기능 동결**, 그 뒤에는 결함 수정만 | 점검 스크립트 전부 통과(stub · jdbc) |
| 12/4(금) | 최종 확인(jdbc), 설계 변경 기록과 산출물 역반영 목록, 시연 리허설, 태그 `v1.2.0`, 제출 | 제출 |

- 하루에 묶음 셋이 기준입니다. 밀리면 결정 11의 순서로 줄이고, 12/3의 묶음 8 ~ 10은 하루 안에 들어가도록 양을 조절합니다(시연 데이터 확장과 테스트 보충이 조절하는 자리).
- 12/2 밤까지 목표 2에 못 닿으면 12/3 오전을 묶음 7에 쓰고, 묶음 9는 저장 공통 테스트와 jdbc 확인만 합니다.

---

## 9. 완료 기준

**묶음이 "끝났다"는 것**은 다음을 모두 만족한다는 뜻입니다.

1. 요청 · 응답 · 오류 문장이 `docs/api.md`와 같다(진입점 테스트로 확인). 달라져야 하면 문서를 함께 고쳤다.
2. 새 서비스 메서드마다 정상 1개 · 예외 1개 이상, 새 주소마다 정상 1개 이상의 테스트가 있다.
3. `gradlew test` 전체와 `node --test have-chrome-extension/tests/*.test.js have-server/src/test/js/*.test.js`가 통과한다.
4. 그 묶음의 "화면 확인"을 실제 Chrome에서 눌러 봤다. 정상 흐름과 대표 예외(입력 오류 400, 권한 403, 상태 409).
5. `scenario-check`에 그 묶음의 시나리오가 들어 있고 통과한다.
6. 설계와 달라진 점을 `docs/design-changes.md`에, 진행 상황을 `docs/phase2/진행기록.md`에 적었다.
7. 커밋하고 푸시했다.

---

## 10. 위험과 대응

| 위험 | 대응 |
| --- | --- |
| 혼자라 하루가 밀리면 전체가 밀림 | 묶음마다 커밋해 언제 멈춰도 동작하는 상태를 유지. 목표 1 · 2를 날짜에 묶어 두고, 밀리면 결정 11의 순서로 줄임 |
| 혼자 확인하면 놓치는 화면 결함 | 묶음마다 "화면 확인"을 실제 Chrome에서. 12/3에 `scenario-checklist`로 전체를 한 번 더. 원하면 팀원에게 점검을 부탁 |
| 로더를 고치다 다른 화면이 깨짐 | 필드를 더하기만 함. `tests/server-state.test.js`를 묶음마다 돌리고, 화면 확인 때 그 묶음 밖의 화면(목록 · 검토 · 승인 · 증명서)도 한 번씩 열어 봄 |
| jdbc에서만 나는 오류(값 형식 · 제약 조건) | PC에 PostgreSQL이 없어 묶음 1 ~ 8의 jdbc 테스트는 건너뜀. 12/3 묶음 9 전에 PostgreSQL을 설치해 저장 공통 테스트와 시나리오 전체를 jdbc로 돌림 |
| 스키마 변경(`revision.version_id`) | PC에서 PostgreSQL을 쓰고 있었다면 DB를 새로 만듦(`docs/phase1/D-postgresql.md`). stub은 할 일 없음 |
| Windows 한글 경로, 8080 포트 충돌 | 레포를 한글 없는 경로에 둠(7.1). 포트는 떠 있는 서버를 끄거나 Claude Code에 "8080을 쓰는 프로세스를 찾아 꺼줘"라고 요청 |
| Claude Code 세션이 끊기거나 길어져 맥락을 잃음 | `docs/phase2/진행기록.md`에 묶음별 상태 · 남은 문제를 적어 둠. 새 세션은 진행기록부터 읽게 함 |
