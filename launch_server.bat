@echo off
powershell -ExecutionPolicy Bypass -File "%~dp0launch_server.ps1" %*
pause
