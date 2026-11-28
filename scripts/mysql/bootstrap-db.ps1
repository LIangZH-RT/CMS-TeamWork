<#
.SYNOPSIS
    Initialize the local CMS database: create the schema and two accounts
    (migration account + application account), then persist connection settings
    as user-level environment variables.

.DESCRIPTION
    Why this script exists: Flyway can create tables, but it cannot create the
    database or the database accounts. "One schema, two accounts" is the premise
    of schema.md section 8 and R__app_grants.sql:
      - cms_migrate: migration account, holds DDL and GRANT privileges,
                     used only by Flyway;
      - cms_app:     application account, holds only the DML privileges granted
                     by R__app_grants.sql.
    The application account has no UPDATE/DELETE on audit_log and no DELETE on
    user, so audit trails and accounts are structurally immutable (INV-04,
    BR-USER-002).

    No password is ever written into a repository file:
      - passwords come from environment variables, or are generated randomly;
      - unless -NoPersist is given, they are persisted as user-level environment
        variables and read by Spring's Environment at startup
        (see src/main/resources/application.properties).

.NOTES
    This file is intentionally ASCII-only: Windows PowerShell 5.1 reads
    BOM-less .ps1 files as ANSI, and non-ASCII comments break the parser.
    Repository text files are UTF-8 without BOM (AGENTS.md section 8).

.PARAMETER MysqlExe
    Path to the mysql client. Defaults to the MySQL 8.0 installation path.

.PARAMETER DbName
    Schema name, default cms (must match cms.db.schema).

.PARAMETER RootUser
    Account used to create the schema and the two accounts, default root.

.PARAMETER NoPersist
    Only print the environment variables; do not write them to the system.

.EXAMPLE
    powershell -ExecutionPolicy Bypass -File scripts/mysql/bootstrap-db.ps1
#>
[CmdletBinding()]
param(
    [string]$MysqlExe = 'C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe',
    [string]$DbName = 'cms',
    [string]$RootUser = 'root',
    [switch]$NoPersist
)

$ErrorActionPreference = 'Stop'

function New-RandomSecret {
    param([int]$Length = 24)
    $alphabet = 'ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789'
    $bytes = New-Object byte[] $Length
    $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
    $chars = New-Object char[] $Length
    for ($i = 0; $i -lt $Length; $i++) {
        $chars[$i] = $alphabet[$bytes[$i] % $alphabet.Length]
    }
    return -join $chars
}

function Get-Or-CreateSecret {
    param([string]$EnvName)
    $existing = [Environment]::GetEnvironmentVariable($EnvName, 'User')
    if (-not [string]::IsNullOrWhiteSpace($existing)) {
        return $existing
    }
    return New-RandomSecret
}

if (-not (Test-Path $MysqlExe)) {
    throw "mysql client not found: $MysqlExe. Use -MysqlExe or add MySQL bin to PATH."
}

Write-Host '=== CMS local database bootstrap ===' -ForegroundColor Cyan

# 1) Connection settings. Passwords come from environment variables; if absent, generate.
$appUser = if ($env:CMS_DB_APP_USER) { $env:CMS_DB_APP_USER } else { 'cms_app' }
$migrateUser = if ($env:CMS_DB_MIGRATE_USER) { $env:CMS_DB_MIGRATE_USER } else { 'cms_migrate' }
$grantHost = if ($env:CMS_DB_GRANT_HOST) { $env:CMS_DB_GRANT_HOST } else { '%' }
$appPassword = Get-Or-CreateSecret 'CMS_DB_APP_PASSWORD'
$migratePassword = Get-Or-CreateSecret 'CMS_DB_MIGRATE_PASSWORD'

$jdbcUrl = 'jdbc:mysql://127.0.0.1:3306/' + $DbName +
    '?useUnicode=true&characterEncoding=utf8&connectionTimeZone=UTC' +
    '&forceConnectionTimeZoneToSession=false&useSSL=false' +
    '&allowPublicKeyRetrieval=true&rewriteBatchedStatements=true'

$rootPassword = $env:CMS_MYSQL_ROOT_PASSWORD
if ([string]::IsNullOrWhiteSpace($rootPassword)) {
    $secure = Read-Host -AsSecureString "MySQL administrator ($RootUser) password"
    $bstr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
    try {
        $rootPassword = [Runtime.InteropServices.Marshal]::PtrToStringAuto($bstr)
    } finally {
        [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr)
    }
}
if ([string]::IsNullOrWhiteSpace($rootPassword)) {
    throw 'Administrator password must not be empty. You can preset CMS_MYSQL_ROOT_PASSWORD.'
}

# 2) Create schema and accounts. Generated passwords contain no quote characters,
#    so they can be inlined into the statements below.
$sql = @"
CREATE DATABASE IF NOT EXISTS ``$DbName``
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER IF NOT EXISTS '$migrateUser'@'$grantHost' IDENTIFIED BY '$migratePassword';
CREATE USER IF NOT EXISTS '$appUser'@'$grantHost'     IDENTIFIED BY '$appPassword';
GRANT ALL PRIVILEGES ON ``$DbName``.* TO '$migrateUser'@'$grantHost' WITH GRANT OPTION;
GRANT USAGE ON *.* TO '$appUser'@'$grantHost';
FLUSH PRIVILEGES;
"@

Write-Host "Creating schema $DbName and accounts $migrateUser / $appUser ..."
$previousPwd = $env:MYSQL_PWD
$env:MYSQL_PWD = $rootPassword
try {
    $sql | & $MysqlExe --default-character-set=utf8mb4 -u $RootUser
    if ($LASTEXITCODE -ne 0) {
        throw "mysql failed with exit code $LASTEXITCODE. Check the administrator password and the mysql path."
    }
} finally {
    $env:MYSQL_PWD = $previousPwd
}

# 3) Persist as user-level environment variables. application.properties holds no password.
$vars = [ordered]@{
    'CMS_DB_URL'              = $jdbcUrl
    'CMS_DB_SCHEMA'           = $DbName
    'CMS_DB_APP_USER'         = $appUser
    'CMS_DB_APP_PASSWORD'     = $appPassword
    'CMS_DB_MIGRATE_USER'     = $migrateUser
    'CMS_DB_MIGRATE_PASSWORD' = $migratePassword
    'CMS_DB_GRANT_HOST'       = $grantHost
}

Write-Host ''
Write-Host '=== Environment variables ===' -ForegroundColor Cyan
foreach ($key in $vars.Keys) {
    $shown = if ($key -like '*PASSWORD*') { '<set, not printed>' } else { $vars[$key] }
    Write-Host ("  {0} = {1}" -f $key, $shown)
}

if ($NoPersist) {
    Write-Host ''
    Write-Host '(-NoPersist given: nothing was written to the system.)' -ForegroundColor Yellow
} else {
    foreach ($key in $vars.Keys) {
        [Environment]::SetEnvironmentVariable($key, $vars[$key], 'User')
        Set-Item -Path ('Env:' + $key) -Value $vars[$key]
    }
    Write-Host ''
    Write-Host 'Persisted as user-level environment variables.' -ForegroundColor Green
    Write-Host 'Already-open IDE or terminal windows will not see them; reopen before starting Tomcat.' -ForegroundColor Yellow
}

Write-Host ''
Write-Host 'Next: build the WAR and deploy it to Tomcat 10.1; Flyway creates the tables' -ForegroundColor Cyan
Write-Host '      and grants the application account its table-level privileges.'
Write-Host '      See doc/be/b-auth-runbook.md'
