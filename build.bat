@echo off
setlocal
title Build Campus Mutual Aid
cd /d "%~dp0"

echo [1/3] Installing frontend dependencies...
cd frontend
call npm install
if errorlevel 1 goto :error

echo [2/3] Building frontend...
call npm run build
if errorlevel 1 goto :error

echo [3/3] Packaging backend...
cd ..\server
call mvn -DskipTests package
if errorlevel 1 goto :error

echo.
echo Build finished: server\target\campus-mutual-aid.jar
echo Double-click start.bat to run.
pause
exit /b 0

:error
echo.
echo [ERROR] Build failed. Check the log above.
pause
exit /b 1
