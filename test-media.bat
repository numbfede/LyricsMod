@echo off
if not exist "%~dp0logs" mkdir "%~dp0logs"
echo Metti in riproduzione una canzone. Rilevo per circa 3 secondi...
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0src\main\resources\assets\numbfedelyrics\media.ps1" -Count 6 > "%~dp0logs\media-test.txt" 2>&1
type "%~dp0logs\media-test.txt"
echo.
pause
