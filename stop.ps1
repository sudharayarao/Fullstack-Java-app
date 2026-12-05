# Stops and removes the containers. Add -v to also delete the MySQL data:  .\stop.ps1 -v
Set-Location $PSScriptRoot
docker compose down @args
