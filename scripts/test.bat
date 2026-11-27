@echo off
REM Role: Compiles NetLink and runs the self-written test suite on Windows.
REM Inputs: Nothing; reads src\ and writes classes to out\.
REM Output: PASS/FAIL lines and a final tally; exits 1 when any test fails.
REM Threats: Wrong working directory, stale class list, hiding the TestRunner exit code.
REM Stack: cmd.exe, pushd, if, dir, javac, java
pushd "%~dp0.."
if not exist out mkdir out
dir /s /b src\*.java > out\sources.txt
javac -d out @out\sources.txt
if errorlevel 1 (popd & exit /b 1)
java -cp out netlink.test.TestRunner
set CODE=%ERRORLEVEL%
popd
exit /b %CODE%
