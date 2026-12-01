# HAVE 최종 발표 테스트 인수인계

> **실행 완료 (2026-12-01, `main` `2152e49`)**: 아래 인수인계 항목은 `stub`과 **`jdbc`(PostgreSQL 16.16)** 두 프로필 모두에서 실행·검증을 마쳤습니다.
> - 최종 결과 보고서 및 발표 구성안: [docs/test-report.md](test-report.md)
> - 신규 상태·퍼포먼스·스트레스·동시성 Test Driver: [tools/perf-stress-driver.mjs](../tools/perf-stress-driver.mjs)
> - 요약: 서버 JUnit **333/333**(PostgreSQL 9개 포함, 건너뜀 0), JS **80/80**, REST `scenario-check` **`stub` 144/144 · `jdbc` 144/144**, S12 DB 직접 변조 감지, 공개 검증 페이지 브라우저 UI **S1·S7·S13** 확인 완료. (실제 Chrome 확장 프로그램 `chrome://extensions` UI·팝업·배지 수동 점검만 남음)

기준일 2026-12-01 · 작업 기준 `main`의 `2152e49` · 소프트웨어공학 9조 · 개발 가이드상 제출 12/4

## 1. 왜 테스트하는가

HAVE는 AI와 협업해 만든 결과물에 대해 작성자가 근거와 이해를 남기고, 검토자와 승인자가 해당 PDF 버전을 확인하며, 외부 검증자가 발급된 증명서를 확인하는 시스템이다. Java 21과 Spring Boot 서버, PostgreSQL 저장소, Chrome 확장 프로그램, 공개 검증 페이지로 구성된다. 핵심 흐름은 **PDF 등록 → 이해 확인 → 검토 → 최종 승인 → 증명서 발급과 공유 → 공개 검증**이다. 수정 요청을 받은 결과물은 근거가 바뀌었는지에 따라 검토를 이어가거나 이해 확인을 다시 한다.

이번 작업의 목적은 최종 발표에서 **시스템 주요 기능이 올바르게 동작하고, 부하를 받았을 때 어떻게 동작하는지 실행 증거로 설명**하는 것이다. 한 명의 테스트 담당자가 기존 테스트와 도구를 재사용한다는 전제다. 담당 범위는 테스트 케이스 작성, 코드 검사, Test Driver 작성·보강, 실행, 결과 분석, 발표용 근거 정리다. 제품 기능 결함이 발견되면 재현 조건과 결과를 기록해 팀에 전달한다.

## 2. 과제와 팀에서 전달한 필수 요구

| 항목 | 최종 발표에 있어야 하는 내용 |
| --- | --- |
| 핵심 기능 2~3개의 화이트박스 단위 테스트 | 대상 클래스와 함수, 해당 분기, 사전 조건, **어떤 변수에 어떤 값을 넣었는지**, 기대 결과, 실제 결과, 통과 여부 |
| 변수·코딩 표준 확인 | 변수의 역할·타입·초기화·경계값·`null` 처리와 프로젝트 코딩 표준 준수 여부. 위반이 있으면 파일·줄과 적용 규칙 |
| Test Driver 작성 | 입력 준비, 함수/API 호출, 결과 단언과 출력 방식. 사용한 코드와 재실행 명령, 실행 결과 |
| **상태 테스트** | 이벤트 전후의 상태, 허용된 전이, 거절 시 상태 유지, 대표 부수 효과의 실제 결과 |
| **스트레스 테스트** | 단계별 부하에서의 지연·오류, 저하가 처음 관찰된 구간, 부하를 낮춘 뒤 회복 여부, 실제 측정 시간 |
| **퍼포먼스 테스트** | 정해진 부하와 환경에서의 실제 응답 시간과 처리량·오류율. 발표에는 **몇 초 걸렸는지** 단위를 명시 |

11/30로 표시된 전달 메모에 화이트박스·변수·코딩 표준·Test Driver·시스템 테스트 결과의 발표 포함이 적혀 있다. 김찬진 팀원은 **상태·스트레스·퍼포먼스 세 가지를 반드시 실행**한다고 명시했다. 이 문서에서는 상태 테스트를 업무 상태 전이 검증으로 구체화한다.

## 3. 현재 기준과 이미 확보한 증거

`main`은 `b7eb709`에서 `2152e49`까지 갱신됐다. 2단계 기능과 화면 연결, 재제출·철회·이력 테스트, REST 점검 도구와 Chrome 점검표가 들어와 있다. 시작할 때 `git branch --show-current`와 `git log -1 --oneline`으로 실제 테스트할 커밋을 기록한다. 아래 결과는 2026-12-01에 **`2152e49`에서 직접 재실행**한 수치다.

| 범위 | 결과 | 증거 |
| --- | --- | --- |
| 서버 JUnit | **324 통과 / 333개**, 실패 0, PostgreSQL 의존 9개 건너뜀 | [로컬 HTML 보고서](../have-server/build/reports/tests/test/index.html) |
| 확장 프로그램·공개 검증 JS | **80/80 통과** | `node --test` 실행 결과 |
| REST Test Driver | 로컬 `stub` 서버에서 **144/144 통과**. S1 33/33, S2 13/13, S3 4/4, S10 15/15 | [로컬 REST 실행 로그](../.have-data/scenario-check-e92fb3df/scenario.log) |

보고서와 로그는 Git에 없는 로컬 실행 산출물이므로 다른 작업 환경에서는 다시 생성해야 한다. `jdbc` Test Driver, 최신본의 Chrome 수동 확인, 발표용 코드 검사표, 스트레스·퍼포먼스 실측은 아직 남아 있다. REST 144개는 기능 확인 항목 수이며 응답 시간 측정값은 아직 없다. S10의 같은 키 재전송은 한 요청이 끝난 뒤 다음 요청을 보내는 방식이다. [2단계 진행기록](phase2/진행기록.md) · [서버와 클라이언트 실행 안내](../README.md)

## 4. 화이트박스 케이스와 코드 검사

아래 세 기능을 기본 대상으로 한다. 기존 테스트의 실제 픽스처와 단언을 읽어 케이스 표를 완성한다. 기존 테스트로 검증되는 분기는 해당 테스트 이름을 연결하고, 필요한 분기나 부수 효과에 단언이 빠져 있으면 테스트 코드에 보강한다.

| ID | 함수·근거 | 사전 조건과 입력 예 | 기대 결과 |
| --- | --- | --- | --- |
| WB-01A/B | `RevisionService.resubmit`의 `changed = isBasisChanged(...)` · [서비스](../have-server/src/main/java/have/work/service/RevisionService.java#L142) · [ResubmitTest](../have-server/src/test/java/have/work/service/ResubmitTest.java#L136) | 각각 `REVISION_REQUIRED` 상태의 v1, 유효한 답변과 서로 다른 내용의 v2 PDF를 준비한다. 명시적 근거 변경 없음(`basis=null`)과 새 `WEB_SOURCE` URI 추가를 비교한다. | A는 `changed=false`, v2 `REVIEW_PENDING`. B는 `changed=true`, v2 `CHALLENGE_PENDING`. v1과 그 버전의 자료를 보존한다. |
| WB-02A/B/C | `ApprovalService.approve(caseId, key, expectedRevision)` · [서비스](../have-server/src/main/java/have/approval/ApprovalService.java#L84) · [ApprovalFlowTest](../have-server/src/test/java/have/approval/ApprovalFlowTest.java#L137) | 지정 승인자, 현재 잠금 번호 `5`, 유효한 UUID 키 K. `4`로 먼저 거절을 확인하고 `5`로 승인한다. 성공 후 같은 K로 재전송하고 다른 UUID로도 요청한다. | 번호 `4`는 409이고 승인 미생성. `5`는 `APPROVED`. 같은 K는 기존 승인·증명서 ID 반환, 다른 키는 409. 중복 저장과 `APPROVED` 상태 변경 호출 횟수를 확인한다. |
| WB-03A/B/C/D | `VerificationService.verify(token, fileHash)` · [서비스](../have-server/src/main/java/have/verification/VerificationService.java#L43) · [ApprovalFlowTest](../have-server/src/test/java/have/approval/ApprovalFlowTest.java#L180) | 유효한 토큰과 발급 완료 증명서. `fileHash=null`, 원본 SHA-256, 원본과 다른 유효한 64자리 해시, `"abc"`를 각각 입력한다. | 순서대로 `NOT_CHECKED`, `MATCH`, `DIFFERENT`, 400. 앞의 세 케이스에서 조건이 같으면 서명과 승인 효력은 유지된다. |
| WB-03E | `VerificationController`의 입력 분기 · [VerificationControllerTest](../have-server/src/test/java/have/verification/VerificationControllerTest.java#L68) | `serial`만 보낸 요청과 `token`·`serial`을 동시에 보낸 요청을 비교한다. | 각각 번호 검증 분기와 400. 서비스 단위 테스트 표에는 진입점 보조 케이스로 연결한다. |

코드 검사표는 `규칙 | 대상 파일·줄 | 관찰 | 준수 여부`로 기록한다. 클래스·인터페이스·함수·상수 명명, 설계와 이름 일치, 공개 메서드 Javadoc의 역할·인자·반환값, 중괄호·4칸 들여쓰기, Java `record`·Lombok 사용 여부를 본다. 우선 확인할 예로 기준 커밋의 `approve`에는 메서드 Javadoc이 없고, `verify`에는 한 줄 설명이 있지만 인자와 반환값 설명이 없다. 현재 테스트 대상 커밋에서 위치와 상태를 다시 확인한다. [코딩 표준 8.2](../HAVE_최종_개발_가이드라인.md#82-코딩-표준-ch10) · [2단계 저장소 규칙](../AGENTS.md)

## 5. Test Driver와 상태 테스트 실행

- **단위 Test Driver**는 JUnit 테스트의 `setUp`과 픽스처로 객체 및 입력을 만들고, 대상 메서드를 호출해 반환값·예외·저장 또는 상태 변경 호출을 단언한다. 서비스 단위에서만 외부 서브시스템을 Mockito로 대체할 수 있다.
- **HTTP Test Driver**는 기존 `tools/scenario-check.mjs`와 `tools/have-client.mjs`를 사용한다. 시드 계정으로 인증하고 실제 HTTP API를 호출해 상태, 응답 코드, ID, 이력 등을 비교한다. `--only S1`로 한 흐름만 재현할 수 있다. 테스트 코드 작성 증거는 기존 Driver에서 재사용한 부분과 이번에 추가한 케이스·계측 코드 및 실행 명령을 기록한다. 서버 전체를 검사하는 JUnit에서는 `have.support.DemoFlow`를 재사용한다. [REST Driver](../tools/scenario-check.mjs) · [HTTP 클라이언트](../tools/have-client.mjs) · [JUnit 통합 픽스처](../have-server/src/test/java/have/support/DemoFlow.java)
- **상태 테스트는 발표에서 독립 항목으로 보여준다.** S1의 작업 버전은 `SUBMITTED → CHALLENGE_PENDING → REVIEW_PENDING → IN_REVIEW → APPROVAL_PENDING → APPROVED`로 진행하고, 증명서의 발급 상태는 별도로 `PENDING → READY`다. S2/S3는 v1이 `REVISION_REQUIRED`인 상태에서 새 v2가 각각 `REVIEW_PENDING`과 `CHALLENGE_PENDING`으로 가는 분기다. 실패 예시는 S6에서 저장된 PDF 해시가 다를 때 검토는 `HALTED`, 버전은 `REVIEW_PENDING`을 유지하고 `HALT_REVIEW`가 남는 경우다. [화면 점검표](scenario-checklist.md)
- 전이마다 `객체 종류와 ID | 이전 상태 | 호출과 역할 | 예상 상태 | 실제 상태 | HTTP 결과 | 이력·알림`을 남긴다. 작업 버전·검토·증명서의 상태를 각각 기록한다. 금지 전이는 S10의 잘못된 잠금 번호처럼 실제로 거절되는 요청을 골라, 상태와 영속 기록을 요청 전후에 조회한다.
- REST S9는 재시도 거절을 점검한다. 실제 발급 실패 후 재시도 성공은 [`IssueRetryFlowTest`](../have-server/src/test/java/have/certificate/IssueRetryFlowTest.java#L52)에서 실행한다. S13의 서버 연결 불가 화면은 Chrome에서 확인한다. S12의 훼손 감지는 기존 `HistoryFlowTest` 결과를 확인하고, JDBC에서도 재현할 경우 격리된 테스트 데이터 한정으로 실행한다.

PowerShell에서 실행한다. 명령 시작 위치는 `have-project/`다.

```powershell
Push-Location have-server
.\gradlew.bat test --console=plain
Pop-Location

$jsTests = Get-ChildItem have-chrome-extension/tests/*.test.js, have-server/src/test/js/*.test.js |
    ForEach-Object FullName
node --test $jsTests

# 별도 터미널에서 이 폴더의 .\run-jdbc.bat으로 테스트 서버를 기동한 뒤 실행
node tools/scenario-check.mjs --base http://localhost:8080 --only S1
node tools/scenario-check.mjs --base http://localhost:8080
```

JDK 21, Node 20 이상, PostgreSQL 16 기준이다. JDBC 서버 실행용 `HAVE_DB_*` 설정과 JUnit에서 PostgreSQL 테스트 9개를 켜는 `HAVE_D3_TEST_DB_*` 설정은 구분한다. 써야 할 파일·서명 키 경로와 테스트 DB는 실행 전에 확인한다. S6은 Driver가 만든 PDF를 바꿔 보고 되돌리는 케이스이므로, 사용자 자료와 분리된 파일 저장소를 사용한다. 기본값 대신 파일 저장소를 지정했다면 `--files`를 서버의 `HAVE_FILE_DIR`과 맞춘다. 시나리오가 생성하는 작업은 서버에 남으므로 재실행 시 새 테스트 데이터나 동일한 초기 스냅샷을 사용한다. [PostgreSQL 설정과 테스트](phase1/D-postgresql.md) · [JDBC 서버 실행](../README.md#34-postgresql로-실행-jdbc-프로필)

## 6. 퍼포먼스·스트레스 측정 계획

**대표 부하는 `POST /api/public/verifications`**로 한다. 테스트 서버에서 실제로 승인·발급된 증명서와 활성 공유 토큰을 준비하고 일정한 `fileHash` 입력을 사용한다. 유효한 요청의 `200`과 예상 서명·효력·파일 판정을 확인한다. 이 API는 호출 때마다 `VERIFY` 이력을 추가한다. 한 작업에 요청을 모은 경우와 여러 작업에 분산한 경우는 작업별 감사 기록 경합이 달라질 수 있으므로, 실행 결과에 사용한 작업과 토큰의 수를 적는다. 서버, DB, 계정, 파일, 토큰, 키는 테스트 환경의 것을 사용한다. [공개 검증 API 계약](api.md#81-검증--post-apipublicverifications--iverificationapiverify--토큰-없음) · [검증 서비스](../have-server/src/main/java/have/verification/VerificationService.java#L55)

| 시험 | 실행 | 기록하고 판정할 내용 |
| --- | --- | --- |
| **퍼포먼스** | 먼저 S1 전체 흐름의 소요 시간을 기록한다. 대표 API는 별도로 워밍업 후 일정한 목표 요청률을 유지하고 같은 조건에서 반복한다. | S1의 시작점·종료점과 총 소요 시간, 대표 API의 요청률·실제 처리량·성공 건수·p50·p95·오류율. 승인 응답부터 `READY` 감지까지를 잰 경우 폴링 간격을 함께 표시한다. |
| **스트레스** | 낮은 부하에서 시작해 단계별로 요청률을 올린다. 각 단계의 길이, 타임아웃, 최대 부하를 미리 정한다. 이후 부하를 초기 수준으로 내려 다시 측정한다. | 단계별 실제 요청률·처리량, p95, 상태 코드별 오류와 타임아웃, 저하가 처음 관찰된 구간과 회복 여부. 최고 단계까지 저하가 없으면 측정한 범위와 상한을 적는다. |
| 동시 승인 무결성 보조 검사 | 새 승인 대기 작업 하나에 동일 승인자·잠금 번호·멱등 키로 동시에 요청한다. | 응답 코드와 ID를 모두 수집하고, 승인·증명서·발급 요청·`APPROVE` 이력이 각각 1건인지 확인한다. 발급 워커가 처리하면 같은 발급 요청 행이 `DELIVERED`로 바뀌므로 행 수와 배달 상태를 따로 확인한다. 중복이 없더라도 같은 키 요청의 오류는 응답 계약 검증 결과에 남긴다. [발급 처리 코드](../have-server/src/main/java/have/certificate/CertificateIssuer.java#L50) |

### 측정 결과를 비교할 때 고정할 조건

- **부하와 데이터**. 같은 커밋·프로필·서버 설정·입력으로 실행한다. 누적되는 `VERIFY` 감사 이력의 영향을 비교할 수 있도록 실행 전 행 수를 기록하거나 같은 초기 데이터로 맞춘다. 서버와 부하 생성기가 같은 PC라면 CPU·메모리를 함께 사용한다는 조건도 기록한다.
- **횟수와 시간**. 일정 요청률과 동시 사용자 수 고정 중 사용한 방식을 적는다. 단계별 목표 부하·실제 전송 수·완료 수·전송하지 못한 수를 나눠 기록한다. 요청 시간은 요청 시작부터 응답 본문 수신까지 같은 기준으로 잰다. 전체 시나리오 시간은 시작·종료 지점을 명시하고, 워밍업 시간과 본 측정 시간을 구분한다.
- **실패와 집계**. `200`이더라도 본문의 판정이 틀리면 실패에 포함한다. HTTP 오류·타임아웃·연결 실패를 따로 집계한다. 기본 측정에서는 자동 재시도를 끄고, 썼다면 재시도 횟수와 집계 방식을 명시한다. `성공 처리량 = 성공 건수 ÷ 측정 초`, `오류율 = 실패한 요청 수 ÷ 전송한 요청 수 × 100`으로 기록한다. p50·p95에 포함한 표본과 표본 수를 밝히고, 발표에서는 밀리초로 수집한 지연을 초 단위로도 제시한다.
- **판정과 한계**. 팀이 정한 목표나 계약상의 수치를 확인한 뒤 있다면 그 값으로 판정한다. 기준이 없으면 측정값과 추세를 보고한다. 목표 요청률에 도달하지 못했을 때는 부하 생성기 쪽 제한도 확인한다. 테스트 환경에서 관찰한 범위와 회복 여부를 표시한다.

부하 측정 결과표에는 `실행 ID | 프로필 | 시나리오·단계 | 목표·실제 부하 | 측정 시간(초) | 전송·성공·실패 건수 | 성공 처리량(건/초) | p50·p95(초) | 오류율(%) | 근거 로그`를 남긴다. 기존 Node HTTP 도구를 활용하거나 팀이 재실행할 수 있는 부하 도구를 선택한다.

## 7. 완료 시 전달할 것

1. **케이스 표와 코드 검사표**. 실제 사용한 변수 값, 예상·실제 분기, 검증한 코드 위치, 결과를 채운다.
2. **Test Driver와 실행 기록**. 소스 위치, 실행 명령, 커밋, 실행 시각, 환경, 프로필, 성공·실패·건너뜀 수 및 근거 파일을 남긴다.
3. **필수 시스템 테스트 3종의 증거**. 상태 전이 표, 퍼포먼스 수치 표, 단계별 스트레스·회복 결과를 각각 정리한다. 부하 테스트에는 테스트 서버와 DB 환경, 요청 방식, 준비 시간과 측정 시간, 요청 수·오류 수를 포함한다.
4. **발표에 넣을 요약**. 핵심 분기와 테스트 입력 → Test Driver와 상태 전이 → 성능·스트레스 실측과 결론 순서로 정리한다. 각 결과에 사용한 프로필과 커밋을 표시한다. 실패는 실제 응답과 재현 조건을 남기고, 미실행·건너뜀·측정 중단은 상태와 이유를 기록한다. 발표에 공유하는 로그에서는 토큰·키·비밀번호를 가린다.

케이스 표 작성과 PostgreSQL 준비는 같이 시작한다. 기존 JUnit·REST 결과를 재현한 뒤 격리된 `jdbc` 환경에서 상태·퍼포먼스·스트레스 세 가지를 먼저 완료한다. 시간이 빠듯하면 동시 승인 보조 검사와 부하 대상 확대는 그 뒤에 진행한다. `jdbc` 준비가 막히면 `stub`에서 실행 가능한 세 시험의 결과를 해당 프로필과 함께 기록하고, JDBC에서 재실행할 항목과 차단 이유를 남긴다.
