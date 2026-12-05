# One-step start for Windows PowerShell:  .\start.ps1
# Builds the three images, starts MySQL -> Spring Boot -> Node.js in order,
# and waits until every health check passes.
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot

docker info *> $null
if ($LASTEXITCODE -ne 0) {
    Write-Host 'Docker is not running. Start Docker Desktop and try again.' -ForegroundColor Red
    exit 1
}

Write-Host 'Building and starting MySQL, Spring Boot and the Node.js UI server...'
docker compose up --build --detach --wait
if ($LASTEXITCODE -ne 0) { Write-Host 'Start-up failed. See: docker compose logs' -ForegroundColor Red; exit 1 }

Write-Host ''
Write-Host '  App (Angular UI):  http://localhost:4200' -ForegroundColor Green
Write-Host '  REST API:          http://localhost:8080/api/contacts'
Write-Host '  API health:        http://localhost:8080/actuator/health'
Write-Host '  MySQL:             localhost:3307  (user contacts / password contacts)'
Write-Host ''
Write-Host '  Logs:  docker compose logs -f      Stop:  .\stop.ps1'
Start-Process 'http://localhost:4200'
