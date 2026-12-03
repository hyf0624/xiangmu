@echo off
rem 停掉 8899 上跑着的服务

setlocal enabledelayedexpansion
set FOUND=0
for /f "tokens=5" %%p in ('netstat -ano ^| findstr ":8899" ^| findstr "LISTENING"') do (
    echo 结束进程 PID=%%p
    taskkill /F /PID %%p >nul 2>&1
    set FOUND=1
)

if "!FOUND!"=="0" (
    echo 8899 上没有在跑的服务。
) else (
    echo 已停止。
)
ping -n 4 127.0.0.1 >nul
