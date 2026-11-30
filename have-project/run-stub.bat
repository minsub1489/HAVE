@echo off
rem HAVE server - stub profile (no database). Data is lost when the server stops.
rem ASCII only: Korean text in a batch file breaks on some code pages. See README.md 3.2.
cd /d "%~dp0have-server"
echo HAVE server (stub). Ready when you see "Started HaveServerApplication". 80%% EXECUTING is normal.
echo Demo data: open another window in the have-project folder and run  node tools/demo-seed.mjs
echo Stop: Ctrl + C
call "%~dp0have-server\gradlew.bat" bootRun --console=plain
pause
