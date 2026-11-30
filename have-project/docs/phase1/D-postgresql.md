# D4 PostgreSQL 준비

PostgreSQL 16의 전용 개발 DB를 예로 듭니다. `have_init`이 스키마와 테이블을 소유하고, `have_app`은 `have_runtime` 역할로 업무 데이터를 읽고 씁니다. `have_runtime`은 로그인할 수 없는 권한 그룹입니다.

## 새 DB 만들기

DB 관리자 계정으로 `psql`에 접속해 실행합니다. `\password`에서 서로 다른 비밀번호를 입력합니다.

```sql
CREATE ROLE have_runtime NOLOGIN;
CREATE ROLE have_init LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE;
CREATE ROLE have_app LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE;
GRANT have_runtime TO have_app;
\password have_init
\password have_app

CREATE DATABASE have OWNER have_init;
REVOKE CONNECT, TEMPORARY ON DATABASE have FROM PUBLIC;
GRANT CONNECT ON DATABASE have TO have_app;
```

`psql -h 127.0.0.1 -U have_init -d have`로 접속해 전용 스키마를 만듭니다.

```sql
CREATE SCHEMA have AUTHORIZATION have_init;
GRANT USAGE ON SCHEMA have TO have_runtime;
```

기존 단일 계정 DB가 있으면 새 DB에 D4 설정을 먼저 확인합니다. 기존 데이터를 이관할 때는 대상 스키마와 테이블 소유자, 앱 계정의 직접 권한과 역할 멤버십을 확인합니다. `have_app`을 초기화 계정의 멤버로 두거나 테이블 소유권을 넘기면 감사 이력의 권한 분리가 사라집니다.

## JDBC 프로필 실행

PowerShell 7에서 `have-server` 폴더로 이동한 뒤 환경 변수를 넣습니다. 비밀번호는 입력 프롬프트로 받습니다. 토큰 키는 테스트마다 새로 만들 수 있고, 재시작 후에도 로그인 상태를 유지해야 한다면 같은 키를 별도로 보관해 공급합니다.

```powershell
$env:HAVE_DB_URL = 'jdbc:postgresql://127.0.0.1:5432/have?currentSchema=have'
$env:HAVE_DB_USER = 'have_app'
$env:HAVE_DB_PASSWORD = Read-Host '앱 계정 비밀번호' -MaskInput
$env:HAVE_DB_INIT_USER = 'have_init'
$env:HAVE_DB_INIT_PASSWORD = Read-Host '초기화 계정 비밀번호' -MaskInput
$env:HAVE_TOKEN_SECRET = [Convert]::ToBase64String([System.Security.Cryptography.RandomNumberGenerator]::GetBytes(32))
$env:SPRING_SQL_INIT_MODE = 'always'
.\gradlew.bat bootRun --args="--spring.profiles.active=jdbc"
```

Spring은 `HAVE_DB_INIT_USER` 연결로 스키마 SQL 6개, 권한 SQL, `db/seed/*.sql`을 이 순서로 실행합니다. 앱 연결 풀은 `HAVE_DB_USER`를 사용합니다. B 담당의 `01_users.sql`과 `02_review_codes.sql`은 같은 디렉터리에 합쳐지면 자동으로 읽습니다. 파일이 아직 없는 1단계 브랜치에서도 기동할 수 있습니다. 시드 SQL은 재시작에 대비해 `INSERT ... ON CONFLICT DO NOTHING`으로 작성합니다.

초기화가 끝난 DB에서 앱 계정만 사용하는 운용을 하려면 서버를 끈 뒤 `SPRING_SQL_INIT_MODE=never`로 바꾸고 `HAVE_DB_INIT_USER`, `HAVE_DB_INIT_PASSWORD`를 환경에서 제거한 상태로 다시 실행합니다. 다음 스키마·시드 배포 때 초기화 계정을 다시 사용합니다.

## 권한 확인과 테스트

`psql -h 127.0.0.1 -U have_app -d have`로 접속해 확인할 수 있습니다.

```sql
SELECT current_user,
       has_table_privilege('have.audit_event', 'INSERT') AS can_append,
       has_any_column_privilege('have.audit_event', 'UPDATE') AS can_update,
       has_table_privilege('have.audit_event', 'DELETE') AS can_delete,
       has_table_privilege('have.audit_event', 'TRUNCATE') AS can_truncate;
```

정상 결과는 `have_app`, `true`, `false`, `false`, `false`입니다. 앱은 시작할 때 실제 연결의 권한도 검사합니다. 설정이 맞지 않으면 대상 DB와 스키마, 역할 멤버십, 감사 테이블의 직접·열 단위 권한을 확인합니다.

PostgreSQL 통합 테스트는 `HAVE_D3_TEST_DB_URL`, `HAVE_D3_TEST_DB_USER`, `HAVE_D3_TEST_DB_PASSWORD`, `HAVE_D3_TEST_DB_INIT_USER`, `HAVE_D3_TEST_DB_INIT_PASSWORD`를 읽습니다. 테스트 URL에는 앱의 `currentSchema`를 지정하지 않습니다. 테스트마다 스키마를 만들고 제거하므로 테스트 DB에서 초기화 계정을 DB 소유자로 준비합니다. JDK 21로 `./gradlew test --rerun-tasks`를 실행합니다. PowerShell에서는 `./gradlew.bat test --rerun-tasks`입니다.
