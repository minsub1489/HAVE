# 1단계 메모 — 팀원 B

1단계(11/28 ~ 11/30 18시) 동안 공유할 내용은 **이 파일에만** 적습니다. 다른 사람의 메모 파일은 고치지 않습니다.
통합 때 팀장이 읽고 반영합니다(가이드라인 7.2 · 8.6). 18시에 브랜치를 올리기 전에 "못 끝낸 항목"을 꼭 채웁니다.

## 끝낸 항목

1단계 목록(33점)을 모두 끝냈고, 2단계의 (나) 항목 중 B16(해시 불일치 중지)을 함께 했습니다. `gradlew test` 91개 통과(B의 테스트 74개).

- **B3** USER · WORK_MEMBER 엔티티(`have.auth.WorkMember`, `User`는 고정 파일) · 대응(`UserMapping` · `WorkMemberMapping`) · `UserRepository`, 시드 계정 5명(stub: `have.auth.UserSeed`, jdbc: `db/seed/01_users.sql`)
- **B2** `have.auth.AuthorizationPolicy`(IAuthorization 구현): isAuthorized · getMemberRole · addMember · getMembers · setMember · getWorkIds · getUsers
- **B1** `login` · `logout` · `getCurrentUser`(BCrypt 대조, 토큰은 `TokenService`)
- **B9** 03 테이블 11개의 엔티티(`have.review.model` 10개 + `have.review.gate.GatePolicy`) · 대응(`have.persistence.review` 11개) · `ReviewRepository`, 시드(stub: `have.review.ReviewSeed`, jdbc: `db/seed/02_review_codes.sql`)
- **B4** `RiskService.assessRisk`, 전략 패턴 `GatePolicy`(Context) · `GateStrategy` · `LowRiskGate` · `MediumRiskGate` · `HighRiskGate`, 진입점 `RiskController`
- **B5** `ReviewRequestService.requestReview`(지정 → 과제 배정 → setWorkStatus 순서) · `getReviewRequest`(버전의 검토 요청 조회)
- **B6** `getChallenges` · `submitAnswers`
- **B7** `ReviewService.getAssignedRequests` · `startReview`
- **B8** `submitReview`, `IReviewResult`(`getConfirmedResult` · `isPassed`)
- **B16**(2단계 항목을 미리) 검토 시작 때 해시 불일치 → Review `HALTED`, `HALT_REVIEW` 이력 직접 기록, 200 + `halted: true`
- **B12** 테스트: `AuthorizationPolicyTest`(23) · `AuthorizationPolicyStubTest`(2) · `ReviewRepositoryTest`(7, 대응 열이 `db/schema`와 같은지 포함) · `GatePolicyTest`(5) · `RiskServiceTest`(8) · `ReviewRequestServiceTest`(15) · `ReviewServiceTest`(12) · `ReviewApiFlowTest`(2, stub 서버 전체를 띄워 REST로 5.1 → 5.11 흐름)
- 진입점 `ReviewRequestController`: 5.2 · 5.3 · 5.5 · 5.7 · 5.8 · 5.9 · 5.11

## 못 끝낸 항목

1단계 항목은 모두 끝냈습니다. 2단계 기본안 중 남은 것:

| 항목 | 어디까지 했나 | 남은 일 |
| --- | --- | --- |
| B13 `requestRevision` | 안 함 | 서비스 · 진입점(5.12). 판정 저장은 `submitReview`와 같은 모양이라 재사용 가능 |
| B14 `ReReviewObserver` | 안 함 | 재제출 버전에 위험 평가 · 요청 · 과제 복사. `ChallengeInfo.getReference()`는 지금 언제나 null |
| B15 `cancelRequest` · `saveAnswers` · `saveReviewDraft` | 안 함 | 진입점 5.4 · 5.6 · 5.10 |
| B10 · B11 화면 연동 | 안 함 | 통합 뒤 |

## 공용 파일 변경 요청

| 파일 | 바꿀 내용 | 이유 | 영향받는 사람 |
| --- | --- | --- | --- |
| `application-jdbc.yml`(D) | `spring.sql.init.data-locations`에 `classpath:db/seed/01_users.sql`, `classpath:db/seed/02_review_codes.sql` 추가 | jdbc 프로필에서 시드 계정 · 위험 등급 기준 · 체크리스트가 들어가게(seed README의 D4) | D |

## 설계 변경 기록 후보

| 무엇을 추가 · 변경 | 이유 | 고쳐야 할 산출물 |
| --- | --- | --- |
| 과제 채점 기준(`challenge.rubric`) 문장 3종을 `GateStrategy`에 둠(0 · 1 · 2점 기준) | 열이 NOT NULL인데 설계서 · 1.1.0에 채점 기준 문장이 없음 | HCI 문서(검토 화면), DB 문서 부록(코드성 데이터) |
| `ReviewQuery`(03 서비스들이 함께 쓰는 조회 · 권한 확인 도우미) | 응답 모양(2.3 · 2.4)과 403 확인을 한 곳에서 | 클래스 v3 아래 패널(03 Review), 패키지 레벨 3 |
| 요청 · 응답 객체: `RiskForm` · `RiskInfo` · `ReviewRequestForm` · `ReviewRequestInfo` · `AnswerForm` · `ChallengeInfo` · `ReviewForm` · `AssignedRequest` · `StartReviewResult` · `UserRef` | REST 본문 모양(docs/api.md 5절) | 패키지 레벨 3(값 객체를 그린다면) |
| `GatePolicy`가 gate_policy 행(엔티티)과 전략 선택(Context)을 함께 맡음 | 클래스 v3의 GatePolicy 속성(policyVersion · mediumMinTotal · highMinTotal)과 연산(selectFor · assignTasks · judge)이 둘 다 있음 | 없음(설계와 같음, 확인용) |
| `UserRepository`가 work_member도 다룸, `ReviewRepository`가 03 테이블 11개를 모두 다룸 | `Repository` 주석의 하위 계약 7종 구성을 따름 | 없음 |
| 새 오류 문장(1.1.0에 없던 것): "위험 분석을 먼저 해 주세요." · "제출 완료 상태에서만 위험 분석을 할 수 있어요." · "제출 완료 상태에서만 검토를 요청할 수 있어요." · "이미 진행 중인 검토 요청이 있어요." · "작성자 본인은 검토자가 될 수 없어요." · "최종 승인자는 작성자 · 검토자와 다른 사람이어야 해요." · "이 작업에 대한 권한이 없어요."(403) · "이 버전의 지정 검토자만 할 수 있어요."(403) · "검토 요청을 찾을 수 없어요."(404) · "이 버전에는 검토 요청이 없어요."(404) · "로그인이 필요해요."(401) | 서버에서만 생기는 거절(1.1.0은 역할 전환 화면이라 문장이 없었음) | `docs/api.md` 5절(문장 표), HCI 피드백 문서 |

## 통합 때 알릴 점

- **D(D4)**: 위 "공용 파일 변경 요청"대로 시드 SQL 두 개를 연결해 주세요. 두 파일 모두 `ON CONFLICT DO NOTHING`이고, 끝에서 자동 번호를 시드 뒤로 옮깁니다(`setval`).
- **D(D7)** · **A(A7)**: `requestReview`는 `addMember`(없을 때) 또는 `setMember`(v1 다시 요청) → 과제 저장 → `setWorkStatus(workId, CHALLENGE_PENDING)` 순서입니다. 같은 트랜잭션이라 `WorkStatusSubject`가 `getMembers`로 방금 지정한 사람을 봅니다.
- **A**: B는 `setWorkStatus(workId, …)`에 `ReviewTarget.getWorkId()`를 넘깁니다. 상태를 바꾼 뒤 응답을 만들려고 `getReviewTarget`을 한 번 더 부릅니다. `getAssignedRequests`(5.8)는 요청마다 `getReviewTarget`을 부르므로 `currentFileHash` 계산이 무거우면 알려 주세요(목록에는 해시가 필요 없음).
- **A**: 검토 시작은 `getFileHash()`와 `getCurrentFileHash()`를 그대로 비교합니다(대소문자 포함). 둘 중 하나가 null이면 불일치로 봅니다.
- **C**: `getConfirmedResult(versionId)`는 그 버전의 가장 최근 요청의 끝난 검토(`COMPLETED` + Feedback)를 돌려줍니다. 수정 요청(B13)이 생기면 decision이 `REVISION_REQUIRED`인 결과도 나옵니다. `isPassed`는 판정 PASS에 더해 저장된 평가 · 체크를 등급별 기준으로 다시 확인하고 보완 항목이 없어야 참입니다. 둘 다 로그인 사용자를 보지 않습니다.
- **C(C1)**: 지정 최종 승인자는 `getMembers(workId, APPROVER)`로 보면 됩니다(작업마다 0명 또는 1명).
- **D(D19)**: `AuthorizationPolicy.login`은 이메일을 앞뒤 공백 제거 · 소문자로 바꿔 찾고, 틀리면 401 "이메일 또는 비밀번호가 맞지 않아요."를 던집니다. `getExpiresAt`은 D의 컨트롤러가 부르면 됩니다. `getUsers`는 `TokenService.getCurrentUserId()`로 본인을 뺍니다(null이면 빼지 않음). 이름 · 이메일 대소문자 무시, 사용자 ID 순 최대 20명.
- **A(A6)**: `getWorkIds`는 중복 없이 작은 번호부터 돌려줍니다.
- **"오늘"**: 검토 기한의 "오늘 이후"는 한국 시간(Asia/Seoul) 기준입니다. 오늘 날짜는 됩니다.
- **해시 불일치 뒤**: 중지된 요청은 `REQUESTED` 그대로이고 버전도 `REVIEW_PENDING` 그대로입니다. 파일이 원래대로 돌아오면 같은 검토 회차 행(request_id UNIQUE)을 `IN_PROGRESS`로 바꿔 다시 시작합니다.
- **`User`의 자동 번호**: 고정된 `User`의 `userId`가 `long`이라 "번호 없음"을 0으로 표시하고 `UserMapping`이 null로 넘깁니다. 새 사용자는 시드뿐이라 영향은 없습니다.
- **확인하지 못한 것**: `jdbc` 프로필(PostgreSQL)에서의 실행. 대응의 열 이름 · 키가 `db/schema`와 같은지는 `ReviewRepositoryTest`가 스키마 SQL을 읽어 확인합니다. 행 값 형식(SMALLINT → Integer 등)은 `JdbcPersistence`(D3)의 변환에 기대고, 대응은 `Number`로 받아 정수 형식이 달라도 동작합니다.
- **`addMember`에 없는 사용자 ID**: 서비스에서 따로 확인하지 않습니다. jdbc에서는 외래 키가 막습니다(500이 아니라 400으로 바꾸려면 2단계에 확인 추가).
