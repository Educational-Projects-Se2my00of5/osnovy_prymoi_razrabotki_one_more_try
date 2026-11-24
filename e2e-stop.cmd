@echo off
setlocal
cd /d "%~dp0"
echo [e2e] Stopping the test stack...
docker compose -f docker-compose.e2e.yml --profile ui down -v --remove-orphans
