# 1단계 메모 — 팀원 A

1단계(11/28 ~ 11/30 18시) 동안 공유할 내용은 **이 파일에만** 적습니다. 다른 사람의 메모 파일은 고치지 않습니다.
통합 때 팀장이 읽고 반영합니다(가이드라인 7.2 · 8.6). 18시에 브랜치를 올리기 전에 "못 끝낸 항목"을 꼭 채웁니다.

## 끝낸 항목

- **A10** 엔티티 10개(`have.work.model`) · 저장 대응 10개 · `WorkRepository` · `RevisionRepository`(`have.persistence.work`). 대응의 열 · 기본 키 · 자동 번호가 `db/schema`와 같은지 `WorkMappingSchemaTest`로 확인
- **A9** `StorageFileStore`(`have.file-store.path` 폴더)
- **A8** `getReviewTarget` · `getVersionHash` — `ReviewTarget` 12개 필드를 모두 채움. `currentFileHash`는 저장된 파일을 다시 읽어 계산
- **A7** `WorkStatusSubject.setWorkStatus` — 상태 다이어그램 ①의 전이표, 잠금 번호 + 1, `StatusChange`(작성자 = `WORK.owner_id`, 검토자 · 최종 승인자 = `getMembers`), 옵서버 호출, 동기화
- **A17** `createRevision`
- **A2** `createWork`, **A4** `uploadVersion`(서비스 이름은 설계서대로 `VersionService.createVersion`), **A3** `addContribution`, **A5** `addEvidence`
- **A6** `getWorks` · `getWork`
- **A16** `GET /api/versions/{versionId}/file`
- **A13** 1단계 몫 — 테스트 77개(서비스마다 정상 · 예외, 진입점은 `@WebMvcTest` + `@MockitoBean`, 서버 전체를 띄우는 `WorkFlowTest`, 대응과 스키마를 맞춰 보는 `WorkMappingSchemaTest`). 기존 17개를 포함해 `gradlew test` 94개 통과(Linux, Windows 모두)

## 못 끝낸 항목

1단계 항목은 모두 끝냈습니다. 아래 한 곳만 2단계로 넘깁니다.

| 항목 | 어디까지 했나 | 남은 일 |
| --- | --- | --- |
| Version 응답의 `revisionRound`(docs/api.md 2.2) | 항상 `null`로 줌. `VersionService.getVersionDetail`에 `// TODO(통합)` | `REVISION`에는 버전을 가리키는 열이 없어(`review_id` · `case_id`만 있음) 03 · 04의 데이터 없이는 버전의 회차를 찾을 수 없음. 2단계 A14에서 B · C와 찾는 방법을 정한 뒤 채움(가이드라인 4.4의 A14 (가)와 같은 문제) |

## 공용 파일 변경 요청

| 파일 | 바꿀 내용 | 이유 | 영향받는 사람 |
| --- | --- | --- | --- |
| `README.md` · 가이드라인 3.3 · `AGENTS.md` 6절 | Windows에서 레포가 한글이 든 경로에 있으면 `subst H: "<레포 폴더>"`로 드라이브를 만들고 `H:\have-project\have-server`에서 `gradlew.bat`을 실행하라는 안내 추가 | 한글 경로(예: `바탕 화면\소프트웨어공학\팀플`)에서는 Gradle 테스트 실행기가 경로를 읽지 못해 **모든 테스트가 `ClassNotFoundException`으로 실패**함(11/30 A의 PC에서 확인, 코드와 무관). `bootRun`도 같은 문제가 생길 수 있음 | 전원 |
| `docs/api.md` 1절 오류 문장 표 | 409 "지금 상태에서는 할 수 없는 일이에요. 화면을 새로 고쳐 주세요." 추가 | 상태 다이어그램 ①에 없는 전이를 `setWorkStatus`가 막을 때의 문장. 각 서비스가 자기 가드(예: "검토가 시작되기 전에만…")를 먼저 검사하면 화면에는 그 문장이 나가고, 이것은 마지막 안전장치임 | B · C |
| `docs/api.md` 4.2 | "버전이 없는 작업은 목록 맨 앞(방금 만든 작업)", "`status=DRAFT`는 버전이 없는 작업" 추가 | 문서에 정렬 위치가 없었음 | A(화면) |
| `docs/api.md` 4.3 | "`aiDisclosureDraft`는 버전이 생기기 전에만 싣고, 버전이 생기면 `null`" 명시 | 예시는 그렇게 되어 있으나 규칙이 적혀 있지 않았음 | A(화면) |
| `docs/api.md` 2.2 | "`revisionRound`는 2단계 A14 전까지 `null`" 추가 | 위 "못 끝낸 항목" | B · C(화면) |
| `ApiExceptionHandler`(have.common) | `MethodArgumentTypeMismatchException`(예: `/api/works/abc`)을 400으로 | 지금은 `Exception` 처리기로 가서 500이 됨 | D |

## 설계 변경 기록 후보

| 무엇을 추가 · 변경 | 이유 | 고쳐야 할 산출물 |
| --- | --- | --- |
| `WorkRepository.getByMember(userId, filter)` 대신 서비스가 `IAuthorization.getWorkIds`로 작업 ID를 얻고 `WorkRepository.getWorks(workIds)`로 읽음 | 구성원 정보(`WORK_MEMBER`)는 01의 테이블이라 02의 Repository가 읽을 수 없음 | 클래스 v3 ⑯ WorkRepository |
| `WorkRepository`에 업무 질의 추가: `getWork` · `getVersions` · `getLatestVersion` · `saveVersion` · `deleteVersion` · `getDisclosure` · `getTools` · `saveDisclosure` · `getContributions` · `getNextRecordId` · `saveContribution` · `getEvidences` · `saveEvidence` · `saveEvidenceLink`. `RevisionRepository`에 `getRevision` · `getByReview` · `getByCase` · `getBySubmittedVersion` · `getDraftFiles` · `saveDraftFile` · `getFeedbackResponse` · `saveFeedbackResponse` | 설계서에는 `getByMember` · `getVersion`만 있고 RevisionRepository는 오퍼레이션이 없음 | 클래스 v3 ⑯ |
| `StorageFileStore`는 외부 저장소(`IStorageAPI` · `bucket`) 대신 서버의 로컬 폴더(`have.file-store.path`)를 씀. 디스크에는 키의 구간마다 URL 인코딩한 이름으로 둠 | 시연 환경에 외부 저장소가 없음. 한글 · 공백이 든 파일 이름이 운영체제마다 다르게 다뤄지지 않게 | 클래스 v3 ㉖, 배치 다이어그램 |
| 파일 키: 결과물 `w{작업 ID}/v{버전 번호}/{원래 이름}`, 근거 파일 `w{작업 ID}/v{버전 번호}/evidence/{임의 값}/{원래 이름}` | 열린 항목 3의 결정(마지막 구간이 원래 이름)을 구체화. 파일을 먼저 저장하고 버전을 나중에 저장하므로 버전 ID 대신 버전 번호를 씀 | DB 문서 `file_uri` · `uri` 설명 |
| 새 버전은 `DRAFT`로 저장한 뒤 `setWorkStatus`가 첫 상태로 옮김. `DRAFT → SUBMITTED`는 첫 버전이거나 직전 버전이 `APPROVED`일 때, `DRAFT → CHALLENGE_PENDING · REVIEW_PENDING`은 직전 버전이 `REVISION_REQUIRED`일 때(재제출)만 허용 | `setWorkStatus(workId, status)`는 "작업의 현재 버전"을 바꾸므로, 새 버전의 첫 상태(상태 ①의 시작 선택점 C0와 `DRAFT → SUBMITTED`)를 같은 연산으로 표현하려면 새 버전이 먼저 있어야 함. 이때 `StatusChange.isNewVersion()`이 true, `getFrom()`은 null | 상태 ①의 노트 |
| `StatusChange`의 행위자(`actorId`)는 `IAuthorization.getCurrentUser()`로 얻음 | `setWorkStatus`에 행위자 매개변수가 없음(인터페이스 고정) | 클래스 v3 WorkStatusSubject 설명 |
| `VersionService.createVersion(ownerId, workId, fileName, file, request)` — 설계서의 `createVersion(ownerId, workId, file)`에 파일 이름과 요청 본문(해시 · 변경 사유 · AI 신고)을 더함. `VersionService.getVersionDetail(versionId)`(응답 조립)과 `getVersionFile(userId, versionId)`(A16) 추가 | 파일 이름은 키에, 변경 사유와 AI 신고는 버전 행에 필요 | 클래스 v3 서비스 VersionService |
| `EvidenceService.addEvidence`가 유형에 따라 `addWebSource`(WEB_SOURCE · REFERENCE · PROMPT_LOG) · `addSupportFile`(SUPPORT_FILE)로 나눔. 진입점은 `EvidenceController.addEvidence` 하나 | 주소가 `POST /api/versions/{id}/evidences` 하나(docs/api.md 4.6) | 클래스 v3 서비스 EvidenceService · EvidenceController |
| `model.js`에 없어 새로 만든 문장 | 아래 "통합 때 알릴 점" 5번 | HCI 문구 목록 |

## 통합 때 알릴 점

1. **B — A가 부르는 `IAuthorization`**
   - `getCurrentUser()`: 모든 진입점과 `WorkStatusSubject`(행위자)
   - `isAuthorized(userId, workId, EDIT_WORK)`: 버전 등록 · 기여 · 근거
   - `isAuthorized(…, VIEW)`: 작업 상세 · 파일 내려받기
   - `addMember(workId, ownerId, AUTHOR)`: 작업 생성
   - `getMembers(workId, AUTHOR · REVIEWER · APPROVER)`: 작성자 이름, 지정 검토자 · 최종 승인자
   - `getMemberRole`: `myRoles`
   - `getWorkIds(userId, null 또는 역할)`: 작업 목록

   작업 생성 응답의 작성자 이름은 `addMember` 직후 같은 트랜잭션에서 `getMembers(…, AUTHOR)`로 찾습니다. 못 찾으면 이름이 `null`입니다.
2. **D — `AuditLogObserver`가 받는 `StatusChange`**
   - 버전 등록: `isNewVersion() = true`, `getFrom() = null`, `getTo() = SUBMITTED`, `getPreviousVersionId()`(v1이면 null)
   - `getReason()`: v1은 파일 이름, v2부터는 변경 사유입니다(1.1.0 `model.js`의 `UPLOAD_VERSION` 기록과 같음).
   - 서비스가 직접 남기는 이력은 `CREATE_WORK`(`AuditPayload.none()`)와 `ADD_CONTRIBUTION`(`AuditPayload.of(버전 번호)`)뿐입니다.
3. **D — 트랜잭션.**
   - stub 프로필에는 `TransactionManager`가 없어서 `@Transactional`이 적용되지 않습니다(프록시가 생기지 않음, 오류 없음). jdbc 프로필에서는 적용됩니다.
   - 버전 등록은 트랜잭션이 롤백되면 저장한 파일을 지우도록 등록해 둡니다(`TransactionSynchronization`). stub에서는 `catch`에서 지웁니다.
4. **B · C — `IWorkVersion`**
   - `setWorkStatus`는 전이표에 없으면 409(위 공용 파일 변경 요청의 문장)를 냅니다. 화면에 보일 구체적인 문장은 각 서비스가 먼저 검사해 주세요.
   - `createRevision`
     - `reviewId` · `caseId`가 둘 다 있거나 둘 다 없으면 400
     - 버전이 `REVIEW_PENDING` · `IN_REVIEW` · `APPROVAL_PENDING`이 아니면 409
     - 같은 검토 회차 · 승인 건으로 두 번 만들면 409
   - `getReviewTarget`: 저장된 파일이 없어졌으면 `currentFileHash`가 `null`이라 `fileHash`와 다릅니다(위·변조로 판정).
5. **화면(A11 · A12 · A15)과 B · C · D — 새로 만든 문장.** `model.js`에 없던 것입니다.
   - 400
     - "AI 사용 여부를 선택해 주세요."
     - "AI 사용 방식을 100자 이내로 골라 주세요."
     - "AI 기여 내용을 2,000자 이내로 입력해 주세요."
     - "근거자료 N의 주소를 2,000자 이내로 입력해 주세요."
     - "근거자료 N의 파일은 20 MB 이하로 선택해 주세요."
     - "역할은 AUTHOR · REVIEWER · APPROVER 중 하나예요."
     - "상태 조건을 확인해 주세요."
     - "수정 회차는 검토 회차와 승인 건 중 하나로만 만들 수 있어요."
   - 403
     - "작성자만 결과물을 등록할 수 있어요."
     - "작성자만 기여 기록을 남길 수 있어요."
     - "작성자만 근거자료를 더할 수 있어요."
     - "이 작업의 구성원만 볼 수 있어요."
     - "이 작업의 구성원만 파일을 열 수 있어요."
   - 404
     - "작업을 찾을 수 없어요."
     - "결과물 버전을 찾을 수 없어요."
     - "결과물 파일을 찾을 수 없어요."
   - 409
     - "승인된 버전에는 기여 기록을 더할 수 없어요."
     - "검토 중이거나 승인 대기인 버전만 수정을 요청할 수 있어요."
     - "이미 수정 회차가 열려 있어요."

   "기여 기록 N" · "근거자료 N"의 N은 그 버전에 새로 붙을 순번입니다.
6. **`TODO(통합)` 한 곳**: `VersionService.getVersionDetail`의 `revisionRound`(위 "못 끝낸 항목").
7. **테스트.**
   - `WorkFlowTest`는 서버 전체를 띄워 작업 생성 → 버전 등록 → 기여 → 근거 → 조회 → 내려받기 → `IWorkVersion` 호출까지 확인합니다. 1단계라 `IAuthorization` · `IAuditLog`를 `@MockitoBean`으로 대신합니다.
   - 통합 뒤에는 B · D의 진짜 구현으로 같은 흐름을 한 번 더 돌려야 합니다.
   - 테스트에서 02의 대응 10개가 필요하면 `have.persistence.work.WorkMappings.getAll()`을 쓰면 됩니다.
8. **Windows 한글 경로.** 위 공용 파일 변경 요청의 첫 줄입니다. 통합 전에 각자 `gradlew.bat test`가 도는지 확인해야 합니다.
