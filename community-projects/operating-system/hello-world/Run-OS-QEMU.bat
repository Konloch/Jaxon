@echo off
setlocal
if not "%~2"=="" goto usage
set "target=baremetal-x86"
if "%~1"=="" goto run
if "%~1"=="baremetal-x86" goto run
if not "%~1"=="baremetal-amd64" goto usage
set "target=baremetal-amd64"

:run
qemu-system-x86_64 -serial stdio -boot a -fda "build\%target%\HelloWorld.img"
exit /b %errorlevel%

:usage
echo Usage: Run-OS-QEMU.bat [baremetal-x86^|baremetal-amd64] 1>&2
exit /b 1
