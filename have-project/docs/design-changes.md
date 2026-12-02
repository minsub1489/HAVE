# 설계 변경 기록

폭포수 모델이므로 구현하면서 설계와 달라진 점은 여기에 적고, 마감 뒤 해당 산출물(`팀원공유용_v3`의 다음 판)에 반영합니다. **개발 중에는 `팀원공유용_v3`를 고치지 않습니다.**

- 설계서에 없는 클래스 · 오퍼레이션 · 열 · 코드 값을 더하거나, 있는 것을 바꾸거나 빼면 **그 PR에서** 아래 표에 한 줄을 더합니다.
- 유스케이스는 늘리지 않습니다(UC01~UC10). 새 오퍼레이션 이름은 `is` · `get` · `set` · `show` 규칙을 따릅니다(업무 동작은 동사).
- "반영" 칸은 산출물을 실제로 고친 뒤 날짜로 바꿉니다.
- 1단계(11/30 18시까지)에는 각자 `docs/phase1/<담당>.md`에 적고 통합 때 팀장이 옮겼습니다(1.3). **2단계는 한 사람이 진행하므로 달라진 점이 생기면 그 커밋에서 바로 이 표에 더합니다(1.5).**

## 1. 기록

### 1.1 이미 코드에 들어간 것 (11/28 뼈대와 계약)

| 번호 | 날짜 | 무엇을 추가 · 변경 | 이유 | 고쳐야 할 산출물 | 반영 |
| --- | --- | --- | --- | --- | --- |
| 1 | 11/28 | 테이블 이름을 소문자로 씀(`work_version`). `USER`는 `"user"`로 큰따옴표를 붙임 | PostgreSQL은 따옴표 없는 이름을 소문자로 바꾸고, `user`는 예약어 | DB 문서에 구현 표기 한 줄 | 미반영 |
| 2 | 11/28 | 기본값 0: `work_version.revision`, `outbox_event.retry_count` | 행을 만들 때 값이 정해져 있음. DB 문서 6단계에는 기본값 표기가 없음 | DB 문서 6단계 | 미반영 |
| 3 | 11/28 | 기본값 빈 문자열: `review.memo`, `revision.change_note`, `revision.response` | NOT NULL인데 행이 생길 때(검토 시작, 수정 요청)에는 아직 내용이 없음 | DB 문서 6단계 | 미반영 |
| 4 | 11/28 | `review.review_digest`를 NULL 허용으로 | 검토를 시작할 때 행이 생기고 결정이 끝나야 해시가 생김 | DB 문서 6단계, 클래스 v3의 Review | 미반영 |
| 5 | 11/28 | 스키마 파일을 6개로 나눔. 수정 회차 3개 테이블(REVISION · REVISION_DRAFT_FILE · FEEDBACK_RESPONSE)은 `05_revision.sql` | REVISION이 REVIEW와 APPROVAL_CASE를 참조해서 그 뒤에 만들어야 함. DB 문서의 묶음은 5개 | 없음(구현 배치) | — |
| 6 | 11/28 | 제약 이름 규칙 `pk_` · `fk_<테이블>_<열>` · `ck_<테이블>_<열>` · `uq_…` | 오류 메시지에서 어느 제약인지 알아보려고 | 없음(구현 표기) | — |
| 7 | 11/28 | 코드 값 enum 10개의 타입 이름: `MemberRole`, `ContributionStage`, `ActorType`, `RiskLevel`, `ChallengeKind`, `DecisionState`, `SigningState`, `DeliveryState`, `ApprovalEffect`, `AuditAction` | 값은 DB 문서 부록 A에 있으나 클래스 v3의 열거형 상자는 8개뿐(`DecisionState`는 속성 형식으로만 나옴) | 클래스 v3의 열거형 | 미반영 |
| 8 | 11/28 | 인터페이스가 주고받는 값 객체 9개: `ReviewTarget`, `ConfirmedResult`, `ApprovalResult`, `ApprovalValidity`, `CertificateData`, `AuditPayload`, `Credential`, `AuthAction`, `StatusChange`의 필드 구성 | 설계서의 오퍼레이션에 반환형과 매개변수 형식이 적혀 있지 않음(`StatusChange`는 패턴 문서 7장에 이름만 있음) | 클래스 v3, 컴포넌트 표 | 미반영 |
| 9 | 11/28 | 공통 기반 클래스 6개(`have.common`): `ApiError`, `ApiException`, `ApiExceptionHandler`, `HashTool`, `CanonicalJson`, `HealthController` | REST 오류 형식, 해시 · 키 정렬 JSON을 한 곳에서 계산 | 패키지 다이어그램(공통), 서버 타입 수 | 미반영 |
| 10 | 11/28 | `ReviewTarget`에 `currentFileHash`(저장된 파일을 다시 계산한 해시)를 둠 | 검토 시작과 승인 때의 위 · 변조 확인. 파일을 읽을 수 있는 곳이 02뿐이라 02가 계산해 돌려줌(가이드라인 4.8의 "누가 계산하는가") | UC04 · UC06 순서 다이어그램 | 미반영 |
| 11 | 11/28 | 확장 프로그램 `app.js`를 화면별 파일 12개로 나눔(`scripts/screens/*.js`, `start.js`). 동작은 그대로 | 네 명이 같은 파일을 고치지 않게 | 패키지 다이어그램 레벨 3(파일 이름을 적었다면) | 미반영 |
| 12 | 11/28 | `IWorkVersion.setWorkStatus(workId, status, reason)` 오버로드 | 패턴 문서 7장의 표는 취소 · 수정 요청 · 반려에서 "이벤트 · 사유 기록"이라고 하는데 `setWorkStatus(workId, status)`에는 사유를 넘길 자리가 없음 | 컴포넌트 표(IWorkVersion), 클래스 v3, 패턴 문서 7장 예제 | 미반영 |
| 13 | 11/28 | `IAuthorization.getMembers(workId, role)`, `setMember(workId, role, userId)` 추가. `addMember`는 REVIEWER · APPROVER에 다른 사람이 이미 있으면 409 | 02가 `StatusChange`에 검토자 · 최종 승인자를 채우고, v1을 다시 요청할 때 지정을 바꾸기 위해(열린 항목 2 · 18의 결정) | 컴포넌트 표(IAuthorization), 클래스 v3(AuthorizationPolicy), UC03 순서 다이어그램(멤버 등록 부분) | 미반영 |
| 14 | 11/28 | 검토자 · 최종 승인자는 작업마다 한 명. v1의 검토 요청에서 정하고 v2부터는 그대로(v1 취소 뒤 다시 요청할 때만 변경). `work_member`에 조건부 유니크 인덱스 `uq_work_member_designated` | 최종 승인자가 `WORK_MEMBER`에만 있어 버전마다 다르면 지정 승인자를 알 수 없고, 02가 알림 받을 사람을 찾을 수 없음(열린 항목 2 · 18의 결정) | UC03 명세(검토자 · 승인자 선택 단계와 취소 뒤 다시 요청), UC02 명세(새 버전의 검토 요청), DB 문서(WORK_MEMBER 제약, "제약을 지키는 위치" 표), 패턴 문서 7장(`StatusChange`를 채우는 방법) | 미반영 |
| 15 | 11/28 | `IAuthorization.getWorkIds(userId, role)`, `getUsers(keyword)` 추가 | 작업 목록(A6)이 구성원인 작업을 찾고, 검토자 · 승인자를 고를 목록이 필요함. 02가 01의 `work_member`를 직접 읽지 않게 | 컴포넌트 표(IAuthorization), 클래스 v3(AuthorizationPolicy), UC03 · UC09 순서 다이어그램 | 미반영 |
| 16 | 11/28 | `IWorkVersion.createRevision(versionId, reviewId, caseId, dueDate)` 추가 | 수정 요청(03)과 반려(04)가 02의 REVISION 테이블을 직접 쓰지 않게. 1.1.0의 `openRevision`(수정 시작)과는 다른 일 | 컴포넌트 표(IWorkVersion), 클래스 v3(RevisionService), UC04 · UC06 순서 다이어그램 | 미반영 |
| 17 | 11/28 | `ReviewTarget`에 `latestVersionNo` · `fileName` · `noAiUsed` 추가 | 승인 효력의 최신 버전 번호(04 · 06), 증명서의 파일 이름(05), 위험 분석의 AI 미사용 처리(03)를 02의 테이블을 읽지 않고 얻기 위해 | 클래스 v3(값 객체를 그린다면) | 미반영 |
| 18 | 11/28 | `TokenService`(createToken · getExpiresAt · getCurrentUserId) 추가. 토큰 구현 · 인터셉터 · `AuthController`는 D, 비밀번호 확인과 사용자 정보는 B의 `AuthorizationPolicy` | 설계서에는 "토큰 확인"으로만 나옴. 1단계에 B와 D가 서로 묻지 않고 일하도록 경계를 정함 | 클래스 v3(01 Auth), 패키지 레벨 3 | 미반영 |
| 19 | 11/28 | 저장 대응 `TableMapping` 추가, `IPersistence.delete` 추가, `StubPersistence` 구현, 저장 계약을 담당별 하위 패키지(`have.persistence.work` 등)에 두기 | 엔티티 ↔ 테이블 대응을 두 저장 구현이 같은 방식으로 쓰게 하고(행 값 형식 고정), 지정 변경(`setMember`) 때 행을 지우기 위해 | 클래스 v3(08 Persistence), 디자인 패턴 문서 5장(브리지의 Implementor 연산), 패키지 레벨 3 | 미반영 |
| 20 | 11/28 | 공용 대역 `PlaceholderConfiguration`(인터페이스 구현이 없을 때만 들어가는 빈) | 1단계에 각자 브랜치에서 서버와 테스트가 뜨게 하려고. 진행용이라 2단계가 끝나면 지움(D17) | 없음(진행용. 75번에서 지움) | — |

### 1.2 구현하면 더하게 될 것 (가이드라인 10.2)

REST로 만들면 필요한데 v3 설계서에 없는 것입니다. 사용자 찾기(`getUsers`)와 토큰(`TokenService`)은 계약으로 먼저 넣어 1.1로 옮겼습니다. **21 ~ 26번은 모두 구현됐습니다(1단계 통합 11/30. 이력 진입점 `HistoryController`는 C가 2단계에 만듦, 60번).

| 번호 | 무엇을 추가 | 이유 | 고쳐야 할 산출물 | 담당 |
| --- | --- | --- | --- | --- |
| 21 | 진입점 6개: `AuthController`, `ApprovalController`, `CertificateController`, `VerificationController`, `HistoryController`, `NotificationController` | Controller가 02(4개)와 03(2개)에만 있음 | 클래스 v3 아래 패널 ⑤, 패키지 레벨 3, 구조유형 5절, 서버 타입 수(79개) | D(Auth · Notification) · C(Approval · Certificate · Verification · History) |
| 22 | `IWorkAPI.getVersionFile(versionId)` — `GET /api/versions/{versionId}/file` | 검토자 · 승인자가 결과물 PDF를 여는 방법 | 컴포넌트 표, UC04 · UC06 순서 다이어그램 | A |
| 23 | `IReviewAPI.getReviewRequest(versionId)` — `GET /api/versions/{versionId}/review-request` | 버전 ID로 검토 요청을 찾는 조회 | 컴포넌트 표 | B |
| 24 | `ICertificateAPI.getCertificate`에 승인 ID 조회 — `GET /api/certificates?approvalId=` | 승인 ID로 증명서를 찾는 조회 | 컴포넌트 표 | C |
| 25 | 서명 작업자(Outbox 처리기) 클래스, 토큰 구현 · 인터셉터 클래스(계약은 1.1의 18번) | 순서 다이어그램에 "서명 작업자"로만 나옴 | 클래스 v3, 패키지 레벨 3 | C · D |
| 26 | `INotification` 사용처에 05 Certificate 추가 | 발급 완료 알림(`CERTIFICATE_ISSUED`)을 05가 보냄 | 컴포넌트 표 | C · D |

### 1.3 1단계 구현에서 더한 것 (11/30 통합, 각자의 `docs/phase1/<담당>.md`에서 옮김)

| 번호 | 날짜 | 무엇을 추가 · 변경 | 이유 | 고쳐야 할 산출물 | 반영 |
| --- | --- | --- | --- | --- | --- |
| 27 | 11/30 | `WorkRepository.getByMember(userId, filter)` 대신 서비스가 `IAuthorization.getWorkIds`로 작업 ID를 얻고 `WorkRepository.getWorks(workIds)`로 읽음 (A) | 구성원 정보(`WORK_MEMBER`)는 01의 테이블이라 02의 Repository가 읽을 수 없음 | 클래스 v3 ⑯ WorkRepository | 미반영 |
| 28 | 11/30 | `WorkRepository`의 업무 질의 14개(`getWork` · `getVersions` · `getLatestVersion` · `saveVersion` · `deleteVersion` · `getDisclosure` · `getTools` · `saveDisclosure` · `getContributions` · `getNextRecordId` · `saveContribution` · `getEvidences` · `saveEvidence` · `saveEvidenceLink`), `RevisionRepository`의 8개(`getRevision` · `getByReview` · `getByCase` · `getBySubmittedVersion` · `getDraftFiles` · `saveDraftFile` · `getFeedbackResponse` · `saveFeedbackResponse`) (A) | 설계서에는 `getByMember` · `getVersion`만 있고 RevisionRepository는 오퍼레이션이 없음 | 클래스 v3 ⑯ | 미반영 |
| 29 | 11/30 | `StorageFileStore`가 외부 저장소(`IStorageAPI` · `bucket`) 대신 서버의 로컬 폴더(`have.file-store.path`)를 씀. 디스크에는 키의 구간마다 URL 인코딩한 이름으로 둠 (A) | 시연 환경에 외부 저장소가 없음. 한글 · 공백이 든 파일 이름이 운영체제마다 다르게 다뤄지지 않게 | 클래스 v3 ㉖, 배치 다이어그램 | 미반영 |
| 30 | 11/30 | 파일 키: 결과물 `w{작업 ID}/v{버전 번호}/{원래 이름}`, 근거 파일 `w{작업 ID}/v{버전 번호}/evidence/{임의 값}/{원래 이름}` (A) | 열린 항목 3의 결정을 구체화. 파일을 먼저 저장하고 버전을 나중에 저장하므로 버전 ID 대신 버전 번호를 씀 | DB 문서 `file_uri` · `uri` 설명 | 미반영 |
| 31 | 11/30 | 새 버전은 `DRAFT`로 저장한 뒤 `setWorkStatus`가 첫 상태로 옮김. `DRAFT → SUBMITTED`는 첫 버전이거나 직전 버전이 `APPROVED`일 때, `DRAFT → CHALLENGE_PENDING · REVIEW_PENDING`은 직전 버전이 `REVISION_REQUIRED`일 때(재제출)만. 이때 `StatusChange.isNewVersion()`이 참, `getFrom()`은 null (A) | `setWorkStatus(workId, status)`는 "작업의 현재 버전"을 바꾸므로 새 버전의 첫 상태를 같은 연산으로 표현하려면 새 버전이 먼저 있어야 함 | 상태 ①의 노트 | 미반영 |
| 32 | 11/30 | `StatusChange`의 행위자(`actorId`)는 `IAuthorization.getCurrentUser()`로 얻음 (A) | `setWorkStatus`에 행위자 매개변수가 없음(인터페이스 고정) | 클래스 v3 WorkStatusSubject 설명 | 미반영 |
| 33 | 11/30 | `VersionService.createVersion(ownerId, workId, fileName, file, request)`(파일 이름과 요청 본문 추가), `getVersionDetail(versionId)`, `getVersionFile(userId, versionId)` (A) | 파일 이름은 키에, 변경 사유와 AI 신고는 버전 행에 필요 | 클래스 v3 서비스 VersionService | 미반영 |
| 34 | 11/30 | `EvidenceService.addEvidence`가 유형에 따라 `addWebSource`(WEB_SOURCE · REFERENCE · PROMPT_LOG) · `addSupportFile`(SUPPORT_FILE)로 나눔. 진입점은 `EvidenceController.addEvidence` 하나 (A) | 주소가 하나(`docs/api.md` 4.6) | 클래스 v3 EvidenceService · EvidenceController | 미반영 |
| 35 | 11/30 | 02에서 새로 만든 오류 문장(`docs/phase1/A.md` "통합 때 알릴 점" 5번) (A) | `model.js`에 없던 서버 쪽 거절 | HCI 문구 목록 | 미반영 |
| 36 | 11/30 | 과제 채점 기준(`challenge.rubric`) 문장 3종을 `GateStrategy`에 둠(0 · 1 · 2점 기준) (B) | 열이 NOT NULL인데 설계서 · 1.1.0에 채점 기준 문장이 없음 | HCI 문서(검토 화면), DB 문서 부록 | 미반영 |
| 37 | 11/30 | `ReviewQuery`(03 서비스들이 함께 쓰는 조회 · 권한 확인 도우미) (B) | 응답 모양(2.3 · 2.4)과 403 확인을 한 곳에서 | 클래스 v3 아래 패널(03 Review), 패키지 레벨 3 | 미반영 |
| 38 | 11/30 | 03의 요청 · 응답 객체 10개: `RiskForm` · `RiskInfo` · `ReviewRequestForm` · `ReviewRequestInfo` · `AnswerForm` · `ChallengeInfo` · `ReviewForm` · `AssignedRequest` · `StartReviewResult` · `UserRef` (B) | REST 본문 모양(`docs/api.md` 5절) | 패키지 레벨 3(값 객체를 그린다면) | 미반영 |
| 39 | 11/30 | `GatePolicy`가 gate_policy 행(엔티티)과 전략 선택(Context)을 함께 맡음 (B) | 클래스 v3의 GatePolicy에 속성과 연산이 둘 다 있음 | 없음(설계와 같음, 확인용) | — |
| 40 | 11/30 | `UserRepository`가 work_member도 다룸, `ReviewRepository`가 03 테이블 11개를 모두 다룸 (B) | `Repository` 주석의 하위 계약 7종 구성을 따름 | 없음 | — |
| 41 | 11/30 | 03 · 01에서 새로 만든 오류 문장 11개(`docs/api.md` 1절 표에 옮김) (B) | 서버에서만 생기는 거절(1.1.0은 역할 전환 화면이라 문장이 없었음) | HCI 피드백 문서 | 미반영 |
| 42 | 11/30 | `CertificateService.getCertificateByToken`(05 내부) (C) | 고정된 `ICertificateData`를 바꾸지 않고 06이 공유 토큰으로 증명서를 찾게 | 컴포넌트 표 | 미반영 |
| 43 | 11/30 | 공개 검증 진입점은 공유 토큰으로만 식별(증명서 번호 조회 없음) (C) | `docs/api.md` 8.1의 입력이 토큰. UC08에는 증명서 번호도 나옴 → 11/30: 계약(8.1)대로 토큰만 지원하고 번호 조회는 만들지 않음 | UC08 명세 | 미반영 |
| 44 | 11/30 | 서명 키 파일은 첫 발급 때 만듦 (C) | 경로를 쓸 수 없으면 서버 시작이 아니라 발급 처리에서 실패를 기록 | 서버 설정 설명 | — |
| 45 | 11/30 | 공개 API는 메서드와 정확한 경로로 지정(`/api/public/` 아래 다른 주소에는 인증 적용) (D) | `docs/api.md`의 공개 범위에 맞춤 | 가이드라인 4.7의 `/api/public/**` 설명 | 미반영 |
| 46 | 11/30 | 토큰 서명 키: `stub`은 실행할 때마다 임시 키, `jdbc`는 환경 변수로 받은 키 (D) | 개발용 기본 문자열이 서명 키로 쓰이는 일을 막음 | README 3.4, `.env.example` | 미반영 |
| 47 | 11/30 | PostgreSQL 계정을 초기화용과 앱용으로 나눔. 앱 계정은 `audit_event`를 고치거나 지울 수 없음 (D) | 감사 이력의 변경을 DB 권한으로 막음 | README 3.4, DB 문서(권한) | 미반영 |

### 1.4 2단계 기반 커밋 (11/30 밤, `phase2-base`)

2단계에 필요한 계약을 먼저 정해 넣은 것입니다(`HAVE_2단계_개발_가이드라인.md` 1.7 · 4절).

| 번호 | 날짜 | 무엇을 추가 · 변경 | 이유 | 고쳐야 할 산출물 | 반영 |
| --- | --- | --- | --- | --- | --- |
| 48 | 11/30 | `revision.version_id`(NOT NULL, UNIQUE, `work_version` 참조) 열과 `Revision.versionId`, `RevisionRepository.getByVersion(versionId)` | 수정 요청 · 반려를 받은 버전에서 수정 회차를 찾을 방법이 02 안에 없었음(REVISION → REVIEW → REVIEW_REQUEST는 03의 테이블). 열린 항목 14의 결정을 이것으로 바꿈 | DB 문서 6단계(REVISION), 클래스 v3 Revision | 미반영 |
| 49 | 11/30 | `IReviewResult.getFeedbackItems(reviewId)`와 값 객체 `FeedbackPoint`(항목 ID · 대상 구간 · 내용) | 재제출(`isAllResolved`)이 보완 항목 목록을 03의 테이블을 읽지 않고 얻게 | 컴포넌트 표(IReviewResult), UC05 순서 다이어그램 | 미반영 |
| 50 | 11/30 | (취소) 기반 커밋에서 `ConfirmedResult`에 수치 필드 5개를 더하려 했으나, 같은 날 C가 요약 문자열 `getSummary()`(57)로 먼저 구현해 그것을 씀 | 승인 조건 문구에 점수 · 체크리스트 수를 보여 주는 같은 목적 | 없음(57로 갈음) | — |
| 51 | 11/30 | `StatusChange.isResubmission()`은 재제출로 생긴 버전의 모든 전이에서 참(구현은 A14) | 알림 옵서버가 "근거를 바꾼 재제출의 답변 제출"을 `RESUBMITTED`로 알림 | 패턴 문서 7장(StatusChange) | 미반영 |
| 52 | 11/30 | 주소의 숫자 자리에 글자가 오면 400(`ApiExceptionHandler`) | 500으로 나가고 있었음 | 없음(구현) | — |
| 53 | 11/30 | 확장 프로그램을 서버 방식으로: API 모듈 6개(`scripts/api/*-api.js`)와 `HaveServerState`(서버 응답으로 1.1.0 모양의 `state`를 만듦), `reload` · `runCommand`. 로컬 저장과 "역할 시연" 선택 제거, 로그인 필수 | 화면을 그리는 코드를 그대로 두고 데이터만 서버 것으로 바꾸는 방식이 가장 덜 고침 | 패키지 다이어그램 레벨 3(확장 프로그램), 구조유형 3절 | 미반영 |
| 54 | 11/30 | `HaveApi.request`의 `headers`(`Idempotency-Key`만) · `binary` 옵션 | 승인 · 반려 · 철회의 멱등 키, PDF 내려받기(D의 1단계 요청) | 가이드라인 6.2 | 11/30 |
| 55 | 11/30 | 2단계의 진행 방식 변경: 네 명 분담 대신 팀장 혼자 `main`에서 유스케이스 순서의 묶음 단위로 구현. 이력 조회 진입점(`HistoryController` · `HistoryService`)은 07 Audit에 둠 | 남은 기간에 서버와 화면을 함께 만들어 바로 확인하는 편이 빠름. 이력 데이터와 해시 계산이 07의 것 | 없음(진행 방식). 클래스 v3 아래 패널 ⑤(HistoryController의 위치) | 미반영 |

### 1.5 2단계 구현에서 더한 것 (묶음 1 ~ 10, C의 PR #6 포함)

묶음을 끝낼 때마다 여기에 더합니다. 57 ~ 62는 C가 올린 2단계 작업입니다(PR #6 11/30 16:05 병합, PR #7 17:02 병합).

| 번호 | 날짜 | 무엇을 추가 · 변경 | 이유 | 고쳐야 할 산출물 | 반영 |
| --- | --- | --- | --- | --- | --- |
| 56 | 11/30 | (결정) 등록 마법사의 임시 저장은 서버가 아니라 브라우저(`chrome.storage.local`)에 둠. 파일은 저장하지 않음 — 구현은 묶음 1 | 서버에 초안 주소가 없고 유스케이스를 늘리지 않음 | HCI 문서(등록 화면의 임시 저장) | 미반영 |
| 57 | 11/30 | `ConfirmedResult.getSummary`로 승인 화면에 검토 요약을 전달 (C, PR #6) | 점수·기준·치명 오류·체크리스트 수치를 B의 확정 결과에서 읽음 | 컴포넌트 표(IReviewResult 반환형), 클래스 v3 | 미반영 |
| 58 | 11/30 | `IAuthorization.getUser(userId)` 추가 (C, PR #6) | 권한 확인 후 감사 이벤트의 과거 행위자 이름을 조회 | 컴포넌트 표(IAuthorization), 클래스 v3 | 미반영 |
| 59 | 11/30 | 공유 링크 생성 응답의 QR을 PNG data URL로 반환(라이브러리 `com.google.zxing:core`) (C, PR #6) | 링크 생성 직후 다운로드 지원(별도 저장 없음) | UC07 순서 다이어그램, 컴포넌트 표 | 미반영 |
| 60 | 11/30 | 반려 · 승인 철회 · 발급 재시도 · 공유 링크 중지 · 이력 조회(`HistoryController` · `HistoryService`, 07 Audit) 진입점 구현 (C, PR #6) | 2단계 주소(`docs/api.md` 6.3 · 6.4 · 7.2 · 7.4 · 9.1 ~ 9.3) | 클래스 v3 아래 패널 ⑤(HistoryController) | 미반영 |
| 61 | 11/30 | 확장 프로그램의 최종 승인 · 증명서 · 이력 화면을 서버에서 직접 그리는 `screens/c-remote.js` (C, PR #6). 로그인하면 그 주소들을 이 파일이 그림 | 1.1.0 화면 대신 서버 응답을 바로 보여 주는 화면으로 먼저 연결함 | HCI 문서(최종 승인 · 증명서 · 이력 화면) | 미반영 |
| 62 | 11/30 | 공개 검증 요청에 증명서 번호를 추가하고 `CERTIFICATE.serial`에 조회 인덱스를 둠 (C, PR #7) | UC08에서 번호로 검증할 수 있게 함. 활성 공유 링크가 있는 경우에만 제한된 결과를 반환함 | UC08 순서 다이어그램, 컴포넌트 표, DB 문서(CERTIFICATE) | 미반영 |
| 63 | 11/30 | 확장 프로그램에 등록 순서 모듈 `HaveRegisterFlow`(`scripts/api/register-flow.js`)와 "등록을 이어서 하기" 화면(주소 `#new/<작업 ID>`)을 더함. 버전이 없는 작업과 검토를 한 번도 요청하지 않은 `SUBMITTED` 버전은 남은 단계부터 이어서 함 (묶음 1, A11 · A12) | 등록이 서버 호출 여섯 가지로 나뉘어 중간에 실패할 수 있음. 1.1.0에는 없던 상태라 화면 문구("아직 검토를 요청하지 않았어요" 등)를 새로 씀 | HCI 문서(작업 등록 · 작업 목록 화면) | 미반영 |
| 64 | 11/30 | 등록 화면의 검토자 · 최종 승인자 후보를 역할별 고정 명단 대신 서버의 사용자 목록(`GET /api/users`, 본인 제외)에서 고름. v2부터는 처음 지정한 사람으로 고정해 보여 줌 (묶음 1) | 역할은 계정이 아니라 작업마다 정해짐(11/28 결정) | HCI 문서(검토 요청 단계) | 미반영 |
| 65 | 11/30 | `IWorkVersion.getBaseVersionId(versionId)` 추가: 재제출로 생긴 버전의 직전 버전 (묶음 5, 02 → 03 제공) | 03이 근거를 바꾼 재제출의 과제에 이전 답변(`reference`)을 실으려면 직전 버전을 알아야 하는데 REVISION은 02의 테이블임 | 컴포넌트 표(IWorkVersion), 클래스 v3 | 미반영 |
| 66 | 11/30 | `RevisionController`(UC05 진입점)와 `RevisionService.resubmit` · `isAllResolved` · `isBasisChanged`, 03의 `ReReviewObserver` 구현. `RevisionService`는 `IReviewResult`를 나중에 연결(`@Lazy`) (묶음 5, A14 · B14) | 보완 항목을 02가 03에서 얻으므로(결정 2) 빈이 서로를 기다림. 기여 기록은 1.1.0처럼 새 버전에 이어받음 | 클래스 v3(RevisionController), 순서 다이어그램 UC05 | 미반영 |
| 67 | 11/30 | `WorkStatusSubject`가 `RevisionRepository`로 재제출로 생긴 버전인지 봄. 그 버전의 모든 전이에서 `StatusChange.isResubmission()`이 참(결정 4) (묶음 5) | 근거를 바꾼 재제출의 답변 제출을 "재제출" 알림으로 보내기 위함 | 디자인 패턴 문서 7장 | 미반영 |
| 68 | 11/30 | 03의 요청 객체 `CancelForm` · `RevisionForm`, `ReviewRepository.deleteEvaluation`, 검토 화면의 "임시 저장" 버튼 (묶음 2 · 3, B13 · B15) | 취소 사유 · 수정 요청 본문을 받고, 임시 저장에서 점수를 지운 과제의 평가를 없앰. 1.1.0에는 검토 임시 저장 버튼이 없었음 | HCI 문서(검토 화면), 패키지 레벨 3(값 객체를 그린다면) | 미반영 |
| 69 | 11/30 | 02의 재제출 요청 · 응답 객체 `ResubmitRequest` · `ResubmitDetail` · `ResubmitResult` (묶음 5, A14) | 4.7의 multipart 본문과 응답 | 패키지 레벨 3(값 객체를 그린다면) | 미반영 |
| 70 | 11/30 | 확장 프로그램의 로컬 공개 검증 화면(`screens/verify.js`, `#verify/<토큰>`) 제거. 공개 검증은 서버가 내려 주는 공개 검증 페이지 하나 (묶음 4) | 서버의 서명 · 효력 판정을 받아야 하고, 로그인하지 않은 검증자가 쓰는 화면이라 확장 프로그램 밖에 둠 | HCI 문서(공개 검증 화면), 패키지 다이어그램 레벨 3(확장 프로그램) | 미반영 |
| 71 | 11/30 | 이력 로더 `HaveHistoryApi.loadHistory`(슬라이스 50)가 `work.events`를 채움. 화면의 취소 사유는 이력(`CANCEL_REQUEST`)에서 읽음 (묶음 7) | 작업 목록의 최근 변경 시각 · 작업 상세의 최근 활동. 취소 사유는 DB 열이 없음(2절 10번) | 없음(구현) | — |
| 72 | 11/30 | 팝업 · 아이콘 배지를 서버 방식으로: 할 일 수 `getTodoCount`(내 확인 필요 + 이어서 등록 + 검토 + 승인), 로그아웃하면 지움. 알림은 로그인한 사용자의 것만, 누르면 그 작업에서의 역할에 맞는 화면으로 (묶음 7) | 1.1.0은 작성자 기준 고정이고 알림 화면에 "시연 계정" 선택이 있었음 | HCI 문서(팝업 · 알림 화면) | 미반영 |
| 73 | 11/30 | 개발 도구 `tools/have-client.mjs` · `demo-seed.mjs` · `scenario-check.mjs`, 실행 파일 `run-stub.bat` · `run-jdbc.bat` (묶음 8) | 시연 데이터와 통합 시나리오 S1 ~ S12 점검, 더블클릭 실행 | 없음(개발 도구). 배치 다이어그램의 실행 방법을 적는다면 함께 | — |
| 74 | 11/30 | 없는 사용자를 구성원으로 지정하면 400 "사용자를 찾을 수 없어요. 목록에서 다시 골라 주세요."(`AuthorizationPolicy.addMember` · `setMember`) (묶음 9) | 외래 키 오류가 500으로 나가고 있었음 | HCI 문구 목록 | 미반영 |
| 75 | 11/30 | 공용 대역 `PlaceholderConfiguration`(20번) 삭제 (묶음 10, D17) | 모든 인터페이스의 구현이 있음 | 없음 | — |
| 76 | 11/30 | 04 · 05 · 06의 응답 · 서명 값 13개를 Java `record`에서 getter 클래스로 바꿈(JSON 모양은 같음) (묶음 10) | 접근자 이름 규칙(`get…` · `is…`) | 없음(이름이 설계와 같아짐) | — |
| 77 | 11/30 | 확장 프로그램의 1.1.0 로컬 규칙 · 저장소 · 시연 데이터(`storage.js` · `seed.js` · `screens/approval.js` · `certificate.js` · `history.js`, `model.js` · `review-model.js`의 상태 변경 함수) 삭제 (묶음 10) | 규칙이 모두 서버에 있음. `model.js` · `review-model.js`에는 코드 값 · 조회 · 입력 검사만 남음 | 패키지 다이어그램 레벨 3(확장 프로그램), 구조유형 3절 | 미반영 |
| 78 | 12/02 | `IPersistence.getLatestByCondition` · `Repository.getLatestByCondition` 추가 및 `HistoryRepository.getLatestByWork`를 단건 조회(`ORDER BY event_id DESC LIMIT 1`)로 전환 | `audit_event`가 누적될수록 `AuditLogService.record`의 직전 해시 조회가 `O(N)`으로 느려지는 병목 해소 | 클래스 v3(08 Persistence · HistoryRepository), 디자인 패턴 문서 5장 | 미반영 |
| 79 | 12/02 | `VerificationService.verify` · `verifyBySerial`의 트랜잭션 격리 수준을 `REPEATABLE_READ`에서 기본(`READ_COMMITTED`)으로 변경 | `REPEATABLE_READ` 스냅샷이 `AuditLogService.record`의 `TransactionLock` 직렬화 이후 커밋된 직전 감사 이벤트를 가려 동시 공개 검증 시 해시 체인이 끊어지는 문제 방지 | 없음(구현 격리 수준 조정) | — |

### 1.6 산출물 역반영 목록 (마감 뒤 `팀원공유용_v3`의 다음 판에)

위 표의 "고쳐야 할 산출물"을 산출물별로 모은 것입니다. 괄호는 기록 번호입니다. 산출물을 고치면 위 표의 "반영" 칸을 날짜로 바꿉니다. **지금까지 반영한 산출물은 없습니다**(개발 중에는 `팀원공유용_v3`를 고치지 않음).

| 산출물 | 고칠 것 (기록 번호) |
| --- | --- |
| 유스케이스 명세 | UC02 · UC03의 검토자 · 최종 승인자 선택과 취소 뒤 다시 요청(14), UC08의 증명서 번호 검증(43 · 62) |
| 클래스 v3 | 값 객체와 열거형(7 · 8 · 17 · 25), 01 `AuthorizationPolicy` · `TokenService`(13 · 15 · 18 · 58), 02 `RevisionService` · `WorkRepository` · `StorageFileStore` · `VersionService` · `EvidenceService` · `WorkStatusSubject` · `Revision`(12 · 16 · 27 · 28 · 29 · 32 · 33 · 34 · 48 · 65), 03 `Review` · `ReviewQuery`(4 · 37 · 57), 08 Persistence(19), 진입점(21 · 55 · 60 · 66), 서버 타입 수(9 · 21) |
| 순서 다이어그램 | UC03(13 · 15), UC04 · UC06(10 · 16 · 22), UC05(49 · 66), UC07(59), UC08(62), UC09(15) |
| 상태 다이어그램 | ①의 노트(31) |
| 패키지 다이어그램 | 공통(9), 레벨 3 서버(18 · 19 · 21 · 25 · 37 · 38 · 68 · 69), 레벨 3 확장 프로그램(11 · 53 · 70 · 77) |
| 컴포넌트 다이어그램 · 표 | `IWorkVersion`(12 · 16 · 65), `IAuthorization`(13 · 15 · 58), `IWorkAPI` · `IReviewAPI` · `ICertificateAPI`(22 · 23 · 24 · 59 · 62), `IReviewResult`(49 · 57), `INotification` 사용처(26), 값 객체(8), 05 내부 조회(42) |
| 구조유형 · 배치 | 3절 · 5절(21 · 53 · 77), 배치 다이어그램의 파일 저장소(29) |
| 디자인 패턴 문서 | 5장 브리지의 Implementor 연산(19), 7장 옵서버(12 · 14 · 51 · 67) |
| DB 문서 | 구현 표기(1), 6단계 기본값 · NULL(2 · 3 · 4 · 48), WORK_MEMBER 제약(14), `file_uri` 설명(30), 채점 기준(36), 권한(47), CERTIFICATE 인덱스(62) |
| HCI 문서 | 문구 목록(35 · 41 · 74), 등록 · 작업 목록(56 · 63 · 64), 검토(36 · 68), 최종 승인 · 증명서 · 이력(61), 공개 검증(70), 팝업 · 알림(72) |

## 2. 설계서에 답이 없던 것 (열린 항목) — 모두 결정

설계서에 답이 없거나 서로 다른 곳입니다. **11/28에 팀장이 모두 결정했습니다.** 1단계에는 이 결정대로 하고, 바꿀 필요가 생기면 `docs/phase1/<담당>.md`에 적어 통합 때 정합니다. `docs/api.md`도 이 결정대로 적혀 있습니다.

| 번호 | 무엇 | 결정한 내용 | 당사자 | 결정 |
| --- | --- | --- | --- | --- |
| 1 | `APPROVAL_CASE(PENDING)` 행을 언제 만드는가. UC04 · UC06 순서 다이어그램에 만드는 메시지가 없음 | 04가 승인 건을 처음 조회할 때 만듦(03이 04의 테이블을 쓰지 않게) | C |**11/28 결정** — 이대로 |
| 2 | 버전별 지정 최종 승인자를 어디에 두는가. `REVIEW_REQUEST`에는 `reviewer_id`만 있고 승인자는 `WORK_MEMBER(APPROVER)`뿐 | 한 작업의 최종 승인자는 한 명. 이미 다른 승인자가 있는 작업에 다른 사람을 지정하면 409. 승인 가능 = APPROVER 멤버이고 작성자 · 그 버전의 검토자가 아님. 철회 가능 = 그 승인을 한 사람(`APPROVAL.approver_id`) | B · C |**11/28 결정** — 권장안대로. 검토자도 같은 규칙. v1의 검토 요청을 취소하고 다시 요청할 때만 바꿀 수 있음(1.1의 13 · 14번, 가이드라인 5.4) |
| 3 | 파일 이름을 어디에 두는가. `WORK_VERSION` · `EVIDENCE_ITEM`에 파일 이름 열이 없음 | 저장 키(`file_uri`)의 마지막 구간에 원래 이름을 둠. `file_uri`는 응답에 싣지 않음 | A |**11/28 결정** — 이대로 |
| 4 | AI 사용 신고 화면(도구·모델 한 칸 + 사용 방식 선택)을 `AI_TOOL_USAGE`의 4개 열에 어떻게 담는가 | `tool_name` = 입력값, `model_name` = 같은 값, `usage_method` = 고른 사용 방식을 쉼표로 이은 값, `contribution` = 빈 문자열 | A |**11/28 결정** — 이대로 |
| 5 | 검토 화면의 메모 한 칸을 `REVIEW.memo` · `FEEDBACK.comment` · `FEEDBACK.evaluation_summary`에 어떻게 담는가 | 메모를 `memo`와 `comment`에 같이 넣고 `evaluation_summary`는 서버가 `총점/만점 · 치명 오류 …`로 만듦 | B |**11/28 결정** — 이대로 |
| 6 | 증명서 내용(`immutable_payload`)에 넣을 키 | 1.1.0과 같은 구성: certificateId, workId, title, versionId, n, fileName, fileHash, approver, approvedAt, reviewer, reviewDigest | C |**11/28 결정** — 이대로 |
| 7 | 새 버전 등록 때 "이전 승인의 증명서가 발급 중이면 거절". 02가 05의 상태를 알아야 함 | 02가 05를 부르지 않도록, 화면이 증명서 상태를 확인해 막고 서버는 이 확인을 하지 않음 | A · C |**11/28 결정** — 이대로 |
| 8 | 알림 목록의 작업 제목 · 버전 번호. `NOTIFICATION`에는 `version_id`뿐이고 07은 02의 테이블을 읽지 않음 | 서버는 `versionId`만 주고 클라이언트가 작업 목록에서 찾음(`api.md` 10.1) | D · A |**11/28 결정** — 이대로 |
| 9 | 로그인 토큰의 형식과 유효 시간 | 서버가 HMAC으로 서명한 토큰(사용자 ID + 만료 시각), 12시간 | D | **11/28 결정** — D가 만든다(D19). HMAC 서명, 12시간 |
| 10 | 검토 요청 취소 사유, 검토 중지 사유를 어디에 두는가. `REVIEW_REQUEST` · `REVIEW`에 사유 열이 없음 | 감사 이력의 `reason`에만 남김 | B |**11/28 결정** — 이대로 |
| 11 | 공유 링크를 만든 시각. `SHARE_LINK`에 생성 시각 열이 없음 | 화면에 필요하면 이력(`SHARE_LINK_CREATED`)의 시각을 씀 | C |**11/28 결정** — 이대로 |
| 12 | 반려로 열린 수정 회차의 보완 기한 | 기한 없음(`REVISION.due_date`가 NULL) | C · A |**11/28 결정** — 이대로 |
| 13 | 반려로 열린 회차의 답변. 보완 항목이 없어 `FEEDBACK_RESPONSE`에 넣을 수 없음 | `REVISION.response`에 넣음 | A |**11/28 결정** — 이대로 |
| 14 | `REVISION.base_version_id`. DB 문서 "수정본 재제출 때의 행"에는 나오지만 최종 스키마에 없음 | 최종 스키마를 따름. 수정 전 버전은 REVISION → REVIEW → REVIEW_REQUEST.version_id(반려면 APPROVAL_CASE.version_id)로 찾음 | A · B |**11/28 결정** → **11/30 변경**: `revision.version_id`를 더해 그 열로 찾음(1.4의 48번) |
| 15 | 근거자료 등록. 컴포넌트 표는 `addEvidence` 하나, 클래스 v3은 `addWebSource` · `addSupportFile` 둘, DB는 유형 4종 | `addEvidence` 하나로 받고 유형으로 구분 | A |**11/28 결정** — 이대로 |
| 16 | ApiClient의 위치. 구조유형 3절은 서비스 워커, 패키지 레벨 3은 "background · common-ui" | 측면 패널 페이지에서 직접 호출(파일 업로드 때문). 서비스 워커는 배지 갱신에만 같은 모듈 사용 | D |**11/28 결정** — 이대로 |
| 17 | 공유 링크를 만들고 중지할 수 있는 사람 | 그 작업의 구성원 전원(UC07의 주 액터) | C |**11/28 결정** — 이대로 |
| 18 | 옵서버가 알림 받을 사람(검토자 · 최종 승인자)을 찾는 방법. 패턴 문서 7장 예제는 `StatusChange`에서 `getReviewerId()` · `getApproverId()`를 읽는데, 02는 검토자(03의 `REVIEW_REQUEST`)와 승인자(01의 `WORK_MEMBER`)를 직접 알 수 없음 | `IAuthorization.getMembers(workId, role)`를 더해 02가 `StatusChange`를 채움. 그러려면 한 작업의 검토자도 최종 승인자처럼 한 명으로 둠(2번과 같은 규칙. 1.1.0의 시연 데이터도 작업마다 검토자 · 승인자가 한 명씩) | A · B · D |**11/28 결정** — 권장안대로. `WorkStatusSubject`가 `getMembers`로 `StatusChange`를 채우고, 03은 지정 → 과제 배정 → `setWorkStatus` 순서로 부름(1.1의 13 · 14번, 가이드라인 5.4) |
