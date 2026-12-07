$ErrorActionPreference = 'Stop'
$frontendDir = $PSScriptRoot
Set-Location -LiteralPath $frontendDir

if (-not (Get-Command node -ErrorAction SilentlyContinue)) { throw 'Node.js was not found. Install Node.js, reopen PowerShell, then run this script again.' }
if (-not (Get-Command npm -ErrorAction SilentlyContinue)) { throw 'npm was not found. Repair the Node.js installation, reopen PowerShell, then run this script again.' }
if (-not (Test-Path -LiteralPath (Join-Path $frontendDir 'package.json'))) { throw "package.json was not found in $frontendDir." }
if (-not (Test-Path -LiteralPath (Join-Path $frontendDir 'node_modules'))) {
    throw 'Frontend dependencies are missing. Run npm install in the frontend folder once, then rerun this script.'
}

$listenerLine = netstat -ano -p tcp | Select-String '^\s*TCP\s+127\.0\.0\.1:5173\s+\S+\s+LISTENING\s+(\d+)\s*$' | Select-Object -First 1
if ($listenerLine -and $listenerLine.Line -match 'LISTENING\s+(\d+)\s*$') {
    $listenerPid = [int]$matches[1]
    $processInfo = Get-Process -Id $listenerPid -ErrorAction SilentlyContinue
    $page = $null
    try { $page = Invoke-WebRequest -Uri 'http://127.0.0.1:5173/' -UseBasicParsing -TimeoutSec 3 } catch { }
    if ($page.StatusCode -eq 200 -and $page.Content -match '<title>Shringara Interiors') {
        Write-Host ("Shringara frontend is already running at http://localhost:5173 (PID {0})." -f $listenerPid) -ForegroundColor Green
        return
    }
    throw ("Port 5173 is occupied by PID {0} ({1}) and is not serving Shringara. No process was stopped." -f $listenerPid, $processInfo.ProcessName)
}

Write-Host 'Starting Vite at http://localhost:5173 (API requests proxy to http://localhost:8080).' -ForegroundColor Cyan
npm run dev
if ($LASTEXITCODE -ne 0) { throw "Vite exited with code $LASTEXITCODE." }
