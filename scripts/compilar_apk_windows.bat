@echo off
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0compilar_apk_windows.ps1"
if errorlevel 1 (
 echo No se pudo compilar. Lee README.md y revisa Android SDK/Java.
 pause
 exit /b 1
)
pause
