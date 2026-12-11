@echo off
title DayPulse Cloudflare Tunnel (Public HTTPS)
setlocal enabledelayedexpansion
cd /d "%~dp0"

set "CF_BIN=cloudflared"
where cloudflared >nul 2>nul
if %errorlevel% neq 0 (
    if exist "C:\Program Files (x86)\cloudflared\cloudflared.exe" (
        set "CF_BIN=C:\Program Files (x86)\cloudflared\cloudflared.exe"
    ) else if exist "C:\Program Files\cloudflared\cloudflared.exe" (
        set "CF_BIN=C:\Program Files\cloudflared\cloudflared.exe"
    ) else (
        echo.
        echo [ERROR] cloudflared is not installed yet.
        echo Install it in PowerShell with:
        echo     winget install --id Cloudflare.cloudflared
        echo Or download from: https://developers.cloudflare.com/cloudflare-one/connections/connect-networks/downloads/
        echo.
        pause
        exit /b 1
    )
)

set "TOKEN_FILE=%~dp0data\cloudflare-token.txt"
if exist "%TOKEN_FILE%" (
    set /p CF_TOKEN=<"%TOKEN_FILE%"
    if not "!CF_TOKEN!"=="" (
        echo.
        echo ======================================================
        echo   DayPulse Cloudflare Named Tunnel (Custom Domain)
        echo ======================================================
        echo Connecting your PC server ^(localhost:8787^) to your Cloudflare domain...
        echo Keep start-server.bat running alongside this window.
        echo.
        "%CF_BIN%" tunnel run --token "!CF_TOKEN!"
        pause
        exit /b 0
    )
)

echo.
echo ======================================================
echo   DayPulse Cloudflare Quick Tunnel (Temporary HTTPS)
echo ======================================================
echo No data\cloudflare-token.txt found, starting a free temporary HTTPS tunnel.
echo Copy the https://....trycloudflare.com URL printed below into:
echo   DayPulse -^> Chat -^> Settings -^> Personal Cloud Server
echo.
echo Tip: When you buy a domain later, paste your Cloudflare Tunnel token into
echo      data\cloudflare-token.txt and re-run this script for a permanent URL.
echo.
"%CF_BIN%" tunnel --url http://localhost:8787
pause
