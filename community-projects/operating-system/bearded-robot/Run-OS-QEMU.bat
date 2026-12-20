@echo off
if not "%~2"=="" goto usage
if "%~1"=="" goto run
if not "%~1"=="baremetal-x86" goto usage

:run
qemu-system-x86_64 -serial stdio -boot a -fda "build\baremetal-x86\BeardedRobot.img"
exit /b %errorlevel%

:usage
echo Usage: Run-OS-QEMU.bat [baremetal-x86] 1>&2
exit /b 1
