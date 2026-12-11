@echo off
setlocal
set "SERVER_DIR=%~dp0"
if "%SERVER_DIR:~-1%"=="\" set "SERVER_DIR=%SERVER_DIR:~0,-1%"
set "VBS_PATH=%SERVER_DIR%\start-server-silent.vbs"
set "STARTUP_LNK=%APPDATA%\Microsoft\Windows\Start Menu\Programs\Startup\DayPulseServer.lnk"

powershell -NoProfile -ExecutionPolicy Bypass -Command "$ws = New-Object -ComObject WScript.Shell; $sc = $ws.CreateShortcut('%STARTUP_LNK%'); $sc.TargetPath = 'wscript.exe'; $sc.Arguments = '\"%VBS_PATH%\"'; $sc.WorkingDirectory = '%SERVER_DIR%'; $sc.Description = 'DayPulse Personal Cloud Relay Server (Silent Auto-Start)'; $sc.Save()"

if exist "%STARTUP_LNK%" (
    echo [OK] Auto-start installed:
    echo      %STARTUP_LNK%
    echo      Target: wscript.exe "%VBS_PATH%"
) else (
    echo [ERROR] Could not create Startup shortcut.
    exit /b 1
)
