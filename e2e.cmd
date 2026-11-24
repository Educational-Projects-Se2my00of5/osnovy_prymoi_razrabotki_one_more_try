@echo off
setlocal
cd /d "%~dp0"

echo [e2e] Building and starting the test stack...
docker compose -f docker-compose.e2e.yml up --build --abort-on-container-exit --exit-code-from e2e
set "E2E_EXIT=%ERRORLEVEL%"

echo [e2e] Stopping the test stack...
docker compose -f docker-compose.e2e.yml down -v --remove-orphans
exit /b %E2E_EXIT%
