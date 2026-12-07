$ErrorActionPreference = 'Stop'
$backendDir = $PSScriptRoot
$expectedDbUrl = 'jdbc:mysql://localhost:3306/shringara_interiors_db?useSSL=false&serverTimezone=UTC'
$logDir = Join-Path $backendDir 'logs'
$null = New-Item -ItemType Directory -Path $logDir -Force
$logFile = Join-Path $logDir ("backend-{0}.log" -f (Get-Date -Format 'yyyyMMdd-HHmmss'))
Push-Location $backendDir
try {
    $env:SPRING_PROFILES_ACTIVE = 'mysql'
    $env:DB_URL = $expectedDbUrl
    if ([string]::IsNullOrWhiteSpace($env:DB_USERNAME)) { $env:DB_USERNAME = 'root' }

    $localEnvFile = Join-Path $backendDir '.env'
    $localSettings = @{}
    if (Test-Path -LiteralPath $localEnvFile) {
        foreach ($line in Get-Content -LiteralPath $localEnvFile) {
            if ($line -match '^\s*(DB_URL|DB_USERNAME|DB_PASSWORD|JWT_SECRET|CORS_ALLOWED_ORIGINS|MAIL_HOST|MAIL_PORT|MAIL_USERNAME|MAIL_PASSWORD|MAIL_FROM|MAIL_SMTP_AUTH|MAIL_SMTP_STARTTLS|GROQ_API_KEY)\s*=(.*)$') {
                $name = $matches[1]
                $value = $matches[2]
                $localSettings[$name] = $value
            }
        }
    }
    if ($localSettings.ContainsKey('MAIL_PASSWORD')) {
        $localSettings['MAIL_PASSWORD'] = [regex]::Replace([string]$localSettings['MAIL_PASSWORD'], '\s', '')
    }

    foreach ($name in @('DB_USERNAME', 'DB_PASSWORD', 'JWT_SECRET', 'CORS_ALLOWED_ORIGINS', 'MAIL_HOST', 'MAIL_PORT', 'MAIL_USERNAME', 'MAIL_PASSWORD', 'MAIL_FROM', 'MAIL_SMTP_AUTH', 'MAIL_SMTP_STARTTLS', 'GROQ_API_KEY')) {
        if (-not [string]::IsNullOrWhiteSpace($localSettings[$name])) {
            # The ignored local config is canonical so a transient process JWT_SECRET cannot rotate tokens.
            [Environment]::SetEnvironmentVariable($name, $localSettings[$name], 'Process')
        }
        elseif ([string]::IsNullOrWhiteSpace([Environment]::GetEnvironmentVariable($name, 'Process'))) {
            $stored = [Environment]::GetEnvironmentVariable($name, 'User')
            if (-not [string]::IsNullOrWhiteSpace($stored)) { [Environment]::SetEnvironmentVariable($name, $stored, 'Process') }
        }
    }
    if ($env:DB_USERNAME -ne 'root') { throw 'DB_USERNAME must be root for this local database setup.' }
    if ([string]::IsNullOrWhiteSpace($env:DB_PASSWORD)) {
        $securePassword = Read-Host 'MySQL password for root' -AsSecureString
        $env:DB_PASSWORD = [System.Net.NetworkCredential]::new('', $securePassword).Password
        if ([string]::IsNullOrWhiteSpace($env:DB_PASSWORD)) { throw 'A non-empty MySQL password is required.' }
        Write-Host 'MySQL password accepted.' -ForegroundColor Green
    }

    if ([string]::IsNullOrWhiteSpace($env:JWT_SECRET)) {
        $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
        try {
            $secretBytes = New-Object byte[] 32
            $rng.GetBytes($secretBytes)
            $env:JWT_SECRET = [Convert]::ToBase64String($secretBytes)
        }
        finally { $rng.Dispose() }
        Write-Host 'Created a persistent JWT signing key.' -ForegroundColor Green
    }
    try {
        if ([Convert]::FromBase64String($env:JWT_SECRET).Length -lt 32) { throw 'JWT_SECRET must contain at least 32 bytes.' }
    }
    catch { throw 'JWT_SECRET must be a Base64-encoded key containing at least 32 bytes. It is stored outside the project.' }

    $settingsToPersist = [ordered]@{ DB_URL = $expectedDbUrl; DB_USERNAME = $env:DB_USERNAME; DB_PASSWORD = $env:DB_PASSWORD; JWT_SECRET = $env:JWT_SECRET }
    $envLines = if (Test-Path -LiteralPath $localEnvFile) { @(Get-Content -LiteralPath $localEnvFile) } else { @() }
    if ($localSettings.ContainsKey('MAIL_PASSWORD')) {
        for ($i = 0; $i -lt $envLines.Count; $i++) {
            if ($envLines[$i] -match '^\s*MAIL_PASSWORD\s*=') { $envLines[$i] = 'MAIL_PASSWORD=' + $localSettings['MAIL_PASSWORD'] }
        }
    }
    foreach ($name in $settingsToPersist.Keys) {
        $pattern = '^\s*' + [regex]::Escape($name) + '\s*='
        $replacement = $name + '=' + $settingsToPersist[$name]
        $found = $false
        for ($i = 0; $i -lt $envLines.Count; $i++) {
            if ($envLines[$i] -match $pattern) { $envLines[$i] = $replacement; $found = $true }
        }
        if (-not $found) { $envLines += $replacement }
    }
    [System.IO.File]::WriteAllLines($localEnvFile, [string[]]$envLines, [System.Text.UTF8Encoding]::new($false))

    if (-not (Get-Command java -ErrorAction SilentlyContinue)) { throw 'Java 21 or newer is required. Install Java and reopen PowerShell.' }
    $maven = Join-Path $backendDir '.tools\apache-maven-3.9.9\bin\mvn.cmd'
    if (-not (Test-Path -LiteralPath $maven)) { throw "Bundled Maven was not found at $maven." }
    $mysql = Get-Command mysql.exe -ErrorAction SilentlyContinue
    if (-not $mysql) { throw 'mysql.exe was not found. Install the MySQL command-line client.' }
    if (-not (Test-NetConnection localhost -Port 3306 -InformationLevel Quiet)) { throw 'MySQL is not accepting connections on localhost:3306. Start the MySQL service and retry.' }

    $previousMysqlPassword = [Environment]::GetEnvironmentVariable('MYSQL_PWD', 'Process')
    try {
        $env:MYSQL_PWD = $env:DB_PASSWORD
        $check = & $mysql.Source --protocol=tcp --host=localhost --port=3306 --user=$env:DB_USERNAME --database=shringara_interiors_db --batch --skip-column-names -e 'SELECT 1'
        if ($LASTEXITCODE -ne 0 -or ($check | Select-Object -First 1) -ne '1') { throw 'MySQL login or access to shringara_interiors_db failed. Check the root password and database.' }
    }
    finally {
        if ($null -eq $previousMysqlPassword) { Remove-Item Env:\MYSQL_PWD -ErrorAction SilentlyContinue }
        else { $env:MYSQL_PWD = $previousMysqlPassword }
    }
    Write-Host 'MySQL connection verified for shringara_interiors_db.' -ForegroundColor Green

    $listenerLine = netstat -ano -p tcp | Select-String '^\s*TCP\s+\S+:8080\s+\S+\s+LISTENING\s+(\d+)\s*$' | Select-Object -First 1
    if ($listenerLine -and $listenerLine.Line -match 'LISTENING\s+(\d+)\s*$') {
        $listenerPid = [int]$matches[1]
        $processInfo = Get-Process -Id $listenerPid -ErrorAction SilentlyContinue
        $health = $null
        try { $health = Invoke-RestMethod -Uri 'http://localhost:8080/api/health' -TimeoutSec 3 } catch { }
        $currentHealth = $health.application -eq 'Shringara Interiors' -and $health.status -eq 'UP' -and $health.database -eq 'CONNECTED'
        $legacyHealth = $health.service -eq 'shringara-interiors' -and $health.status -eq 'UP' -and $health.database -eq 'UP'
        $bannerProbeStatus = 0
        try {
            $null = Invoke-WebRequest -Uri 'http://localhost:8080/api/banners' -UseBasicParsing -TimeoutSec 3
            $bannerProbeStatus = 200
        }
        catch {
            if ($_.Exception.Response) { $bannerProbeStatus = [int]$_.Exception.Response.StatusCode }
        }
        $registrationProbeStatus = 0
        try {
            $null = Invoke-WebRequest -Uri 'http://localhost:8080/api/auth/register' -Method Post -ContentType 'application/json' -Body '{"username":"x","email":"invalid","password":"short"}' -UseBasicParsing -TimeoutSec 3
            $registrationProbeStatus = 200
        }
        catch {
            if ($_.Exception.Response) { $registrationProbeStatus = [int]$_.Exception.Response.StatusCode }
        }
        $anonymousRegistrationAllowed = $registrationProbeStatus -eq 400
        if ($currentHealth -or $legacyHealth) {
            if ($bannerProbeStatus -ne 200) {
                throw ("Port 8080 is running a healthy but outdated Shringara backend (PID {0}); /api/banners returned HTTP {1}. Stop that backend and rerun this script to load the current commerce features. No process was stopped." -f $listenerPid, $bannerProbeStatus)
            }
            if (-not $anonymousRegistrationAllowed) {
                throw ("Port 8080 is occupied by PID {0} ({1}) and passes the health check, but anonymous registration returned HTTP {2}. Stop that backend and rerun this script to load the current security configuration. No process was stopped." -f $listenerPid, $processInfo.ProcessName, $registrationProbeStatus)
            }
            # The healthy process may be an older build. Bring the additive feature
            # schema forward before returning so the next backend start can use it.
            $previousMysqlPassword = [Environment]::GetEnvironmentVariable('MYSQL_PWD', 'Process')
            try {
                $env:MYSQL_PWD = $env:DB_PASSWORD
                $featureTableCount = & $mysql.Source --protocol=tcp --host=localhost --port=3306 --user=$env:DB_USERNAME --database=shringara_interiors_db --batch --skip-column-names -e "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE() AND table_name IN ('collection_products','banners','coupons','coupon_redemptions','product_reviews','notifications')"
                $featureColumnCount = & $mysql.Source --protocol=tcp --host=localhost --port=3306 --user=$env:DB_USERNAME --database=shringara_interiors_db --batch --skip-column-names -e "SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND ((table_name='collections' AND column_name='is_active') OR (table_name='orders' AND column_name IN ('discount_amount','coupon_code')) OR (table_name='payments' AND column_name IN ('discount_amount','coupon_code')))"
                if ($LASTEXITCODE -ne 0) { throw 'Could not inspect the project database for admin commerce features.' }
                if ([int]$featureTableCount -eq 0 -and [int]$featureColumnCount -eq 0) {
                    $migration = Join-Path $backendDir 'database\migrations\2026-12-05-admin-commerce-features.sql'
                    Get-Content -Raw -LiteralPath $migration | & $mysql.Source --protocol=tcp --host=localhost --port=3306 --user=$env:DB_USERNAME --database=shringara_interiors_db
                    if ($LASTEXITCODE -ne 0) { throw 'The admin commerce database migration failed. Review the MySQL output above.' }
                    Write-Host 'Applied the admin commerce features migration.' -ForegroundColor Green
                }
                elseif ([int]$featureTableCount -ne 6 -or [int]$featureColumnCount -ne 5) {
                    throw 'The admin commerce database migration appears incomplete. Inspect database/migrations/2026-12-05-admin-commerce-features.sql before retrying.'
                }
                else { Write-Host 'Admin commerce database migration already applied.' -ForegroundColor Green }
                $v3Tables = & $mysql.Source --protocol=tcp --host=localhost --port=3306 --user=$env:DB_USERNAME --database=shringara_interiors_db --batch --skip-column-names -e "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name IN ('delivery_history','store_settings','return_requests')"
                $deliveryColumns = & $mysql.Source --protocol=tcp --host=localhost --port=3306 --user=$env:DB_USERNAME --database=shringara_interiors_db --batch --skip-column-names -e "SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='orders' AND column_name IN ('delivery_status','tracking_number','courier_name','estimated_delivery_at')"
                if ($LASTEXITCODE -ne 0) { throw 'Could not inspect the project database for settings, delivery, and returns.' }
                if ([int]$v3Tables -eq 0 -and [int]$deliveryColumns -eq 0) {
                    foreach ($name in @('2026-12-06-admin-delivery-management.sql','2026-12-06-store-settings.sql','2026-12-06-return-requests.sql')) {
                        $migration = Join-Path $backendDir ('database\migrations\' + $name)
                        Get-Content -Raw -LiteralPath $migration | & $mysql.Source --protocol=tcp --host=localhost --port=3306 --user=$env:DB_USERNAME --database=shringara_interiors_db
                        if ($LASTEXITCODE -ne 0) { throw "The $name database migration failed. Review the MySQL output above." }
                    }
                }
                elseif ([int]$v3Tables -ne 3 -or [int]$deliveryColumns -ne 4) { throw 'The settings, delivery, and returns migrations are incomplete. Inspect the 2026-12-06 migrations before retrying.' }
            }
            finally {
                if ($null -eq $previousMysqlPassword) { Remove-Item Env:\MYSQL_PWD -ErrorAction SilentlyContinue }
                else { $env:MYSQL_PWD = $previousMysqlPassword }
            }
            Write-Host ("Shringara backend is already healthy on port 8080 (PID {0})." -f $listenerPid) -ForegroundColor Green
            return
        }
        throw ("Port 8080 is occupied by PID {0} ({1}) and is not a healthy Shringara backend. No process was stopped." -f $listenerPid, $processInfo.ProcessName)
    }

    # Apply the versioned auth migration when an older local database is missing it.
    $env:MYSQL_PWD = $env:DB_PASSWORD
    try {
        $tableCount = & $mysql.Source --protocol=tcp --host=localhost --port=3306 --user=$env:DB_USERNAME --database=shringara_interiors_db --batch --skip-column-names -e "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE() AND table_name = 'auth_challenges'"
        if ($LASTEXITCODE -ne 0) { throw 'Could not inspect the project database for the auth migration.' }
        if ([int]$tableCount -eq 0) {
            $migration = Join-Path $backendDir 'database\migrations\2026-12-02-auth-challenges.sql'
            Get-Content -Raw -LiteralPath $migration | & $mysql.Source --protocol=tcp --host=localhost --port=3306 --user=$env:DB_USERNAME --database=shringara_interiors_db
            if ($LASTEXITCODE -ne 0) { throw 'The auth-challenges database migration failed. Review the MySQL output above.' }
            Write-Host 'Applied missing auth_challenges database migration.' -ForegroundColor Green
        }
        $featureTableCount = & $mysql.Source --protocol=tcp --host=localhost --port=3306 --user=$env:DB_USERNAME --database=shringara_interiors_db --batch --skip-column-names -e "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE() AND table_name IN ('collection_products','banners','coupons','coupon_redemptions','product_reviews','notifications')"
        $featureColumnCount = & $mysql.Source --protocol=tcp --host=localhost --port=3306 --user=$env:DB_USERNAME --database=shringara_interiors_db --batch --skip-column-names -e "SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND ((table_name='collections' AND column_name='is_active') OR (table_name='orders' AND column_name IN ('discount_amount','coupon_code')) OR (table_name='payments' AND column_name IN ('discount_amount','coupon_code')))"
        if ($LASTEXITCODE -ne 0) { throw 'Could not inspect the project database for admin commerce features.' }
        if ([int]$featureTableCount -eq 0 -and [int]$featureColumnCount -eq 0) {
            $migration = Join-Path $backendDir 'database\migrations\2026-12-05-admin-commerce-features.sql'
            Get-Content -Raw -LiteralPath $migration | & $mysql.Source --protocol=tcp --host=localhost --port=3306 --user=$env:DB_USERNAME --database=shringara_interiors_db
            if ($LASTEXITCODE -ne 0) { throw 'The admin commerce database migration failed. Review the MySQL output above.' }
            Write-Host 'Applied the admin commerce features migration.' -ForegroundColor Green
        }
        elseif ([int]$featureTableCount -ne 6 -or [int]$featureColumnCount -ne 5) {
            throw 'The admin commerce database migration appears incomplete. Inspect database/migrations/2026-12-05-admin-commerce-features.sql before retrying.'
        }
        else { Write-Host 'Admin commerce database migration already applied.' -ForegroundColor Green }
        $v3Tables = & $mysql.Source --protocol=tcp --host=localhost --port=3306 --user=$env:DB_USERNAME --database=shringara_interiors_db --batch --skip-column-names -e "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name IN ('delivery_history','store_settings','return_requests')"
        $deliveryColumns = & $mysql.Source --protocol=tcp --host=localhost --port=3306 --user=$env:DB_USERNAME --database=shringara_interiors_db --batch --skip-column-names -e "SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='orders' AND column_name IN ('delivery_status','tracking_number','courier_name','estimated_delivery_at')"
        if ($LASTEXITCODE -ne 0) { throw 'Could not inspect the project database for settings, delivery, and returns.' }
        if ([int]$v3Tables -eq 0 -and [int]$deliveryColumns -eq 0) {
            foreach ($name in @('2026-12-06-admin-delivery-management.sql','2026-12-06-store-settings.sql','2026-12-06-return-requests.sql')) {
                $migration = Join-Path $backendDir ('database\migrations\' + $name)
                Get-Content -Raw -LiteralPath $migration | & $mysql.Source --protocol=tcp --host=localhost --port=3306 --user=$env:DB_USERNAME --database=shringara_interiors_db
                if ($LASTEXITCODE -ne 0) { throw "The $name database migration failed. Review the MySQL output above." }
            }
        }
        elseif ([int]$v3Tables -ne 3 -or [int]$deliveryColumns -ne 4) { throw 'The settings, delivery, and returns migrations are incomplete. Inspect the 2026-12-06 migrations before retrying.' }
    }
    finally { Remove-Item Env:\MYSQL_PWD -ErrorAction SilentlyContinue }

    $repo = Join-Path $backendDir '.m2\repository'
    Write-Host 'Starting Spring Boot on port 8080. Startup output is also saved to:' -ForegroundColor Cyan
    Write-Host $logFile -ForegroundColor Cyan
    $previousErrorAction = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try {
        & $maven "-Dmaven.repo.local=$repo" spring-boot:run 2>&1 | Tee-Object -FilePath $logFile
        $mavenExitCode = $LASTEXITCODE
    }
    finally { $ErrorActionPreference = $previousErrorAction }
    if ($mavenExitCode -ne 0) { throw "Spring Boot exited with code $mavenExitCode. Read $logFile for the startup error." }
}
catch {
    Write-Host ("Backend startup failed: {0}" -f $_.Exception.Message) -ForegroundColor Red
    if (Test-Path -LiteralPath $logFile) { Write-Host "Startup log: $logFile" -ForegroundColor Yellow }
    exit 1
}
finally { Pop-Location }
