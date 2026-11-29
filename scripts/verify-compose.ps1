#requires -Version 7.0
param([switch]$Reporting, [int]$Port = 18081)

$ErrorActionPreference = 'Stop'
$previousPassword = $env:DEPOTFLOW_ADMIN_PASSWORD
$previousPort = $env:APP_PORT
$env:DEPOTFLOW_ADMIN_PASSWORD = [guid]::NewGuid().ToString('N')
$env:APP_PORT = "$Port"
$project = 'depotflow-verify-' + [guid]::NewGuid().ToString('N').Substring(0, 8)
Push-Location (Split-Path -Parent $PSScriptRoot)
try {
    $compose = @('compose', '-p', $project, '-f', 'compose.yaml')
    if ($Reporting) { $compose += @('-f', 'compose.reporting.yaml') }
    docker @compose up -d --build --wait --wait-timeout 160
    if ($LASTEXITCODE -ne 0) { throw 'Verification stack failed to start.' }
    & "$PSScriptRoot/smoke-test.ps1" -BaseUrl "http://127.0.0.1:$Port" -Reporting:$Reporting
}
catch {
    docker @compose logs --tail 80 app
    throw
}
finally {
    # The random project name isolates these disposable test containers and volumes.
    docker @compose down -v
    $env:DEPOTFLOW_ADMIN_PASSWORD = $previousPassword
    $env:APP_PORT = $previousPort
    Pop-Location
}
