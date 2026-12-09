@echo off
title Vesper Local Voice Service (Kokoro TTS + Faster-Whisper STT)
cd /d "%~dp0"

echo [Vesper] Checking Python environment...
if not exist "venv\Scripts\python.exe" (
    echo [Vesper Error] Virtual environment not found in %~dp0venv!
    echo Please ensure Python 3.10-3.12 is installed and run setup.
    pause
    exit /b 1
)

echo [Vesper] Starting Voice Service on http://127.0.0.1:5050 ...
venv\Scripts\python.exe server.py
if %ERRORLEVEL% neq 0 (
    echo [Vesper] Service stopped with error code %ERRORLEVEL%.
    pause
)

