@echo off
chcp 936 >nul
setlocal enabledelayedexpansion
title ADB 投屏 一键启动

cd /d "%~dp0java-spring-server"
if errorlevel 1 goto nodir

set "ADB=D:\投屏\adb\adb.exe"
set "SCRCPY=D:\投屏\adb\scrcpy\scrcpy.exe"
set "JAR=target\adb-stream-server-0.0.1.jar"
set "URL=http://127.0.0.1:8080"

echo ==========================================
echo    ADB 投屏  一键启动
echo ==========================================

echo [1/4] 检查 adb / scrcpy
if not exist "%ADB%" echo    [警告] 没找到 %ADB%
if not exist "%SCRCPY%" echo    [警告] 没找到 %SCRCPY%

echo [2/4] 检查 Java
set "JAVACMD=java"
if not "%JAVA_HOME%"=="" if exist "%JAVA_HOME%\bin\java.exe" set "JAVACMD=%JAVA_HOME%\bin\java.exe"
"%JAVACMD%" -version >nul 2>&1
if errorlevel 1 goto nojava
echo    Java 可用

echo [3/4] 检查服务是否已在运行
curl -s -m 3 "%URL%/api/status" | findstr /C:"running" >nul 2>&1
if not errorlevel 1 goto already

echo [4/4] 检查打包结果
if exist "%JAR%" goto run
call :build
if not exist "%JAR%" goto nobuild

:run
echo.
echo 正在启动服务，大约 6 秒后自动打开浏览器
echo 服务运行在单独窗口里，关掉那个窗口即停止服务
start "ADB投屏服务" /D "%CD%" "%JAVACMD%" -jar "%JAR%"
ping -n 7 127.0.0.1 >nul
start "" "%URL%"
echo 已打开 %URL%
echo 页面操作：刷新设备 - 选设备 - 开始投屏
ping -n 6 127.0.0.1 >nul
exit /b 0

:already
echo    服务已在运行，直接打开页面
start "" "%URL%"
ping -n 3 127.0.0.1 >nul
exit /b 0

:build
echo    没有找到 jar，尝试用 Maven 打包
if not "%JAVA_HOME%"=="" goto build2
for /f "delims=" %%p in ('where java 2^>nul') do set "JBIN=%%~dpp"
if not "%JBIN%"=="" set "JAVA_HOME=%JBIN%.."
:build2
set "MVN=mvn"
where mvn >nul 2>&1
if errorlevel 1 set "MVN=C:\Users\Administrator\.vscode\extensions\oracle.oracle-java-27.0.1\nbcode\java\maven\bin\mvn.cmd"
if not exist "%MVN%" goto buildfail
call "%MVN%" -B clean package -DskipTests
goto :eof

:buildfail
echo    [警告] 没找到 Maven，请用 IDEA 运行 AdbWebApplication
goto :eof

:nodir
echo [错误] 没找到 java-spring-server 目录，请把本 bat 放在 adb-web-suite 根目录
pause
exit /b 1

:nojava
echo [错误] 没找到可用的 Java，请安装 JDK 17 以上或设置 JAVA_HOME
pause
exit /b 1

:nobuild
echo [错误] 打包失败，请用 IDEA 打开 java-spring-server 运行 AdbWebApplication
pause
exit /b 1
