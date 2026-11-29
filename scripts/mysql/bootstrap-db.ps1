<#
.SYNOPSIS
    Create the local CMS database and persist the connection settings as
    user-level environment variables.

.DESCRIPTION
    Flyway can create tables, but it cannot create the database itself.
    That is all this script does: create the schema, then persist the JDBC URL /
    schema / user / password so the application picks them up from the environment
    (application.properties only contains ${CMS_DB_...} placeholders).

    Deliberately SINGLE ACCOUNT (2026-11-29): there is no shared database in this
    project, everyone develops against their own local MySQL, usually as root.
    The former "cms_migrate + cms_app + R__app_grants.sql" split has been removed;
    the constraints it enforced (audit log append-only, RBAC read-only at runtime,
    no DELETE on logically-deleted tables) are now enforced in the service layer.

.NOTES
    ASCII-only on purpose: Windows PowerShell 5.1 reads BOM-less .ps1 files as
    ANSI, so non-ASCII text would break the parser.
    Repository text files are UTF-8 without BOM (AGENTS.md section 8).

.PARAMETER MysqlExe
    Path to the mysql client. Defaults to the MySQL 8.0 installation path.

.PARAMETER DbName
    Schema name, default cms (must match cms.db.schema).

.PARAMETER DbUser
    Account the application will use, default root (local development only).

.PARAMETER RootUser
    Account used to CREATE the schema, default root.

.PARAMETER NoPersist
    Only print the environment variables; do not write them to the system.

.EXAMPLE
    $env:CMS_MYSQL_ROOT_PASSWORD = '<your root password>'
    powershell -ExecutionPolicy Bypass -File scripts/mysql/bootstrap-db.ps1
#>
[CmdletBinding()]
param(
    [string]$MysqlExe = 'C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe',
    [string]$DbName = 'cms',
    [string]$DbUser = 'root',
    [string]$RootUser = 'root',
    [switch]$NoPersist
)

$ErrorActionPreference = 'Stop'

if (-not (Test-Path $MysqlExe)) {
    throw "mysql client not found: $MysqlExe. Use -MysqlExe or add MySQL bin to PATH."
}

Write-Host '=== CMS local database bootstrap (single account) ===' -ForegroundColor Cyan

$dbPassword = $env:CMS_DB_PASSWORD
$rootPassword = $env:CMS_MYSQL_ROOT_PASSWORD
if ([string]::IsNullOrWhiteSpace($rootPassword)) {
    $secure = Read-Host -AsSecureString "MySQL password for '$RootUser'"
    $bstr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
    try {
        $rootPassword = [Runtime.InteropServices.Marshal]::PtrToStringAuto($bstr)
    } finally {
        [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr)
    }
}
if ([string]::IsNullOrWhiteSpace($dbPassword)) {
    # Local development: the app and the admin account are the same account.
    $dbPassword = $rootPassword
}
if ([string]::IsNullOrWhiteSpace($rootPassword)) {
    throw 'Password must not be empty. You can preset CMS_MYSQL_ROOT_PASSWORD.'
}

Write-Host "Creating schema $DbName ..."
$previousPwd = $env:MYSQL_PWD
$env:MYSQL_PWD = $rootPassword
try {
    $sql = "CREATE DATABASE IF NOT EXISTS ``$DbName`` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;"
    $sql | & $MysqlExe --default-character-set=utf8mb4 -u $RootUser --host=127.0.0.1
    if ($LASTEXITCODE -ne 0) {
        throw "mysql failed with exit code $LASTEXITCODE. Check the password and the mysql path."
    }
} finally {
    $env:MYSQL_PWD = $previousPwd
}

$jdbcUrl = 'jdbc:mysql://127.0.0.1:3306/' + $DbName +
    '?useUnicode=true&characterEncoding=utf8&connectionTimeZone=UTC' +
    '&forceConnectionTimeZoneToSession=false&useSSL=false' +
    '&allowPublicKeyRetrieval=true&rewriteBatchedStatements=true'

$vars = [ordered]@{
    'CMS_DB_URL'      = $jdbcUrl
    'CMS_DB_SCHEMA'   = $DbName
    'CMS_DB_USER'     = $DbUser
    'CMS_DB_PASSWORD' = $dbPassword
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
Write-Host 'Next: deploy target/ROOT.war into Tomcat 10.1 webapps/ so the app is served at "/".'
Write-Host '      Flyway applies V1..V3 on startup. See doc/be/b-auth-runbook.md'
