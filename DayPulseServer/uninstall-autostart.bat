@echo off
setlocal
set "STARTUP_LNK=%APPDATA%\Microsoft\Windows\Start Menu\Programs\Startup\DayPulseServer.lnk"

if exist "%STARTUP_LNK%" (
    del /f /q "%STARTUP_LNK%"
    echo [OK] Removed DayPulseServer from Windows Startup.
) else (
    echo DayPulseServer auto-start shortcut was not installed.
)
