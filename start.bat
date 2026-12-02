@echo off
cd /d %~dp0

rem JDK path, change if needed
set "JAVA_HOME=D:\JDK1.8"
set "PATH=%JAVA_HOME%\bin;%PATH%"

if not exist "backend\target\diancai-1.0.0.jar" (
    echo [ERROR] backend\target\diancai-1.0.0.jar not found.
    echo Build first:  mvn clean package -DskipTests   ^(run inside the backend folder^)
    pause
    exit /b 1
)

echo Starting... open http://localhost:8899/
java -jar backend\target\diancai-1.0.0.jar

pause
