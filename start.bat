@echo off
setlocal enabledelayedexpansion
cd /d "%~dp0"
title EvaWare 1.21.11 Launcher

set "JAVA_HOME="
if exist "C:\Program Files\Java\jdk-21.0.12.1\bin\java.exe" (
    set "JAVA_HOME=C:\Program Files\Java\jdk-21.0.12.1"
) else (
    for /d %%D in ("C:\Program Files\Java\jdk-21*") do (
        if exist "%%~fD\bin\java.exe" set "JAVA_HOME=%%~fD"
    )
)

if "%JAVA_HOME%"=="" (
    echo [ERROR] JDK 21 not found in C:\Program Files\Java\jdk-21*
    pause
    exit /b 1
)

set "PATH=%JAVA_HOME%\bin;%PATH%"
set "GRADLE_ARGS=%*"
if "%GRADLE_ARGS%"=="" set "GRADLE_ARGS=runClient"

echo [EvaWare] Using JAVA_HOME=%JAVA_HOME%
echo [EvaWare] Running gradlew.bat %GRADLE_ARGS%...

call "%~dp0gradlew.bat" %GRADLE_ARGS%
set "EXIT_CODE=%ERRORLEVEL%"

if not "%EXIT_CODE%"=="0" (
    echo.
    echo [ERROR] Client exited with code %EXIT_CODE%.
    pause
    exit /b %EXIT_CODE%
)
endlocal
