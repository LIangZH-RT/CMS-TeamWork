# H API smoke check.
#
# Requires a running CMS backend and the seeded admin account.
# Reads the login name/password from environment variables by default:
#   CMS_API_BASE      default http://127.0.0.1:8080
#   CMS_ADMIN_USER    default admin
#   CMS_ADMIN_PASSWORD
#
# Usage:
#   $env:CMS_ADMIN_PASSWORD = 'Admin@12345'
#   powershell -ExecutionPolicy Bypass -File scripts/verify/h-api-smoke.ps1
#
# Checks:
#   1. GET /api/health -> 200, code 0, database UP
#   2. POST /api/auth/login -> 200, role ADMIN
#   3. GET /api/admin/operation-logs -> 200, data.items is an array
#   4. GET /api/articles/1/audit-logs -> 200 or 404, never 401/500
#   5. GET /api/admin/operation-logs?sort=id,asc -> 400, code 40018
#
# ASCII-only on purpose: Windows PowerShell 5.1 reads BOM-less .ps1 files as ANSI.

[CmdletBinding()]
param(
    [string]$BaseUrl = $(if ($env:CMS_API_BASE) { $env:CMS_API_BASE } else { 'http://127.0.0.1:8080' }),
    [string]$AdminUser = $(if ($env:CMS_ADMIN_USER) { $env:CMS_ADMIN_USER } else { 'admin' }),
    [string]$AdminPassword = $env:CMS_ADMIN_PASSWORD
)

$ErrorActionPreference = 'Stop'

if ([string]::IsNullOrWhiteSpace($AdminPassword)) {
    throw 'CMS_ADMIN_PASSWORD is not set: pass -AdminPassword or set the environment variable.'
}

$results = @()

function Add-Result([string]$name, [bool]$ok, [string]$detail) {
    $script:results += [pscustomobject]@{ Name = $name; Ok = $ok; Detail = $detail }
    $tag = if ($ok) { '[PASS]' } else { '[FAIL]' }
    Write-Host ("{0} {1}: {2}" -f $tag, $name, $detail)
}

function Get-ResponseBody($response) {
    if ($response -is [byte[]]) { return [Text.Encoding]::UTF8.GetString($response) }
    return [string]$response.Content
}

# 1. health
try {
    $r = Invoke-WebRequest -Uri "$BaseUrl/api/health" -UseBasicParsing -TimeoutSec 5
    $j = (Get-ResponseBody $r) | ConvertFrom-Json
    $ok = ($r.StatusCode -eq 200 -and $j.code -eq 0 -and $j.data.database -eq 'UP')
    Add-Result 'health' $ok ("http={0} code={1} database={2}" -f $r.StatusCode, $j.code, $j.data.database)
} catch {
    Add-Result 'health' $false $_.Exception.Message
}

# 2. login
$session = New-Object Microsoft.PowerShell.Commands.WebRequestSession
try {
    $loginBody = @{ username = $AdminUser; password = $AdminPassword } | ConvertTo-Json -Compress
    $r = Invoke-WebRequest -Uri "$BaseUrl/api/auth/login" -Method Post `
        -ContentType 'application/json' -Body $loginBody -WebSession $session -UseBasicParsing -TimeoutSec 5
    $j = (Get-ResponseBody $r) | ConvertFrom-Json
    $ok = ($r.StatusCode -eq 200 -and $j.code -eq 0 -and $j.data.user.role -eq 'ADMIN')
    Add-Result 'login' $ok ("http={0} code={1} role={2}" -f $r.StatusCode, $j.code, $j.data.user.role)
} catch {
    Add-Result 'login' $false $_.Exception.Message
}

# 3. operation log page
try {
    $r = Invoke-WebRequest -Uri "$BaseUrl/api/admin/operation-logs?page=1&page_size=20" `
        -WebSession $session -UseBasicParsing -TimeoutSec 5
    $j = (Get-ResponseBody $r) | ConvertFrom-Json
    $ok = ($r.StatusCode -eq 200 -and $j.code -eq 0 -and $null -ne $j.data.items)
    Add-Result 'oplog-page' $ok ("http={0} code={1} total={2}" -f $r.StatusCode, $j.code, $j.data.total)
} catch {
    Add-Result 'oplog-page' $false $_.Exception.Message
}

# 4. article audit logs: 200 (exists) or 404 (absent), never 401/500
try {
    $r = Invoke-WebRequest -Uri "$BaseUrl/api/articles/1/audit-logs" `
        -WebSession $session -UseBasicParsing -TimeoutSec 5
    $j = (Get-ResponseBody $r) | ConvertFrom-Json
    $ok = ($r.StatusCode -eq 200 -and $j.code -eq 0)
    Add-Result 'audit-logs' $ok ("http={0} code={1}" -f $r.StatusCode, $j.code)
} catch {
    $status = $null
    try { $status = $_.Exception.Response.StatusCode.value__ } catch {}
    $body = ''
    try {
        $reader = New-Object IO.StreamReader($_.Exception.Response.GetResponseStream())
        $body = $reader.ReadToEnd()
    } catch {}
    $ok = ($status -eq 404 -and $body -match '"code":\s*40400')
    Add-Result 'audit-logs' $ok ("http={0} body={1}" -f $status, $body)
}

# 5. invalid sort must be 400 / 40018
try {
    $r = Invoke-WebRequest -Uri "$BaseUrl/api/admin/operation-logs?sort=id,asc" `
        -WebSession $session -UseBasicParsing -TimeoutSec 5
    $j = (Get-ResponseBody $r) | ConvertFrom-Json
    Add-Result 'sort-whitelist' $false ("expected 400, got http={0} code={1}" -f $r.StatusCode, $j.code)
} catch {
    $status = $null
    try { $status = $_.Exception.Response.StatusCode.value__ } catch {}
    $body = ''
    try {
        $reader = New-Object IO.StreamReader($_.Exception.Response.GetResponseStream())
        $body = $reader.ReadToEnd()
    } catch {}
    $ok = ($status -eq 400 -and $body -match '"code":\s*40018')
    Add-Result 'sort-whitelist' $ok ("http={0} body={1}" -f $status, $body)
}

$failed = @($results | Where-Object { -not $_.Ok })
Write-Host ''
if ($failed.Count -gt 0) {
    Write-Host ("[FAIL] {0}/{1} checks failed" -f $failed.Count, $results.Count) -ForegroundColor Red
    exit 1
}
Write-Host ("[PASS] {0}/{1} checks passed" -f $results.Count, $results.Count) -ForegroundColor Green
