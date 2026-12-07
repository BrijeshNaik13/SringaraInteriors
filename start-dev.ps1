$ErrorActionPreference = 'Stop'

$root = $PSScriptRoot
$backend = Join-Path $root 'backend'
$frontend = Join-Path $root 'frontend'
$backendScript = Join-Path $backend 'run-backend.ps1'
$setupScript = Join-Path $backend 'setup-backend.ps1'

if (-not (Get-Command java -ErrorAction SilentlyContinue)) {
    throw 'Java 21 or newer is required. Install Java, reopen PowerShell, then run .\start-dev.ps1 again.'
}
if (-not (Get-Command npm -ErrorAction SilentlyContinue)) {
    throw 'Node.js and npm are required. Install Node.js, reopen PowerShell, then run .\start-dev.ps1 again.'
}

if (-not (Test-NetConnection 127.0.0.1 -Port 3306 -InformationLevel Quiet)) {
    throw 'MySQL is not accepting connections on localhost:3306. Start your MySQL service, then run .\start-dev.ps1 again.'
}

$configured = @{}
$localEnv = Join-Path $backend '.env'
if (Test-Path -LiteralPath $localEnv) {
    foreach ($line in Get-Content -LiteralPath $localEnv) {
        if ($line -match '^\s*(DB_URL|DB_USERNAME|DB_PASSWORD|JWT_SECRET)\s*=\s*(.+?)\s*$') {
            $configured[$matches[1]] = $matches[2].Trim('"', "'")
        }
    }
}
$requiredSettings = @('DB_URL', 'DB_USERNAME', 'DB_PASSWORD', 'JWT_SECRET')
foreach ($name in $requiredSettings) {
    if (-not $configured[$name]) { $configured[$name] = [Environment]::GetEnvironmentVariable($name, 'User') }
    if (-not $configured[$name]) { $configured[$name] = [Environment]::GetEnvironmentVariable($name, 'Process') }
}
$missingSettings = @($requiredSettings | Where-Object { -not $configured[$_] })
if ($missingSettings.Count -gt 0) {
    Write-Host 'Backend database credentials are not configured. Setup will ask for the MySQL root password securely and save it in the git-ignored backend/.env file.' -ForegroundColor Yellow
    & $setupScript
    if ($LASTEXITCODE -and $LASTEXITCODE -ne 0) { throw 'Backend setup did not complete.' }
}

$apiReady = $false
try {
    $health = Invoke-RestMethod -Uri 'http://localhost:8080/api/health' -TimeoutSec 3
    $apiReady = $health.status -eq 'UP' -and (($health.application -eq 'Shringara Interiors' -and $health.database -eq 'CONNECTED') -or ($health.service -eq 'shringara-interiors' -and $health.database -eq 'UP'))
} catch { }

if (-not $apiReady) {
    $listenerLine = netstat -ano -p tcp | Select-String '^\s*TCP\s+\S+:8080\s+\S+\s+LISTENING\s+(\d+)\s*$' | Select-Object -First 1
    if ($listenerLine -and $listenerLine.Line -match 'LISTENING\s+(\d+)\s*$') {
        $listenerPid = [int]$matches[1]
        $processInfo = Get-Process -Id $listenerPid -ErrorAction SilentlyContinue
        throw ("Port 8080 is occupied by PID {0} ({1}), and it is not the healthy Shringara API. No process was stopped." -f $listenerPid, $processInfo.ProcessName)
    }
    Start-Process -FilePath 'powershell.exe' -WorkingDirectory $backend -ArgumentList @('-NoExit', '-ExecutionPolicy', 'Bypass', '-File', $backendScript) | Out-Null
    Write-Host 'Backend is starting in a new PowerShell window. Waiting for its health check...' -ForegroundColor Cyan
    $deadline = (Get-Date).AddMinutes(2)
    do {
        Start-Sleep -Seconds 2
        try {
            $health = Invoke-RestMethod -Uri 'http://localhost:8080/api/health' -TimeoutSec 3
            $apiReady = $health.status -eq 'UP' -and (($health.application -eq 'Shringara Interiors' -and $health.database -eq 'CONNECTED') -or ($health.service -eq 'shringara-interiors' -and $health.database -eq 'UP'))
        } catch { }
    } while (-not $apiReady -and (Get-Date) -lt $deadline)
    if (-not $apiReady) {
        throw 'The backend did not become healthy within two minutes. Read the backend PowerShell window for the database/schema error, fix it, then rerun .\start-dev.ps1.'
    }
} else {
    Write-Host 'Backend health check passed at http://localhost:8080/api/health.' -ForegroundColor Green
}

if (Test-NetConnection 127.0.0.1 -Port 5173 -InformationLevel Quiet) {
    Write-Host 'Frontend is already listening at http://localhost:5173.' -ForegroundColor Green
} else {
    Start-Process -FilePath 'powershell.exe' -WorkingDirectory $frontend -ArgumentList @('-NoExit', '-ExecutionPolicy', 'Bypass', '-File', (Join-Path $frontend 'run-frontend.ps1')) | Out-Null
    Write-Host 'Frontend is starting at http://localhost:5173.' -ForegroundColor Green
}
Write-Host 'Keep the backend and frontend server windows open while developing.' -ForegroundColor Green
