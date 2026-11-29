#requires -Version 7.0
param([switch]$Reporting)

$ErrorActionPreference = 'Stop'
$previousPassword = $env:DEPOTFLOW_ADMIN_PASSWORD
Push-Location (Split-Path -Parent $PSScriptRoot)
try {
    if (-not $env:DEPOTFLOW_ADMIN_PASSWORD) {
        $password = Read-Host 'Admin password on first launch (leave blank if admin already exists)' -MaskInput
        if ($password -and ($password.Length -lt 12 -or [Text.Encoding]::UTF8.GetByteCount($password) -gt 72)) {
            throw 'Use at least 12 characters and at most 72 UTF-8 bytes.'
        }
        $env:DEPOTFLOW_ADMIN_PASSWORD = $password
    }
    $compose = @('compose', '-f', 'compose.yaml')
    if ($Reporting) { $compose += @('-f', 'compose.reporting.yaml') }
    docker @compose up -d --build --wait
    if ($LASTEXITCODE -ne 0) { throw 'Docker Compose did not start the application.' }
    $port = if ($env:APP_PORT) { $env:APP_PORT } else { '18080' }
    "Dashboard: http://127.0.0.1:$port/dashboard/"
}
finally {
    $env:DEPOTFLOW_ADMIN_PASSWORD = $previousPassword
    Pop-Location
}
