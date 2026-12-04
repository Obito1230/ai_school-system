@echo off
setlocal
title Campus Mutual Aid - 8000
cd /d "%~dp0"

if not exist "server\target\campus-mutual-aid.jar" (
  echo [ERROR] server\target\campus-mutual-aid.jar not found.
  echo Run build.bat first, or:
  echo   cd frontend ^&^& npm install ^&^& npm run build
  echo   cd ..\server ^&^& mvn -DskipTests package
  pause
  exit /b 1
)

if not defined JAVA_HOME if exist "D:\bin\javac.exe" set "JAVA_HOME=D:\"

set "JAVA_CMD=java"
java -version >nul 2>nul
if errorlevel 1 (
  if defined JAVA_HOME if exist "%JAVA_HOME%\bin\java.exe" set "JAVA_CMD=%JAVA_HOME%\bin\java.exe"
)

"%JAVA_CMD%" -version >nul 2>nul
if errorlevel 1 (
  echo [ERROR] Java not found. Install Java 8+ and add java.exe to PATH,
  echo or set JAVA_HOME to your JDK/JRE folder.
  echo Download: https://adoptium.net/
  pause
  exit /b 1
)

echo ============================================================
echo  Campus Mutual Aid is starting. Keep this window open.
echo  Portal   http://127.0.0.1:8000/
echo  Student  http://127.0.0.1:8000/app/
echo  Elder    http://127.0.0.1:8000/elder/
echo  Admin    http://127.0.0.1:8000/admin/   (admin / admin123)
echo  Health   http://127.0.0.1:8000/api/health
echo ============================================================
echo.

"%JAVA_CMD%" -jar "server\target\campus-mutual-aid.jar"

echo.
echo Server stopped. If it exited unexpectedly, send the log above to the developer.
pause
