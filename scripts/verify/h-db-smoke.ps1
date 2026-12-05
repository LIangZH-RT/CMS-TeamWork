# H database smoke check.
#
# Reads connection settings from environment variables only:
#   CMS_DB_SCHEMA / CMS_DB_USER / CMS_DB_PASSWORD
#
# Usage:
#   $env:CMS_DB_PASSWORD = '<local MySQL password>'
#   powershell -ExecutionPolicy Bypass -File scripts/verify/h-db-smoke.ps1 `
#     -MysqlExe "C:\Program Files\MySQL\MySQL Server 8.4\bin\mysql.exe"
#
# Checks:
#   1. schema exists and table count >= 17 (16 business tables + flyway_schema_history)
#   2. latest Flyway version is 11
#   3. seeded admin exists and is ENABLED
#
# ASCII-only on purpose: Windows PowerShell 5.1 reads BOM-less .ps1 files as ANSI,
# so non-ASCII text would break the parser (same rule as scripts/mysql/bootstrap-db.ps1).

[CmdletBinding()]
param(
    [string]$MysqlExe = 'C:\Program Files\MySQL\MySQL Server 8.4\bin\mysql.exe',
    [string]$Schema = $env:CMS_DB_SCHEMA,
    [string]$User = $env:CMS_DB_USER,
    [string]$Password = $env:CMS_DB_PASSWORD
)

$ErrorActionPreference = 'Stop'

if ([string]::IsNullOrWhiteSpace($Schema)) { $Schema = 'cms' }
if ([string]::IsNullOrWhiteSpace($User)) { $User = 'root' }
if ([string]::IsNullOrWhiteSpace($Password)) {
    throw 'CMS_DB_PASSWORD is not set: database credentials must come from environment variables.'
}
if (-not (Test-Path $MysqlExe)) {
    throw "mysql client not found: $MysqlExe. Use -MysqlExe to point at the real path."
}

$sql = @"
SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = '$Schema';
SELECT version FROM $Schema.flyway_schema_history ORDER BY installed_rank DESC LIMIT 1;
SELECT COUNT(*) FROM ``$Schema``.``user`` WHERE username = 'admin' AND status = 'ENABLED';
"@

$previousPwd = $env:MYSQL_PWD
$env:MYSQL_PWD = $Password
try {
    $output = & $MysqlExe -u $User --host=127.0.0.1 --default-character-set=utf8mb4 -N -B -e $sql 2>&1
    if ($LASTEXITCODE -ne 0) {
        throw "mysql failed (exit $LASTEXITCODE): $output"
    }
} finally {
    $env:MYSQL_PWD = $previousPwd
}

$lines = @($output | Where-Object { $_ -ne $null -and "$_".Trim() -ne '' })
$tableCount = [int]$lines[0]
$flywayVersion = "$($lines[1])".Trim()
$adminCount = [int]$lines[2]

$failures = @()
if ($tableCount -lt 17) { $failures += "table count $tableCount < 17" }
if ($flywayVersion -ne '11') { $failures += "latest Flyway version is $flywayVersion, expected 11" }
if ($adminCount -ne 1) { $failures += "enabled admin rows $adminCount, expected 1" }

if ($failures.Count -gt 0) {
    Write-Host ('[FAIL] ' + ($failures -join '; ')) -ForegroundColor Red
    exit 1
}

Write-Host ("[PASS] schema={0} tables={1} flyway=v{2} admin={3}" -f `
    $Schema, $tableCount, $flywayVersion, $adminCount) -ForegroundColor Green
