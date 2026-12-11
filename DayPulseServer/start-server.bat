@echo off
title DayPulse Personal Cloud Relay Server
set "NODE_BIN=node"
where node >nul 2>nul
if %errorlevel% neq 0 (
    if exist "C:\Program Files\nodejs\node.exe" (
        set "NODE_BIN=C:\Program Files\nodejs\node.exe"
    ) else (
        echo.
        echo [ERROR] Node.js is not installed or not in your PATH.
        echo Please install Node.js LTS from https://nodejs.org/ and run this script again.
        echo.
        pause
        exit /b 1
    )
)
cd /d "%~dp0"
"%NODE_BIN%" server.js
pause
