@echo off
chcp 65001 >nul
title 构建校园互助平台
cd /d "%~dp0"

echo [1/3] 安装前端依赖...
cd frontend
call npm install
if errorlevel 1 goto :error

echo [2/3] 构建前端...
call npm run build
if errorlevel 1 goto :error

echo [3/3] 打包后端...
cd ..\server
call mvn -DskipTests package
if errorlevel 1 goto :error

echo.
echo 构建完成：server\target\campus-mutual-aid.jar
echo 双击 start.bat 启动。
pause
exit /b 0

:error
echo.
echo [ERROR] 构建失败，请查看上方日志。
pause
exit /b 1
