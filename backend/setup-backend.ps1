$ErrorActionPreference = 'Stop'
$backendDir = $PSScriptRoot
$localEnvFile = Join-Path $backendDir '.env'
$expectedDbUrl = 'jdbc:mysql://localhost:3306/shringara_interiors_db?useSSL=false&serverTimezone=UTC'

$configured = @{}
if (Test-Path -LiteralPath $localEnvFile) {
    foreach ($line in Get-Content -LiteralPath $localEnvFile) {
        if ($line -match '^\s*(DB_USERNAME|DB_PASSWORD|JWT_SECRET)\s*=(.*)$') { $configured[$matches[1]] = $matches[2] }
    }
}
foreach ($name in @('DB_USERNAME', 'DB_PASSWORD', 'JWT_SECRET')) {
    if ([string]::IsNullOrWhiteSpace($configured[$name])) {
        $value = [Environment]::GetEnvironmentVariable($name, 'Process')
        if ([string]::IsNullOrWhiteSpace($value)) { $value = [Environment]::GetEnvironmentVariable($name, 'User') }
        if (-not [string]::IsNullOrWhiteSpace($value)) { $configured[$name] = $value }
    }
}

if ([string]::IsNullOrWhiteSpace($configured['DB_USERNAME'])) { $configured['DB_USERNAME'] = 'root' }
if ([string]::IsNullOrWhiteSpace($configured['DB_PASSWORD'])) {
    $securePassword = Read-Host 'MySQL password for root' -AsSecureString
    $configured['DB_PASSWORD'] = [System.Net.NetworkCredential]::new('', $securePassword).Password
    if ([string]::IsNullOrWhiteSpace($configured['DB_PASSWORD'])) { throw 'A non-empty MySQL password is required.' }
}
if ([string]::IsNullOrWhiteSpace($configured['JWT_SECRET'])) {
    $random = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try {
        $secretBytes = New-Object byte[] 32
        $random.GetBytes($secretBytes)
        $configured['JWT_SECRET'] = [Convert]::ToBase64String($secretBytes)
    }
    finally { $random.Dispose() }
}
try {
    if ([Convert]::FromBase64String($configured['JWT_SECRET']).Length -lt 32) { throw 'JWT secret is too short.' }
}
catch { throw 'JWT_SECRET must be a Base64 key containing at least 32 bytes.' }

$settings = [ordered]@{
    SPRING_PROFILES_ACTIVE = 'mysql'
    DB_URL = $expectedDbUrl
    DB_USERNAME = $configured['DB_USERNAME']
    DB_PASSWORD = $configured['DB_PASSWORD']
    JWT_SECRET = $configured['JWT_SECRET']
}
$lines = if (Test-Path -LiteralPath $localEnvFile) { @(Get-Content -LiteralPath $localEnvFile) } else { @() }
foreach ($name in $settings.Keys) {
    $pattern = '^\s*' + [regex]::Escape($name) + '\s*='
    $replacement = $name + '=' + $settings[$name]
    $found = $false
    for ($i = 0; $i -lt $lines.Count; $i++) {
        if ($lines[$i] -match $pattern) { $lines[$i] = $replacement; $found = $true }
    }
    if (-not $found) { $lines += $replacement }
    if ($name -ne 'SPRING_PROFILES_ACTIVE') { [Environment]::SetEnvironmentVariable($name, $settings[$name], 'Process') }
}
[System.IO.File]::WriteAllLines($localEnvFile, [string[]]$lines, [System.Text.UTF8Encoding]::new($false))
$env:SPRING_PROFILES_ACTIVE = 'mysql'
Remove-Variable securePassword, secretBytes, configured -ErrorAction SilentlyContinue
Write-Host 'Setup complete. The DB password and persistent JWT secret are stored in the git-ignored backend/.env file, outside source code.' -ForegroundColor Green
