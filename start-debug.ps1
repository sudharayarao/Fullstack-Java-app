# One-step start in DEBUG mode for Windows PowerShell:  .\start-debug.ps1
# Same three containers as .\start.ps1, plus debuggers and SQL logging
# (see docker-compose.debug.yml and docs/tutorial/11-debugging-in-docker.md).
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot

docker info *> $null
if ($LASTEXITCODE -ne 0) {
    Write-Host 'Docker is not running. Start Docker Desktop and try again.' -ForegroundColor Red
    exit 1
}

Write-Host 'Building and starting the app in debug mode...'
docker compose -f docker-compose.yml -f docker-compose.debug.yml up --build --detach --wait
if ($LASTEXITCODE -ne 0) { Write-Host 'Start-up failed. See: docker compose logs' -ForegroundColor Red; exit 1 }

Write-Host ''
Write-Host '  App (Angular UI, source maps):  http://localhost:4200' -ForegroundColor Green
Write-Host '  Spring Boot debugger (JDWP):    localhost:5005'
Write-Host '  Node.js debugger (inspector):   localhost:9229'
Write-Host '  MySQL:                          localhost:3307  (user contacts / password contacts)'
Write-Host ''
Write-Host '  VS Code: Run and Debug -> "Debug all tiers (Docker)"'
Write-Host '  SQL from Hibernate:   docker compose logs -f api'
Write-Host '  SQL MySQL received:   docker compose exec db sh -c "tail -f /tmp/mysql-general.log"'
Write-Host '  Back to normal mode:  .\start.ps1        Stop:  .\stop.ps1'
