@echo off
rem ============================================
rem  香木菜馆 - 后台启动（无窗口）
rem  双击运行，关掉这个黑窗口也不影响
rem ============================================

cd /d %~dp0

set "JAVA_HOME=D:\JDK1.8"
set "JAVAW=%JAVA_HOME%\bin\javaw.exe"
set "JAR=backend\target\diancai-1.0.0.jar"
set "LOGDIR=logs"

if not exist "%JAVAW%" (
    echo [错误] 找不到 %JAVAW%
    echo 改一下本文件里的 JAVA_HOME
    pause
    exit /b 1
)

if not exist "%JAR%" (
    echo [错误] 找不到 %JAR%
    echo 先在 backend 目录执行: mvn clean package -DskipTests
    pause
    exit /b 1
)

if not exist "%LOGDIR%" mkdir "%LOGDIR%"

netstat -ano | findstr ":8899" | findstr "LISTENING" >nul
if not errorlevel 1 (
    echo 8899 已有服务在跑，不用重复启动。
    echo 打开: http://localhost:8899/
    ping -n 5 127.0.0.1 >nul
    exit /b 0
)

echo 正在启动...
start "" /b "%JAVAW%" -Dfile.encoding=UTF-8 -Dlogging.file.name="%CD%\logs\app.log" -jar "%JAR%"

ping -n 11 127.0.0.1 >nul
netstat -ano | findstr ":8899" | findstr "LISTENING" >nul
if errorlevel 1 (
    echo 启动失败，看看 logs\app.log
    pause
    exit /b 1
)

echo.
echo 已启动: http://localhost:8899/
echo 停止:   双击 停止服务.bat
ping -n 6 127.0.0.1 >nul
