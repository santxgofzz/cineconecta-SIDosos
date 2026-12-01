@echo off
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0run-local.ps1" Frontend
exit /b %ERRORLEVEL%
