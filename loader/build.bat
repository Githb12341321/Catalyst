@echo off
setlocal
set "PATH=%USERPROFILE%\.cargo\bin;%PATH%"

where cargo >nul 2>nul
if errorlevel 1 (
    echo Cargo / Rust not found. Install Rust from https://rustup.rs/ or run:
    echo   winget install Rustlang.Rustup
    exit /b 1
)

where cl >nul 2>nul
if not errorlevel 1 (
    where link >nul 2>nul
    if not errorlevel 1 goto :use_msvc
)

rustup toolchain list | findstr /C:"stable-x86_64-pc-windows-gnu" >nul 2>nul
if errorlevel 1 (
    echo MSVC toolchain not found. Installing standalone Rust GNU toolchain...
    rustup toolchain install stable-x86_64-pc-windows-gnu --profile minimal
    if errorlevel 1 exit /b %ERRORLEVEL%
)

rustup target list --toolchain stable-x86_64-pc-windows-gnu --installed | findstr /C:"x86_64-pc-windows-gnullvm" >nul 2>nul
if errorlevel 1 (
    echo Installing x86_64-pc-windows-gnullvm target...
    rustup target add x86_64-pc-windows-gnullvm --toolchain stable-x86_64-pc-windows-gnu
    if errorlevel 1 exit /b %ERRORLEVEL%
)

rustup component list --toolchain stable-x86_64-pc-windows-gnu --installed | findstr /C:"rust-mingw-x86_64-pc-windows-gnullvm" >nul 2>nul
if errorlevel 1 (
    echo Installing rust-mingw component for gnullvm...
    rustup component add rust-mingw --toolchain stable-x86_64-pc-windows-gnu --target x86_64-pc-windows-gnullvm
    if errorlevel 1 exit /b %ERRORLEVEL%
)

for /f "delims=" %%I in ('rustc +stable-x86_64-pc-windows-gnu --print sysroot') do set "SYSROOT=%%I"
if "%SYSROOT%"=="" (
    echo Failed to resolve Rust GNU sysroot.
    exit /b 1
)

set "PATH=%SYSROOT%\lib\rustlib\x86_64-pc-windows-gnu\bin;%PATH%"

pushd "%~dp0"
cargo +stable-x86_64-pc-windows-gnu build --release --target x86_64-pc-windows-gnullvm
set "BUILD_ERR=%ERRORLEVEL%"
popd
if not "%BUILD_ERR%"=="0" exit /b %BUILD_ERR%
set "OUT_EXE=%~dp0target\x86_64-pc-windows-gnullvm\release\catalyst-loader.exe"
goto :after_build

:use_msvc
pushd "%~dp0"
cargo build --release
set "BUILD_ERR=%ERRORLEVEL%"
popd
if not "%BUILD_ERR%"=="0" exit /b %BUILD_ERR%
set "OUT_EXE=%~dp0target\release\catalyst-loader.exe"

:after_build
copy /Y "%OUT_EXE%" "%~dp0catalyst-loader.exe" >nul
if errorlevel 1 exit /b %ERRORLEVEL%
if exist "%~dp0..\assets\icons\catalyst.ico" (
    powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0embed_icon.ps1" -ExePath "%~dp0catalyst-loader.exe" -IcoPath "%~dp0..\assets\icons\catalyst.ico"
)
echo Built "%~dp0catalyst-loader.exe"
