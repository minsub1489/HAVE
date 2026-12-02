# HAVE 최종 발표 테스트 실행 결과 보고서

기준일: 2026-12-01 (기준선 `2152e49`) · **2026-12-02 결함 수정·재검증 반영** · 실행 프로필: **`stub` 및 `jdbc` (PostgreSQL 16.16) 양쪽 완료** · 근거 문서: [test-handoff.md](test-handoff.md)

---

## 1. 실행 환경 및 전체 요약

### 1.1 테스트 환경

| 항목 | 값 |
| --- | --- |
| 실행 일시 | 2026-12-01 11:14 ~ 12:24 KST (UTC `2026-12-01T02:14Z ~ 03:24Z`) |
| Git 브랜치 · 커밋 | `main` · `2152e49` |
| OS / CPU / RAM | Windows 11 Home (10.0.26300) · AMD Ryzen 7 9800X3D (8C/16T) · 31.2 GB |
| JDK / Node.js / DB | Eclipse Temurin OpenJDK `21.0.13.1+2-LTS` · Node.js `v26.13.1` · **PostgreSQL `16.16`** (로컬 격리 포터블 인스턴스) |
| 서버 실행 프로필 | `stub` (격리 디렉터리 `.have-data/test-run-20261201/`) 및 **`jdbc`** (격리 디렉터리 `.have-data/test-jdbc-20261201/`, `have_init`/`have_app`/`have_runtime` 권한 분리) |
| DB 권한 분리 확인 (`have_app`) | `have.audit_event`: `INSERT=true`, `UPDATE=false`, `DELETE=false`, `TRUNCATE=false` (`D-postgresql.md` 기준 일치) |
| 부하 생성기 배치 | 서버·DB와 동일 PC에서 실행 (CPU·메모리 공유 조건) |
| 화면 확인 범위 | 안티그래비티 내장 브라우저로 공개 검증 페이지 **S1 · S7 · S13** 실제 렌더링·파일 업로드·오프라인 동작 검증 완료 (단, `chrome://extensions` 전용 팝업·배지는 실제 Chrome 수동 확인 항목으로 남김) |

### 1.2 전체 실행 집계

| 테스트 범위 | 프로필 | 결과 | 비고 · 근거 |
| --- | --- | --- | --- |
| 서버 JUnit (`.\gradlew.bat test --rerun-tasks`) | `stub` + **`PostgreSQL 16`** | **336 / 336 통과** (12/01 기준선 333 + 12/02 보강 3, 실패 0, **건너뜀 0**) | `HAVE_D3_TEST_DB_*` 설정으로 PostgreSQL 연동 테스트 10개 포함 전수 통과 · [HTML 보고서](../have-server/build/reports/tests/test/index.html) |
| 확장 프로그램·공개 검증 JS (`node --test`) | 단위 | **80 / 80 통과** | `have-chrome-extension/tests/*.test.js`, `have-server/src/test/js/*.test.js` |
| REST 통합 시나리오 (`tools/scenario-check.mjs`) | `stub` | **144 / 144 통과** (12/01) | S1~S12 전 항목 통과 · [stub 로그](../.have-data/test-run-20261201/scenario-check.log) |
| REST 통합 시나리오 (`tools/scenario-check.mjs`) | **`jdbc`** | **144 / 144 통과** (12/02 재검증) | S1~S12 전 항목 통과 |
| 상태·퍼포먼스·스트레스·동시성 (`tools/perf-stress-driver.mjs`) | `stub` / **`jdbc`** | **양 프로필 전 항목 실측 완료** | 12/01 기준선 대비 12/02 `jdbc` 재검증에서 50~800 req/s 오류율 **0%**, `RECOVERY` p95 **`2.9541초 → 0.0042초` (`4.17ms`)** 개선, 부하 후 해시 체인 `23,612건 valid: true` (11절) |
| S12 DB 직접 변조 해시 사슬 감지 | **`jdbc`** | **통과 (`valid: true → false`)** | `have_init`으로 `audit_event` 1행(`#18972`) 수정 시 `brokenEventId: 18972` 감지 |
| 공개 검증 페이지 브라우저 UI 검증 | `stub` / `jdbc` → 오프라인 | **S1 · S7 · S8(404) · S13 · 번호 조회 통과** | S1 파일 일치, S7 철회+후속 버전, S8 잘못된 토큰 404, 증명서 번호 비노출 조회(12/02), S13 서버 종료 `"확인 불가"` |

---

## 2. 화이트박스 단위 테스트 케이스 표

모든 케이스는 2026-12-01 `2152e49`에서 `.\gradlew.bat test --rerun-tasks`로 직접 실행하여 통과를 확인했다 (`ResubmitTest` 14/14, `ApprovalFlowTest` 13/13, `VerificationControllerTest` 3/3).

| ID | 대상 클래스·함수 및 분기 | 사전 조건 | 입력 변수 및 실제 값 | 기대 결과 | 실제 결과 | 통과 여부 및 JUnit 근거 |
| --- | --- | --- | --- | --- | --- | --- |
| **WB-01A** | `RevisionService.resubmit` (`changed = isBasisChanged(...)` → `false` 분기) · [RevisionService.java](../have-server/src/main/java/have/work/service/RevisionService.java#L142-L220) | `workId`의 최신 버전 `v1`(`versionNo=1`, `status=REVISION_REQUIRED`, `fileHash=sha256("%PDF-1.7 v1")`, `revision=7`), AI 신고(`noAiUsed=false`, `usageScope="초안 작성"`, `ChatGPT`), 근거 2건(`webId` `https://example.com/a`, `fileId` `CSV="a,b"`), `Revision(reviewId=31L, state=OPEN, dueDate=2026-12-02)`, 보완 항목 `9L`, `10L` | `ownerId=1L`, `file=VersionFile("보고서.pdf", "%PDF-1.7 v2")`, `request.fileHash=null`, `changeNote=" 3장 2절의 출처를 보완했어요. "`, `response=""`, `responses=[FeedbackAnswer(9L, true, " 출처를 더했어요. "), FeedbackAnswer(10L, false, "수치는 맞아요.")]`, **`basis=null`**, `evidenceFiles=[]` | `changed=false`, `v2.versionNo=2`, `v2.status=REVIEW_PENDING`, `v1.status=REVISION_REQUIRED` 유지, v1의 신고·근거(`webId, fileId`)·기여 이어받음, `round.state=SUBMITTED`, `StatusChange.isNewVersion=true`, `isResubmission=true` | 기대와 동일 (`basisChanged=false`, `v2=REVIEW_PENDING`, `v1=REVISION_REQUIRED`, `reason="v1 피드백 2건 답변 · 3장 2절의 출처를 보완했어요."`) | **통과** · [`ResubmitTest`](../have-server/src/test/java/have/work/service/ResubmitTest.java#L136-L165) |
| **WB-01B** | `RevisionService.resubmit` (`changed = isBasisChanged(...)` → `true` 분기) · [RevisionService.java](../have-server/src/main/java/have/work/service/RevisionService.java#L178-L220) | WB-01A와 동일한 `v1`(`REVISION_REQUIRED`) 및 근거 2건 | WB-01A와 동일한 `file`, `changeNote`, `responses` + **`basis=Basis(DisclosureRequest(false, "초안 작성", [ChatGPT]), [EvidenceInput(webId), EvidenceInput(null, "WEB_SOURCE", " 새 문서 ", " https://example.com/b ", null), EvidenceInput(null, "SUPPORT_FILE", "보완 실험", null, sha256("c,d").toUpperCase())])`**, `evidenceFiles=[VersionFile("b.csv", "c,d")]` | `changed=true`, `v2.status=CHALLENGE_PENDING`, 새 근거 포함 3건(`"문서"`, `"새 문서"`, `"보완 실험"`) 저장, `fileStore.files.size=2`, `v1` 근거 2건 보존, 사유 끝 `" · 근거 변경 → 이해 확인 다시"` | 기대와 동일 (`basisChanged=true`, `v2=CHALLENGE_PENDING`, `v1` 근거 2건 보존, `fileStore` 2건) | **통과** · [`ResubmitTest`](../have-server/src/test/java/have/work/service/ResubmitTest.java#L176-L191) |
| **WB-02A** | `ApprovalService.approve` (낙관적 잠금 불일치 `target.getRevision() != expectedRevision` 분기) · [ApprovalService.java](../have-server/src/main/java/have/approval/ApprovalService.java#L100-L102) | 지정 승인자 `APPROVER(id=4, "박서연")`, `WORK_ID=12L`, `VERSION_ID=21L`, `status=APPROVAL_PENDING`, 현재 잠금 번호 `revision=5`, `ApprovalCase(state=PENDING)` | `caseId=pending.getCaseId()`, `key="0192bf6a-7a5d-719a-bf7e-bfc1a1de7ef0"`, **`expectedRevision=4`** | `ApiException` **409 Conflict** 발생, 승인 레코드 미생성 (`approvalRepository.getApprovalByCase(caseId) == null`) | 기대와 동일 (409 반환, 승인 미생성 확인) | **통과** · [`ApprovalFlowTest`](../have-server/src/test/java/have/approval/ApprovalFlowTest.java#L159-L177) |
| **WB-02B** | `ApprovalService.approve` (정상 승인 경로) · [ApprovalService.java](../have-server/src/main/java/have/approval/ApprovalService.java#L103-L122) | WB-02A와 동일 (`revision=5`, 5개 승인 조건 모두 충족) | `caseId=pending.getCaseId()`, `key="0192bf6a-7a5d-719a-bf7e-bfc1a1de7ef0"`, **`expectedRevision=5`** | `state=APPROVED`, `revision=6`, 승인자 `"박서연"`, 증명서 `signingState=PENDING`, `pendingIssues=[approvalId]`, `work.setWorkStatus(WORK_ID, APPROVED)` 1회 호출 | 기대와 동일 (`APPROVED`, `revision=6`, `signingState=PENDING`, `setWorkStatus` 1회) | **통과** · [`ApprovalFlowTest`](../have-server/src/test/java/have/approval/ApprovalFlowTest.java#L137-L156) |
| **WB-02C** | `ApprovalService.approve` (멱등 재전송 분기 `L94` vs 다른 키 충돌 분기 `L97`) · [ApprovalService.java](../have-server/src/main/java/have/approval/ApprovalService.java#L94-L99) | WB-02B로 승인 완료된 `caseId`(`state=APPROVED`, `decisionKey=KEY`) | ① 동일 키 재전송: `(caseId, KEY, 5)`<br>② 다른 UUID 키: `(caseId, "28bb5a0a-259d-4d69-97a2-cab729af0211", 6)` | ① 기존 `ApprovalCaseResponse`(동일 `approvalId`, `certificateId`) 반환, 중복 저장 없음<br>② **409 Conflict**<br>③ `work.setWorkStatus(WORK_ID, APPROVED)` 누적 호출 횟수 **1회** | 기대와 동일 (동일 키 재귀 비교 일치, 다른 키 409, `verify(work, times(1))` 통과) | **통과** · [`ApprovalFlowTest`](../have-server/src/test/java/have/approval/ApprovalFlowTest.java#L149-L155) |
| **WB-03A** | `VerificationService.verify` (`sentHash == null` → `NOT_CHECKED` 분기) · [VerificationService.java](../have-server/src/main/java/have/verification/VerificationService.java#L82-L85) | 유효한 공유 토큰 `share.getToken()` 및 발급 완료 증명서 | `token=share.getToken()`, **`fileHash=null`** | `file=FileVerdict.NOT_CHECKED`, 서명·승인 효력은 독립 판정 유지, `AuditAction.VERIFY` 기록 | 기대와 동일 (`NOT_CHECKED`; 정상 `PASS/VALID` 조합은 REST S1 및 브라우저 검증에서도 확인) | **통과** · [`ApprovalFlowTest`](../have-server/src/test/java/have/approval/ApprovalFlowTest.java#L228-L231) · REST S1 |
| **WB-03B** | `VerificationService.verify` (`sentHash.equalsIgnoreCase(approvedHash)` → `MATCH` 분기) · [VerificationService.java](../have-server/src/main/java/have/verification/VerificationService.java#L86) | 유효한 공유 토큰, 발급 완료 증명서(`FILE_HASH=sha256("PDF 내용")`) | `token=share.getToken()`, **`fileHash=FILE_HASH.toUpperCase()`** | `file=FileVerdict.MATCH`, `signature=SignatureVerdict.PASS` (대소문자 무시 일치), `AuditAction.VERIFY` 기록 | 기대와 동일 (`MATCH`, `PASS`, `REVOKED` 분리 판정 확인) | **통과** · [`ApprovalFlowTest`](../have-server/src/test/java/have/approval/ApprovalFlowTest.java#L212-L218) |
| **WB-03C** | `VerificationService.verify` (`!sentHash.equalsIgnoreCase(approvedHash)` → `DIFFERENT` 분기) · [VerificationService.java](../have-server/src/main/java/have/verification/VerificationService.java#L86) | 유효한 공유 토큰, 발급 완료 증명서 | `token=share.getToken()`, **`fileHash="0".repeat(64)`** | `file=FileVerdict.DIFFERENT`, 서명·효력 판정 유지 | 기대와 동일 (`DIFFERENT`, 정상 서명/효력 유지 조합은 REST S1에서도 확인) | **통과** · [`ApprovalFlowTest`](../have-server/src/test/java/have/approval/ApprovalFlowTest.java#L232) · REST S1 |
| **WB-03D** | `VerificationService.verify` (해시 형식 정규식 `[0-9a-fA-F]{64}` 불일치 분기) · [VerificationService.java](../have-server/src/main/java/have/verification/VerificationService.java#L56-L58) | 유효한 공유 토큰, 발급 완료 증명서 | `token=share.getToken()`, **`fileHash="abc"`** | `ApiException` **400 Bad Request** (`"파일 해시는 SHA-256 형식(16진수 64자)으로 보내 주세요."`) | 기대와 동일 (400 발생) | **통과** · [`ApprovalFlowTest`](../have-server/src/test/java/have/approval/ApprovalFlowTest.java#L433) |
| **WB-03E** | `VerificationController.verify` (진입점 분기: `serial` 단독 vs `token`·`serial` 동시) · [VerificationController.java](../have-server/src/main/java/have/verification/VerificationController.java#L28-L33) | `@WebMvcTest(VerificationController.class)`, `VerificationService` Mockito 대역 | ① `{"serial":"HAVE-2612-9F3A1C"}`<br>② `{"token":"3f9c...1a3d","serial":"HAVE-2612-9F3A1C"}` | ① `verifyBySerial` 호출(`verify` 미호출), 200, `file="NOT_CHECKED"`<br>② **400 Bad Request** (`"공유 토큰과 증명서 번호 중 하나만 보내 주세요."`) | 기대와 동일 (두 분기 모두 통과) | **통과** · [`VerificationControllerTest`](../have-server/src/test/java/have/verification/VerificationControllerTest.java#L68-L78) |

---

## 3. 변수·경계값·`null` 처리 및 코딩 표준 검사표

기준: [HAVE_최종_개발_가이드라인.md 8.2 코딩 표준](../HAVE_최종_개발_가이드라인.md#82-코딩-표준-ch10), [8.4 코드 검사](../HAVE_최종_개발_가이드라인.md#84-코드-검사-ch11), [AGENTS.md](../AGENTS.md)

### 3.1 주요 변수 역할·타입·초기화·경계값·`null` 처리 점검

| 대상 | 변수명 · 타입 | 역할 및 초기화 | 경계값 · `null` 처리 관찰 | 판정 |
| --- | --- | --- | --- | --- |
| `RevisionService.resubmit` | `form` (`ResubmitRequest`) | 요청 본문 정규화 (`request == null ? new ResubmitRequest() : request`) | `request == null` 시 빈 객체로 초기화해 NPE 방지 (`L143`) | 양호 |
| `RevisionService.resubmit` | `file` (`VersionFile`), `name` (`String`), `content` (`byte[]`) | 업로드 PDF 이름·바이트 추출 | `file == null` 시 `null` 전달 후 `VersionService.isValidFile`에서 400 처리 (`L156-L158`) | 양호 |
| `RevisionService.resubmit` | `changeNote` (`String`), `REASON_MAX = 2000` (`int`) | 변경 요약 및 감사 이력 사유 길이 제한 | `TextRules.isText(..., 2000)`로 공백/초과 차단 (`L166`), 이력 사유는 `REASON_MAX` 기준 말줄임(`…`) 절단 (`L369-L371`) | 양호 |
| `RevisionService.isAllResolved` | `answer` (`FeedbackAnswer`), `applied` (`Boolean`), `response` (`String`) | 보완 항목별 반영 여부·답변 확인 | `answer == null`, `applied == null`, 답변 공백 또는 1,000자 초과 모두 `false` 반환 (`L241`) | 양호 |
| `ApprovalService.approve` | `key` (`String`), `expectedRevision` (`int`) | 멱등 키 및 낙관적 잠금 번호 | `expectedRevision` 불일치 시 409 (`L100`). 단, `key.equals(approvalCase.getDecisionKey())` (`L94`)는 Controller에서 UUID 검증을 거치지만 서비스 단독 호출 시 `key == null`이면 NPE 가능성 있음 (방어적 `Objects.equals` 권장) | 주의 관찰 |
| `VerificationService.getResult` | `fileHash` (`String`), `payload` (`CertificatePayload`), `revocation` (`Revocation`) | 파일 해시 비교 및 서명/철회 결과 조립 | `fileHash == null` → `NOT_CHECKED`, 비-null 시 `[0-9a-fA-F]{64}` 검증 (`L56, L83`). `payload`/`details`/`revocation` 모두 삼항 연산자로 `null` 안전 처리 (`L67-L79`) | 양호 |

### 3.2 코딩 표준 검사표

| 규칙 | 대상 파일 · 줄 | 관찰 내용 | 준수 여부 (Ch11 분류) |
| --- | --- | --- | --- |
| 클래스·인터페이스 대문자 명사 / 상수 대문자 스네이크 | `RevisionService.java#L49-L63`, `ApprovalService.java#L43`, `VerificationService.java#L26`, `VerificationController.java#L14` | 클래스명·상수명(`REVISABLE`, `REASON_MAX`, `ZONE` 등) 모두 규칙 일치 | **준수** |
| 오퍼레이션 설계서 일치 및 `is`/`get`/`set` 명명 규칙 | `RevisionService.java#L97-L255`, `ApprovalService.java#L66-L234`, `VerificationService.java#L43-L53` | 공개 메서드(`resubmit`, `isAllResolved`, `isBasisChanged`, `approve`, `reject`, `revoke`, `verify`, `verifyBySerial`, `get...`) 모두 설계서·명명 규칙 일치 | **준수** |
| 클래스 Javadoc (용도 한 줄) | `RevisionService.java#L43-L47`, `ApprovalService.java#L41`, `VerificationService.java#L24`, `VerificationController.java#L12` | 4개 클래스 모두 역할·서브시스템·담당 주석 존재 | **준수** |
| 공개 메서드 Javadoc (역할 · 매개변수 · 반환값) | `ApprovalService.java#L66, #L84, #L199, #L214, #L224, #L229, #L234` | `getApprovalCase`, `approve`, `getApprovalResult`, `getCurrentValidity`, `getApprovedTarget`, `getRevocation`, `getPendingIssues`에 **메서드 Javadoc 누락** | **미준수** (`DC/M`, 경미) |
| 공개 메서드 Javadoc (역할 · 매개변수 · 반환값) | `ApprovalService.java#L125, #L156`, `VerificationService.java#L41, #L48`, `VerificationController.java#L22`, `RevisionService.java#L92-L140` | 메서드 목적 설명 주석은 있으나 표준 `@param`·`@return` 매개변수/반환값 명세 누락 | **부분 준수** (`DC/M`, 경미) |
| 중괄호 항상 사용 및 4칸 들여쓰기 | 위 4개 파일 전체 | 모든 제어문(`if`/`for`/`try`/`catch`)에 중괄호 사용, 4칸 들여쓰기 일관 유지 | **준수** |
| Java `record` 및 Lombok 미사용 | 위 4개 파일 및 내부 DTO `VerificationRequest` (`VerificationController.java#L37-L56`) | `record` 키워드 및 Lombok 애너테이션 미사용, 일반 클래스 + `get*` 접근자 사용 | **준수** |
| 상태 변경은 `setWorkStatus`로만 수행 | `RevisionService.java#L218`, `ApprovalService.java#L121, #L152` | 서비스가 `work_version.status`를 직접 수정하지 않고 `subject.setWorkStatus` / `work.setWorkStatus` 호출 | **준수** |

---

## 4. Test Driver 구성 및 실행 기록

| 구분 | 소스 위치 | 역할 (입력 준비 · 호출 · 단언/계측) | 재실행 명령 (작업 폴더: `have-project/`) |
| --- | --- | --- | --- |
| 단위·통합 JUnit Driver | [`ResubmitTest.java`](../have-server/src/test/java/have/work/service/ResubmitTest.java), [`ApprovalFlowTest.java`](../have-server/src/test/java/have/approval/ApprovalFlowTest.java), [`VerificationControllerTest.java`](../have-server/src/test/java/have/verification/VerificationControllerTest.java), [`DemoFlow.java`](../have-server/src/test/java/have/support/DemoFlow.java), `JdbcPersistencePostgresTest` | `@BeforeEach`와 `StubPersistence`/PostgreSQL·Mockito로 픽스처 준비, 대상 메서드 호출 후 반환값·예외·호출 횟수 단언 | `HAVE_D3_TEST_DB_*` 설정 후 `Push-Location have-server; .\gradlew.bat test --rerun-tasks --console=plain; Pop-Location` |
| 기존 REST Test Driver (재사용) | [`tools/scenario-check.mjs`](../tools/scenario-check.mjs), [`tools/have-client.mjs`](../tools/have-client.mjs) | 시드 계정 로그인 → 실제 HTTP API 호출 → S1~S12 144개 기능·오류·이력·알림 단언 (`stub` 및 `jdbc` 모두 144/144 통과) | `node tools/scenario-check.mjs --base http://localhost:8080 --files <HAVE_FILE_DIR>` |
| 신규 계측·부하 Test Driver (이번 작성) | [`tools/perf-stress-driver.mjs`](../tools/perf-stress-driver.mjs) | `have-client.mjs` 재사용. 상태 전이 12건 상세 추적 + S1 단계별 소요 시간 + 일정 요청률(Constant RPS) 퍼포먼스/스트레스/회복 계측 + 동시 승인 10요청 무결성 검사 | `node tools/perf-stress-driver.mjs --base http://localhost:8080 --profile jdbc --files <HAVE_FILE_DIR> --out <OUT_JSON>` |

---

## 5. 시스템 테스트 1 — 상태 테스트 (업무 상태 전이 검증)

`stub` 및 `jdbc` 두 프로필 모두에서 12건의 상태 전이가 동일하게 기대 상태와 일치함을 확인했다. 아래 표는 `jdbc` (PostgreSQL 16, `2152e49`) 실측 기준이다 ([perf-stress-jdbc.json](../.have-data/test-jdbc-20261201/perf-stress-jdbc.json)).

### 5.1 REST 실측 상태 전이 표 (`jdbc` 프로필)

| 시나리오 | 객체 종류와 ID | 이전 상태 | 호출과 역할 | 예상 상태 | 실제 상태 | HTTP 결과 | 이력 · 알림 · 부수 효과 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| S1 | `WorkVersion #22` (v1) | 없음 (`DRAFT` 경유) | `POST /api/works/{id}/versions` (작성자) | `SUBMITTED` | `SUBMITTED` | `201` | `UPLOAD_VERSION` 이력 기록 |
| S1 | `WorkVersion #22` (v1) | `SUBMITTED` | `POST /api/versions/{id}/review-requests` (작성자) | `CHALLENGE_PENDING` | `CHALLENGE_PENDING` | `201` | `REQUEST_REVIEW` 이력, 검토자 `REVIEW_REQUESTED` 알림 확인 |
| S1 | `WorkVersion #22` (v1) | `CHALLENGE_PENDING` | `POST /api/review-requests/{id}/answers/submit` (작성자) | `REVIEW_PENDING` | `REVIEW_PENDING` | `200` | `SUBMIT_ANSWERS` 이력, 검토자 `ANSWERS_SUBMITTED` 알림 |
| S1 | `WorkVersion #22` (v1) | `REVIEW_PENDING` | `POST /api/review-requests/{id}/review/start` (검토자) | `IN_REVIEW` | `IN_REVIEW` | `200` | `START_REVIEW` 이력, `Review.state=IN_PROGRESS` |
| S1 | `WorkVersion #22` (v1) | `IN_REVIEW` | `POST /api/review-requests/{id}/review/submit` (검토자) | `APPROVAL_PENDING` | `APPROVAL_PENDING` | `200` | `PASS_REVIEW` 이력, 승인자 `APPROVAL_REQUESTED` 알림 |
| **S10 (금지 전이)** | `WorkVersion #22` / `ApprovalCase #9` | `APPROVAL_PENDING` / `PENDING` (`rev=5`) | `POST /api/approval-cases/9/approve` (승인자, `expectedRevision=4`) | 거절(`409`) · 상태 유지 | `APPROVAL_PENDING` / `PENDING` (`rev=5`) | **`409`** | 승인 미생성(`approval=null`), 오류 `"다른 창에서 이 버전이 바뀌었어요. 다시 열어 주세요."` |
| S1 | `WorkVersion #22` / `ApprovalCase #9` | `APPROVAL_PENDING` / `PENDING` | `POST /api/approval-cases/9/approve` (승인자, `expectedRevision=5`) | `APPROVED` / `APPROVED` | `APPROVED` / `APPROVED` | `200` | `APPROVE` 이력, `Certificate #8` 초기 `signingState=PENDING` |
| S1 (증명서) | `Certificate #8` | `PENDING` | `CertificateIssuer` 스케줄러 (비동기 서명) | `READY` | `READY` | `200` | `ISSUE_CERTIFICATE` 이력, 작성자 `CERTIFICATE_ISSUED` 알림 확인 |
| S2 | `WorkVersion #23` (v1) | `IN_REVIEW` | `POST /api/review-requests/{id}/review/revision-request` (검토자) | `REVISION_REQUIRED` | `REVISION_REQUIRED` | `200` | `REQUEST_REVISION` 이력, `revisionRound=OPEN` |
| S2 (근거 유지) | `WorkVersion #24` (v2, `basisChanged=false`) | v1 `REVISION_REQUIRED` | `POST /api/works/{id}/resubmissions` (작성자, `basis=null`) | v2 `REVIEW_PENDING` (v1 유지) | v2 `REVIEW_PENDING` (v1 `REVISION_REQUIRED`) | `201` | `RESUBMIT` 이력, 검토자 `RESUBMITTED` 알림, v1 `revisionRound=SUBMITTED` |
| S3 (근거 변경) | `WorkVersion #26` (v2, `basisChanged=true`) | v1 `REVISION_REQUIRED` | `POST /api/works/{id}/resubmissions` (작성자, 새 `WEB_SOURCE` 추가) | v2 `CHALLENGE_PENDING` (v1 유지) | v2 `CHALLENGE_PENDING` (v1 `REVISION_REQUIRED`) | `201` | `RESUBMIT` 이력(`"근거 변경 → 이해 확인 다시"`), 답변 제출 전 검토자 미알림 |
| **S6 (파일 변조)** | `WorkVersion #27` / `Review #19` | `REVIEW_PENDING` / 없음 | `POST /api/review-requests/{id}/review/start` (검토자, 저장 PDF 변조) | 버전 `REVIEW_PENDING` 유지 / 검토 `HALTED` | 버전 `REVIEW_PENDING` / 검토 `HALTED` (`halted=true`) | `200` | 최신 이력 `HALT_REVIEW`, 메시지 `"등록된 파일의 해시가 등록 당시 값과 달라요."` |

### 5.2 보조 시나리오(S9 · S12 · 브라우저 S1/S7/S13) 확인

- **S9 (발급 실패 → 재시도 성공)**: [`IssueRetryFlowTest`](../have-server/src/test/java/have/certificate/IssueRetryFlowTest.java#L52) 통과 — 서명 실패 시 `FAILED` · `effect=VALID` · `status=APPROVED` 유지 후 재시도 시 `READY` 전환 및 이력 4건 확인.
- **S12 (PostgreSQL `audit_event` 1행 직접 변조 감지)**:
  - 격리 테스트 작업(`workId=24`)의 해시 사슬 조회 결과: 변조 전 `{"valid": true, "eventCount": 7, "brokenEventId": null}`
  - `have_init` 계정으로 `UPDATE have.audit_event SET reason = 'TAMPERED_REASON_S12_TEST' WHERE event_id = 18972;` 실행 후 재조회: **`{"valid": false, "eventCount": 7, "brokenEventId": 18972}`** ([jdbc-extras.json](../.have-data/test-jdbc-20261201/jdbc-extras.json))
- **내장 브라우저 공개 검증 페이지 UI 검증 (`http://localhost:8080/verify/index.html`)**:
  - **S1 정상 검증**: 페이지 로드 시 `승인 유효` · `최신 버전` · `서명 통과` · `파일 미확인` 표시 → 원본 PDF(`have-s1-valid.pdf`) 업로드 시 **`파일 일치`** (`파일 일치 · have-s1-valid.pdf`)로 갱신 확인.
  - **S7 승인 철회 + 후속 버전**: **`승인 철회`** (`원본 수식 오류 확인`) · **`후속 버전 v2 있음`** · **`서명 통과`**가 한 화면에 분리 표시됨을 확인.
  - **S13 서버 종료 상태**: S1 공개 검증 탭을 연 채로 `jdbc` 서버를 중지하고 PDF 검증을 실행(`net::ERR_CONNECTION_REFUSED`) → 안내 문구 `"서버에서 승인 기록을 확인할 수 없어요. 잠시 뒤 다시 시도해 주세요."`와 함께 **승인 효력 · 최신 버전 · 전자서명 · 파일 일치 4개 판정이 모두 `"확인 불가"`**로 표시됨을 확인(기존 긍정 판정이 남지 않음).

---

## 6. 시스템 테스트 2 — 퍼포먼스 테스트 (`stub` vs `jdbc` 비교)

### 6.1 S1 전체 흐름(End-to-End) 소요 시간

- **시작 지점**: `POST /api/works` 요청 시작 · **종료 지점**: `POST /api/public/verifications` 응답 본문 수신 완료 (`PASS`/`VALID`/`MATCH`)
- **폴링 간격**: 증명서 `PENDING → READY` 감지 `200 ms` (양 프로필 모두 10회 폴링)

| 항목 | `stub` 프로필 | **`jdbc` 프로필 (PostgreSQL 16)** |
| --- | ---: | ---: |
| 순수 동기 REST 9단계 합계 | `0.029초` (`29.32 ms`) | `0.058초` (`57.85 ms`) |
| 승인 응답 → 증명서 `READY` 감지 (`poll=200ms`, 10회) | `1.845초` (`1,845.14 ms`) | `1.862초` (`1,862.02 ms`) |
| **S1 전체 총 소요 시간** | **`1.874초`** (`1,874.46 ms`) | **`1.920초`** (`1,919.87 ms`) |

### 6.2 대표 API (`POST /api/public/verifications`) 퍼포먼스 측정

- **고정 조건**: 단일 작업(`workCount=1`, `workId=21`), 단일 활성 공유 토큰(`tokenCount=1`), 원본 SHA-256 `fileHash`, 일정 요청률(Constant RPS), 재시도 없음, 타임아웃 `5.0초`, 응답 `200` + `PASS/VALID/MATCH` 검증.
- **누적 `VERIFY` 감사 이력**: 워밍업 전 `1건` → 퍼포먼스 시작 전 `101건` → 2회 종료 후 `1,601건` (두 프로필 동일).

| 실행 ID | 프로필 | 시나리오 · 단계 | 목표 · 실제 부하 (req/s) | 측정 시간 (초) | 전송 · 성공 · 실패 건수 | 성공 처리량 (건/초) | p50 · p95 (초 / ms) | 오류율 (%) | 근거 로그 |
| --- | --- | --- | --- | ---: | --- | ---: | --- | ---: | --- |
| `WARMUP-STUB` | `stub` | 워밍업 (제외) | 20 / 20.17 | 4.958 | 100 / 100 / 0 | 20.17 | `0.0025초` (2.49ms) / `0.0034초` (3.42ms) | 0.00% | [stub JSON](../.have-data/test-run-20261201/perf-stress-result.json) |
| `PERF-STUB-1` | `stub` | 공개 검증 1차 | 50 / 50.02 | 14.995 | 750 / 750 / 0 | 50.02 | `0.0021초` (2.09ms) / `0.0027초` (2.68ms) | 0.00% | [stub JSON](../.have-data/test-run-20261201/perf-stress-result.json) |
| `PERF-STUB-2` | `stub` | 공개 검증 2차 | 50 / 50.02 | 14.994 | 750 / 750 / 0 | 50.02 | `0.0023초` (2.31ms) / `0.0031초` (3.08ms) | 0.00% | [stub JSON](../.have-data/test-run-20261201/perf-stress-result.json) |
| `WARMUP-JDBC` | **`jdbc`** | 워밍업 (제외) | 20 / 20.13 | 4.969 | 100 / 100 / 0 | 20.13 | `0.0042초` (4.25ms) / `0.0051초` (5.09ms) | 0.00% | [jdbc JSON](../.have-data/test-jdbc-20261201/perf-stress-jdbc.json) |
| **`PERF-JDBC-1`** | **`jdbc`** | 공개 검증 1차 | 50 / 50.03 | 14.991 | 750 / 750 / 0 | **50.03** | **`0.0042초`** (4.23ms) / **`0.0050초`** (5.04ms) | **0.00%** | [jdbc JSON](../.have-data/test-jdbc-20261201/perf-stress-jdbc.json) |
| **`PERF-JDBC-2`** | **`jdbc`** | 공개 검증 2차 | 50 / 50.05 | 14.986 | 750 / 750 / 0 | **50.05** | **`0.0050초`** (4.99ms) / **`0.0058초`** (5.84ms) | **0.00%** | [jdbc JSON](../.have-data/test-jdbc-20261201/perf-stress-jdbc.json) |

---

## 7. 시스템 테스트 3 — 스트레스 테스트 및 회복 검증 (`jdbc` 중심 · `stub` 비교)

- **단계 구성**: 50 → 100 → 200 → 400 → 600 → 800 req/s (각 10초, 타임아웃 5.0초, 재시도 없음) → 즉시 회복(50 req/s) → 대기열 해소 후 회복(50 req/s).

### 7.1 `jdbc` (PostgreSQL 16) 단계별 스트레스·회복 실측표

누적 `VERIFY` 감사 이력: 스트레스 시작 전 `1,601건` → 종료 후 `17,728건`.

| 실행 ID | 프로필 | 시나리오 · 단계 | 목표 · 실제 부하 (req/s) | 측정 시간 (초) | 전송 · 성공 · 실패 건수 (실패 유형) | 성공 처리량 (건/초) | p50 · p95 (초 / ms) | 오류율 (%) | 근거 로그 |
| --- | --- | --- | --- | ---: | --- | ---: | --- | ---: | --- |
| `STRESS-1` | `jdbc` | 1단계 기준 | 50 / 50.07 | 9.986 | 500 / 500 / 0 | 50.07 | `0.0058초` (5.77ms) / `0.0065초` (6.50ms) | 0.00% | [jdbc JSON](../.have-data/test-jdbc-20261201/perf-stress-jdbc.json) |
| `STRESS-2` | `jdbc` | 2단계 상승 | 100 / 100.02 | 9.998 | 1,000 / 1,000 / 0 | 100.02 | `0.0069초` (6.91ms) / `0.0113초` (11.27ms) | 0.00% | [jdbc JSON](../.have-data/test-jdbc-20261201/perf-stress-jdbc.json) |
| **`STRESS-3`** | `jdbc` | **3단계 (최초 저하 구간)** | 200 / 160.39 | 12.470 | 2,000 / 2,000 / 0 | **160.39** | **`0.5491초`** (549.09ms) / **`2.2233초`** (2,223.32ms) | **0.00%** | [jdbc JSON](../.have-data/test-jdbc-20261201/perf-stress-jdbc.json) |
| **`STRESS-4`** | `jdbc` | **4단계 (임계 초과)** | 400 / 266.61 | 15.003 | 4,000 / 867 / 3,133 (타임아웃 3,133) | 57.79 | `5.0028초` (5,002.79ms) / `5.0139초` (5,013.92ms) | **78.33%** | [jdbc JSON](../.have-data/test-jdbc-20261201/perf-stress-jdbc.json) |
| `STRESS-5` | `jdbc` | 5단계 (포화) | 600 / 399.73 | 15.010 | 6,000 / 0 / 6,000 (타임아웃 6,000) | 0.00 | `5.0054초` (5,005.36ms) / `5.0128초` (5,012.84ms) | 100.00% | [jdbc JSON](../.have-data/test-jdbc-20261201/perf-stress-jdbc.json) |
| `STRESS-6` | `jdbc` | 6단계 (포화·연결거부) | 800 / 536.11 | 14.922 | 8,000 / 0 / 8,000 (타임아웃 2,136, 연결오류 5,864) | 0.00 | `0.0026초` (즉시 연결오류) / `5.0082초` (5,008.19ms) | 100.00% | [jdbc JSON](../.have-data/test-jdbc-20261201/perf-stress-jdbc.json) |
| `RECOVERY-IMMED` | `jdbc` | 즉시 회복 (휴지 0초) | 50 / 33.35 | 14.993 | 500 / 0 / 500 (타임아웃 500) | 0.00 | `5.0080초` (5,007.98ms) / `5.0127초` (5,012.71ms) | 100.00% | [jdbc JSON](../.have-data/test-jdbc-20261201/perf-stress-jdbc.json) |
| **`RECOVERY-DRAINED`** | `jdbc` | **대기열 해소 후 회복** | 50 / 38.22 | 13.084 | **500 / 500 / 0** | **38.22** | **`1.5393초`** (1,539.28ms) / **`2.9541초`** (2,954.10ms) | **0.00%** | [jdbc-extras.json](../.have-data/test-jdbc-20261201/jdbc-extras.json) |

### 7.2 `stub` vs `jdbc` 스트레스 비교 요약 및 병목 원인 분석

| 비교 항목 | `stub` (메모리) | **`jdbc` (PostgreSQL 16)** |
| --- | --- | --- |
| 안정 처리 상한 (오류 0%, p95 < 0.02초) | **200 req/s** (p95 `0.0065초`) | **100 req/s** (p95 `0.0113초`) |
| 최초 지연 저하 구간 | **400 req/s** (p95 `1.1728초`, 오류 0%) | **200 req/s** (p95 `2.2233초`, 오류 0%) |
| 임계 초과(오류 급증) 구간 | **600 req/s** (타임아웃 `62.98%`) | **400 req/s** (타임아웃 `78.33%`) |
| 대기열 해소 후 50 req/s 회복 | **500/500 성공 (0% 오류)**, p95 `0.0120초` | **500/500 성공 (0% 오류)**, p95 `2.9541초` |
| 누적 `VERIFY` 감사 이력 | `23,136건` | `17,728건` |

- **핵심 병목 원인 (코드 수준 분석)**:
  - 두 프로필 모두 **무재기동 100% 정상 회복(오류율 0%)**을 확인했으나, 단일 작업에 `VERIFY` 이력이 1.7만~2.3만 건 누적된 뒤 회복 구간의 지연이 초기보다 커졌다(특히 `jdbc`에서 p95 `0.0065초 → 2.9541초`).
  - 이는 `AuditLogService.record()`가 직전 해시(`prevHash`)를 구할 때 `audit_event`에서 해당 `work_id`의 **전체 행을 조회해 정렬**하기 때문에 발생한다(`O(N)` 조회). 향후 `SELECT ... ORDER BY event_id DESC LIMIT 1` 쿼리로 개선하면 누적 행 수와 무관하게 `O(1)` 지연을 유지할 수 있다는 명확한 개선 근거를 확보했다.

---

## 8. 동시 승인 무결성 보조 검사 (`stub` vs `jdbc` 결정적 차이)

- **조건**: 새 `APPROVAL_PENDING` 작업 1건(`expectedRevision=5`)에 대해 동일 승인자·잠금 번호·`Idempotency-Key` UUID로 **10개 요청을 `Promise.all`로 동시 전송**.

| 측정 항목 | `stub` 프로필 (메모리) | **`jdbc` 프로필 (PostgreSQL `SERIALIZABLE`)** |
| --- | --- | --- |
| 총 소요 시간 | `86.05 ms` | **`31.97 ms`** |
| HTTP 상태 코드 분포 | `200`: 1건 · `400`: 6건 · `409`: 3건 | **`200`: 10건 (10/10 전원 성공)** |
| 고유 `approvalId` / `certificateId` 수 | **각 1건** (`[10]` / `[10]`) | **각 1건** (`[10]` / `[10]`) |
| `APPROVE` / `ISSUE_CERTIFICATE` 이력 수 | **각 1건** | **각 1건** |
| 최종 증명서 상태 | `READY` | `READY` |

- **결론**:
  - `stub`에서는 DB 트랜잭션 직렬화가 없어 중복 저장은 막았으나 동시 9건이 중간 상태를 읽어 `400`/`409`를 반환했다.
  - 반면 실제 운영 저장소인 **`jdbc`(PostgreSQL `SERIALIZABLE`)에서는 동시 10요청 전부가 `200 OK`로 동일한 단일 승인·증명서 ID를 반환하고, 감사 이력과 증명서도 정확히 1건만 생성되어 데이터 무결성과 멱등 응답 계약을 모두 완벽히 충족**했다.

---

## 9. 발표에 넣을 요약 (발표 구성안)

1. **핵심 분기와 화이트박스·코드 검사 (`main` `2152e49` 기준선 333/333 → 12/02 수정 후 JUnit 336/336 · JS 80/80, 건너뜀 0)**
   - 재제출(`RevisionService.resubmit`), 최종 승인(`ApprovalService.approve`), 공개 검증(`VerificationService.verify`·`VerificationController`)의 모든 분기와 입력 변수 값을 화이트박스 표로 검증.
   - 12/01 코드 검사에서 도출한 공개 메서드 Javadoc(`@param`/`@return`) 누락(`DC/M`)과 `ApprovalService` 멱등 키 `null` 방어(`LO/M`)를 12/02 수정·검증 완료.
2. **Test Driver와 상태 테스트 (`stub` 144/144 + `jdbc` 144/144 + 브라우저 S1·S7·S8·S13)**
   - `scenario-check.mjs` + `perf-stress-driver.mjs`로 S1 6단계와 증명서 `PENDING → READY`, S2/S3 재제출 분기, S6 파일 변조 시 `HALTED`, S10 잘못된 잠금 번호 `409` 상태 유지를 `stub`과 `jdbc` 양쪽에서 검증.
   - S12 PostgreSQL `audit_event` 1행 직접 변조 시 해시 사슬 경고(`brokenEventId=18972`) 및 내장 브라우저에서 S1(파일 일치·증명서 번호 비노출 조회)·S7(철회+v2)·S8(잘못된 토큰 404)·S13(서버 종료 시 `"확인 불가"`) 화면 검증 완료.
3. **성능·스트레스·동시성 실측과 개선 검증 (`jdbc` PostgreSQL 16 실측)**
   - **퍼포먼스**: S1 전체 `1.920초`(12/01) / **`1.723초`**(12/02, 대부분이 비동기 서명 대기 `1.649~1.862초`). 공개 검증 50 req/s 2회 반복에서 오류율 **`0.00%`**, p95 `0.0050~0.0058초`(12/01) → **`0.0036~0.0039초`**(12/02).
   - **스트레스 & 개선 전/후 비교**: 12/01 `jdbc` 기준선에서 `audit_event` 누적 조회 `O(N)` 병목으로 200 req/s에서 최초 지연 저하(p95 `2.2233초`), 400 req/s에서 타임아웃 `78.33%`, `RECOVERY` p95 `2.9541초`가 관찰됨 → 12/02 `getLatestByCondition`(`O(1)`) 적용 및 `VerificationService` `READ_COMMITTED` 수정 후 재측정에서 **50~800 req/s 전 구간 오류율 `0.00%`**(800 req/s 8,000/8,000 성공, p95 `0.0490초`), **`RECOVERY` p95 `2.9541초 → 0.0042초` (`4.17ms`)** 개선, 23,612건 부하 후 해시 체인 **`valid: true`** 실증.
   - **동시 승인 무결성**: PostgreSQL `SERIALIZABLE` 환경에서 동일 멱등 키 동시 10요청 **10/10 `200 OK` · 단일 승인/증명서/이력 1건** 검증 완료.

---

## 10. 다른 팀원 · AI 에이전트를 위한 재현 가이드 및 주의사항

### 10.1 환경 준비 및 Windows 주의사항

1. **JDK 21 필수 (`JAVA_HOME` 확인)**: Gradle 8.14.3은 JDK 25 이상에서 `Unsupported class file major version 69` 오류로 실패한다. PC에 여러 JDK가 설치돼 있다면 실행 세션에서 명시적으로 Temurin 21을 지정한다.
   ```powershell
   $jdk21 = (Get-ChildItem 'C:\Program Files\Eclipse Adoptium' -Directory | Where-Object { $_.Name -like 'jdk-21*' } | Select-Object -First 1).FullName
   $env:JAVA_HOME = $jdk21
   $env:PATH = "$jdk21\bin;$env:PATH"
   ```
2. **한글 경로 주의**: 저장소 경로에 한글이 포함되면 Windows에서 Gradle 테스트가 `ClassNotFoundException`으로 실패할 수 있다. 영문 경로에서 실행하거나 `subst H: "<저장소 경로>"`로 가상 드라이브를 연결한다.
3. **관리자 권한(UAC) 없이 PostgreSQL 16 실행하기**: `winget`의 GUI/MSI 설치가 UAC 대기에서 멈추는 경우, 공식 EnterpriseDB 포터블 바이너리 ZIP(`postgresql-16.x-windows-x64-binaries.zip`)을 `.have-data/pg16/`에 풀어 `initdb` → `postgres.exe -D <data> -h 127.0.0.1 -p 5432`로 무설치 실행할 수 있다. `.have-data/`는 `.gitignore`에 포함되어 있어 저장소를 오염시키지 않는다.
4. **Windows `psql -c` 한글 인코딩 주의**: 한국어 Windows PowerShell에서 `psql -c "..."`에 한글 문자열을 직접 넘기면 CP949로 전달되어 UTF-8 DB에서 `invalid byte sequence for encoding "UTF8"` 오류가 발생할 수 있다. SQL 파일(`-f`, UTF-8)을 사용하거나 ASCII 문자열을 사용한다.
5. **파일 저장소 격리 (`HAVE_FILE_DIR` · `--files`)**: S6 시나리오는 저장된 PDF를 임시로 변조했다가 되돌린다. 반드시 사용자 자료와 분리된 격리 폴더를 `HAVE_FILE_DIR`로 서버에 주고, Test Driver의 `--files` 인자도 동일한 경로로 맞춘다.

### 10.2 전체 재실행 명령 (작업 폴더: `have-project/`)

```powershell
# 1) PostgreSQL 연동 포함 JUnit 333개 전체 실행 (테스트 DB: have_test)
$env:HAVE_D3_TEST_DB_URL = 'jdbc:postgresql://127.0.0.1:5432/have_test'
$env:HAVE_D3_TEST_DB_USER = 'have_app'
$env:HAVE_D3_TEST_DB_PASSWORD = '<APP_PW>'
$env:HAVE_D3_TEST_DB_INIT_USER = 'have_init'
$env:HAVE_D3_TEST_DB_INIT_PASSWORD = '<INIT_PW>'
Push-Location have-server; .\gradlew.bat test --rerun-tasks --console=plain; Pop-Location

# 2) 확장 프로그램 · 공개 검증 JS 테스트 80개 실행
$jsTests = Get-ChildItem have-chrome-extension/tests/*.test.js, have-server/src/test/js/*.test.js | ForEach-Object FullName
node --test $jsTests

# 3) 별도 터미널에서 서버 기동 (stub 또는 jdbc + 격리된 HAVE_FILE_DIR / HAVE_SIGNING_KEY_DIR)
#    이후 REST 통합 시나리오(144개) 및 상태·퍼포먼스·스트레스·동시성 계측 실행
node tools/scenario-check.mjs --base http://localhost:8080 --files .have-data/test-jdbc/files
node tools/perf-stress-driver.mjs --base http://localhost:8080 --profile jdbc --files .have-data/test-jdbc/files --out .have-data/test-jdbc/perf-stress-jdbc.json
```

---

## 11. 팀 전달용 결함 · 개선 권고 및 잔여 확인 목록 (12/02 수정·재검증 반영)

| 구분 | 심각도 | 위치 / 대상 | 관찰 내용 | 조치 및 재검증 결과 |
| --- | --- | --- | --- | --- |
| 성능 병목 (`PF`) | 중간 | `AuditLogService.record` (`have.audit`), `HistoryRepository.getLatestByWork` | 직전 해시(`prevHash`) 조회 시 해당 `work_id`의 `audit_event` 전체 행을 읽어 정렬(`O(N)`). `VERIFY` 이력 1.7만 건 누적 시 `jdbc` 50 req/s 회복 구간 p95가 `2.9541초`로 증가 | **12/02 수정 완료**: `IPersistence.getLatestByCondition`(`ORDER BY event_id DESC LIMIT 1`) 도입. `jdbc` 재측정 결과 50~800 req/s 전 구간 오류율 **0%**(800 req/s p95 `49.03ms`), `RECOVERY` p95 **`2.9541초 → 0.0042초`** (`4.17ms`) 개선 |
| 동시성 무결성 (`LO/H`) | 높음 | `VerificationService.verify` · `verifyBySerial` | `@Transactional(isolation = Isolation.REPEATABLE_READ)` 스냅샷으로 인해 동시 공개 검증 시 직전 커밋된 `audit_event`가 가려져 해시 체인이 끊어질 위험 발견 | **12/02 수정 완료**: 기본 격리 수준(`READ_COMMITTED`)으로 전환. `JdbcPersistencePostgresTest` 동시성 테스트(10/10 통과) 및 23,612건 부하 직후 `GET /api/works/21/history/chain` **`valid: true`** 실증 |
| 문서·표준 (`DC/M`) | 경미 | `ApprovalService.java`, `VerificationService.java`, `RevisionService.java`, `AuditLogService.java` | 일부 공개 메서드 Javadoc 누락 및 `@param`/`@return` 명세 생략 | **12/02 수정 완료**: 4개 서비스 공개 메서드 한글 Javadoc 및 `@param`/`@return` 보강 |
| `null` 방어 (`LO/M`) | 경미 | `ApprovalService.java` (`approve` · `reject` · `revoke`) | 서비스 단독 호출 시 `key == null`이면 NPE 가능 | **12/02 수정 완료**: `requireKey` + `Objects.equals` 방어 추가 및 `ApprovalFlowTest` 400 반환 검증 완료 |
| 문서·UI 자산 (`DC/L`) | 경미 | `docs/api.md` 1절 표, `have-chrome-extension/icons/icon-*.png` | 위험 분석 미완료 응답 코드 표기(409 vs 400) 불일치, 확장 아이콘 5종 하단·헤더 손상 | **12/02 수정 완료**: `docs/api.md` `400` 통일, 아이콘 5종(`16/32/48/128/192px`) 재생성 및 정상 표시 확인 |
| 테스트 프로필 특성 | 참고 | `StubPersistence` (`stub` 프로필) | 동시 승인 10요청 시 `jdbc`(PostgreSQL `SERIALIZABLE`)는 10/10 `200 OK`를 반환하나, `stub`은 DB 직렬화가 없어 중복 저장은 막되 9건이 `400`/`409` 응답 | 동시성·트랜잭션 격리 검증은 `jdbc` 프로필을 기준으로 수행(12/02 재검증에서도 `jdbc` 10/10 `200 OK`, 단일 승인/이력 1건 유지) |
| 수동 화면 확인 | 잔여 | `have-chrome-extension/` (`chrome://extensions`) | 공개 검증 페이지(S1·S7·S13)는 내장 브라우저로 검증 완료했으나, Chrome 확장 프로그램 자체의 사이드 패널·팝업·배지 UI는 실제 Chrome 브라우저에서만 로드 가능 | [docs/scenario-checklist.md](scenario-checklist.md)의 미체크 항목(`☐`)을 실제 Chrome에서 최종 리허설 |

> **12/02 수정 후 재검증 요약**: JUnit **`336 / 336`** 통과(실패 0, 건너뜀 0, `JdbcPersistencePostgresTest` 10/10 포함) · 확장/공개 검증 JS **`80 / 80`** 통과 · `jdbc` `scenario-check.mjs` **`144 / 144`** 통과 · `jdbc` `perf-stress-driver.mjs` S1 `1.723초`, 50~800 req/s 오류율 `0.00%`, `RECOVERY` p95 `4.17ms`, 부하 후 해시 체인 `23,612건 valid: true`.
