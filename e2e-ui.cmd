@echo off
setlocal
cd /d "%~dp0"

echo [e2e] Building and starting UI Mode...
docker compose -f docker-compose.e2e.yml --profile ui up -d --build db server client e2e-ui
if errorlevel 1 exit /b 1

echo [e2e] Waiting for http://localhost:9323 ...
powershell -NoProfile -Command "$ok=$false; for($i=0;$i -lt 90;$i++){ try { if((Invoke-WebRequest 'http://localhost:9323' -UseBasicParsing -TimeoutSec 2).StatusCode -eq 200){$ok=$true;break} } catch {}; Start-Sleep -Seconds 1 }; if(-not $ok){ exit 1 }"
if errorlevel 1 (
  echo [e2e] UI Mode did not start. Recent logs:
  docker compose -f docker-compose.e2e.yml logs e2e-ui
  exit /b 1
)

start "" "http://localhost:9323"
echo [e2e] UI Mode is available at http://localhost:9323
echo [e2e] Run the tests in the browser, then stop the stack with e2e-stop.cmd
