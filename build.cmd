@echo off
setlocal
cd /d "%~dp0"
set "PYTHON_EXE=python"
if exist ".python-path" set /p PYTHON_EXE=<".python-path"
"%PYTHON_EXE%" -u build.py %*
if errorlevel 1 exit /b 1
echo Build complete. See build\libs
