@echo off
REM Role: Compiles NetLink with plain javac and starts the console application on Windows.
REM Inputs: Optional data directory as the first argument.
REM Output: Compiled classes in out\ and the interactive NetLink console session.
REM Threats: Wrong working directory breaking paths, stale class list, swallowed exit codes.
REM Stack: cmd.exe, pushd, if, dir, javac, java
pushd "%~dp0.."
if not exist out mkdir out
dir /s /b src\*.java > out\sources.txt
javac -d out @out\sources.txt
if errorlevel 1 (popd & exit /b 1)
java -cp out netlink.Main %*
set CODE=%ERRORLEVEL%
popd
exit /b %CODE%
