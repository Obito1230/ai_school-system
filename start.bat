@echo off
chcp 65001 >nul
title 校园互助平台 - 8000
cd /d "%~dp0server"

if not exist "target\campus-mutual-aid.jar" (
  echo [ERROR] 未找到 target\campus-mutual-aid.jar
  echo 请先运行 build.bat 构建，或执行：
  echo   cd frontend ^&^& npm install ^&^& npm run build
  echo   cd ..\server ^&^& mvn -DskipTests package
  pause
  exit /b 1
)

if not defined JAVA_HOME if exist "D:\bin\javac.exe" set "JAVA_HOME=D:\"

echo ============================================================
echo  校园互助平台已启动，请保持本窗口打开
echo  学生端  http://127.0.0.1:8000/app/
echo  适老端  http://127.0.0.1:8000/elder/
echo  管理端  http://127.0.0.1:8000/admin/   （admin / admin123）
echo  健康检查 http://127.0.0.1:8000/api/health
echo ============================================================
echo.

java -jar target\campus-mutual-aid.jar

echo.
echo 服务已停止。若为异常退出，请把上方日志发给开发者。
pause
