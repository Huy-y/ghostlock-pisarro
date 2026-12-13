@echo off
setlocal
rem Usage: scripts\root-now.bat [serial]
rem For a compound command, use root-now.ps1 -Command "<command>".
set "SERIAL=%~1"
if "%SERIAL%"=="" set "SERIAL=r86tg6ztifo75htk"
adb -s "%SERIAL%" shell su -c id
if errorlevel 1 (
  echo [-] Root check failed. Approve the Magisk prompt on the device and retry.
  exit /b 1
)
echo [+] Permanent Magisk root confirmed.
endlocal
