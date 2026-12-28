@echo off
setlocal
pushd "%~dp0"
powershell.exe -NoProfile -File "%~dp0maven.ps1" %*
set result=%errorlevel%
popd
exit /b %result%
