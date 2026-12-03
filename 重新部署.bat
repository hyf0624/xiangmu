@echo off
rem ==========================================================
rem  改完代码后跑这个：重新构建 + 重新部署
rem  依次做：打前端 -> 停服务 -> 打 jar -> 再启动
rem ==========================================================

cd /d %~dp0

rem 这两行如果 IDEA 升级或换了安装位置，要跟着改
set "MVN=D:\program\idea\IntelliJ IDEA 2026.1.3\plugins\maven\lib\maven3\bin\mvn.cmd"
set "JAVA_HOME=D:\JDK1.8"

if not exist "%MVN%" (
    echo [错误] 找不到 maven: %MVN%
    echo 打开这个 bat，把 MVN 那行改成你 IDEA 里 maven 的实际路径
    pause
    exit /b 1
)

echo ============================================
echo  [1/4] 构建前端
echo ============================================
cd frontend
call npm run build
if errorlevel 1 (
    echo.
    echo [失败] 前端构建失败，服务没动，还是旧版本在跑
    cd ..
    pause
    exit /b 1
)
cd ..

echo.
echo ============================================
echo  [2/4] 停掉正在跑的服务
echo ============================================
call 停止服务.bat

echo.
echo ============================================
echo  [3/4] 打包 jar
echo ============================================
cd backend
set "PATH=%JAVA_HOME%\bin;%PATH%"
call "%MVN%" -s "D:\maven\settings.xml" -Dmaven.repo.local="D:\maven\repository" clean package -DskipTests
if errorlevel 1 (
    echo.
    echo [失败] 打包失败。服务已停，修好代码再跑一次这个脚本
    cd ..
    pause
    exit /b 1
)
cd ..

echo.
echo ============================================
echo  [4/4] 启动
echo ============================================
call 启动服务.bat

echo.
echo 完成。数据库 data\diancai.db 没动过。
pause
