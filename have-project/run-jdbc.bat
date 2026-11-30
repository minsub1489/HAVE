@echo off
rem HAVE server - jdbc profile (PostgreSQL). Setup: docs\phase1\D-postgresql.md
rem Reads HAVE_DB_URL, HAVE_DB_USER, HAVE_DB_PASSWORD, HAVE_DB_INIT_USER, HAVE_DB_INIT_PASSWORD, HAVE_TOKEN_SECRET from .env (git ignored).
cd /d "%~dp0"
if exist ".env" for /f "usebackq eol=# tokens=1,* delims==" %%a in (".env") do if not defined %%a set "%%a=%%b"
if not defined HAVE_DB_PASSWORD goto nopassword
cd /d "%~dp0have-server"
echo HAVE server (jdbc). Ready when you see "Started HaveServerApplication". Stop: Ctrl + C
call "%~dp0have-server\gradlew.bat" bootRun --console=plain --args="--spring.profiles.active=jdbc"
pause
exit /b 0
:nopassword
echo HAVE_DB_PASSWORD is empty. Copy .env.example to .env and fill in the values. See docs/phase1/D-postgresql.md
pause
exit /b 1
