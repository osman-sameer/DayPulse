@echo off
setlocal
cd /d "%~dp0"

set "PID_FILE=%~dp0data\server.pid"
if not exist "%PID_FILE%" (
    echo DayPulse Personal Cloud Server does not appear to be running ^(no data\server.pid^).
    exit /b 0
)

set /p SERVER_PID=<"%PID_FILE%"
if "%SERVER_PID%"=="" (
    echo Empty PID file.
    exit /b 0
)

echo Stopping DayPulse Personal Cloud Server ^(PID %SERVER_PID%^)...
taskkill /PID %SERVER_PID% /F >nul 2>nul
if %errorlevel% equ 0 (
    echo Stopped successfully.
) else (
    echo Process %SERVER_PID% was already stopped.
)
del /f /q "%PID_FILE%" >nul 2>nul
exit /b 0
