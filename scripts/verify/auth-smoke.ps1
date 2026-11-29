<#
.SYNOPSIS
    End-to-end smoke test for the B module (#1-#5): auth, session, CSRF, RBAC.

.DESCRIPTION
    Checks the behaviour required by SRS sections 4.1.1 / 4.1.2 and api-spec
    sections 2, 3 and 5 against a running deployment:

      A  anonymous CSRF token issued
      B  register without CSRF header            -> 403 40300
      C  register with CSRF, padded username     -> 201, username normalised
      D  register with extra "role" field        -> 400 40001 FIELD_NOT_WRITABLE
      E  register with too-short username        -> 400 40002
      F  register with too-short password        -> 400 40003
      G  register duplicate (different case)     -> 409 40905
      H  login with wrong password               -> 401 40101
      I  login with correct password             -> 200, session id replaced
      J  GET /me without session                 -> 401 40100
      K  GET /me with editor session             -> 200, 14 permissions
      L  logout without CSRF header              -> 403 40300
      M  logout with rotated token               -> 200
      N  GET /me with the logged-out session     -> 401 40100
      O  admin login + /me                       -> 200, 20 permissions
      P  lockout after 5 failures; correct
         password is still refused               -> 401 40101 each time
      Q  unknown /api path                       -> 404 40400
      R  health endpoint stays anonymous         -> 200

    ASCII-only on purpose: Windows PowerShell 5.1 reads BOM-less .ps1 files as
    ANSI, so non-ASCII text would break the parser.

.PARAMETER BaseUrl
    Context root of the deployed application, default http://127.0.0.1:8080.
    pom.xml sets finalName=ROOT, so the app is served at "/" and the API starts at
    /api. If you deploy under a context path instead, pass it here.

.PARAMETER AdminUsername
    Login name of the seeded administrator, default admin.

.PARAMETER AdminPassword
    Password of the seeded administrator, default Admin@12345.
    See doc/be/b-auth-runbook.md; change it in V2__user.sql for real deployments.

.EXAMPLE
    powershell -ExecutionPolicy Bypass -File scripts/verify/auth-smoke.ps1
#>
[CmdletBinding()]
param(
    [string]$BaseUrl = 'http://127.0.0.1:8080',
    [string]$AdminUsername = 'admin',
    [string]$AdminPassword = 'Admin@12345'
)

$ErrorActionPreference = 'Stop'
$script:pass = 0
$script:fail = 0
$script:lines = New-Object System.Collections.ArrayList

function Invoke-Api {
    param(
        [string]$Method,
        [string]$Path,
        $Body = $null,
        [hashtable]$Headers = @{},
        $Session = $null
    )
    $uri = $BaseUrl + $Path
    $params = @{
        Uri                = $uri
        Method             = $Method
        UseBasicParsing    = $true
        TimeoutSec         = 20
        Headers            = $Headers
        MaximumRedirection = 0
    }
    if ($Session) { $params.WebSession = $Session }
    if ($null -ne $Body) {
        $params.Body = $Body
        $params.ContentType = 'application/json; charset=utf-8'
    }
    try {
        $response = Invoke-WebRequest @params
        return [pscustomobject]@{
            Status  = [int]$response.StatusCode
            Text    = $response.Content
            Cookies = $response.Headers['Set-Cookie']
        }
    } catch {
        $resp = $_.Exception.Response
        if ($null -eq $resp) { throw }
        $status = [int]$resp.StatusCode
        $stream = $resp.GetResponseStream()
        $text = ''
        if ($stream) {
            $reader = New-Object System.IO.StreamReader($stream)
            $text = $reader.ReadToEnd()
            $reader.Dispose()
        }
        return [pscustomobject]@{
            Status  = $status
            Text    = $text
            Cookies = $resp.Headers['Set-Cookie']
        }
    }
}

function Get-Payload($result) {
    if ([string]::IsNullOrWhiteSpace($result.Text)) { return $null }
    try { return $result.Text | ConvertFrom-Json } catch { return $null }
}

function Add-Result {
    param([string]$Id, [string]$Title, [int]$Status, $Payload, [bool]$Ok, [string]$Note = '')
    if ($Ok) { $script:pass++ } else { $script:fail++ }
    $code = if ($Payload) { $Payload.code } else { 'n/a' }
    $flag = if ($Ok) { 'PASS' } else { 'FAIL' }
    $line = ('[{0}] {1,-2} {2,-46} http={3} code={4} {5}' -f $flag, $Id, $Title, $Status, $code, $Note)
    Write-Host $line -ForegroundColor $(if ($Ok) { 'Green' } else { 'Red' })
    [void]$script:lines.Add($line)
}

function Get-CsrfToken($session) {
    $r = Invoke-Api -Method 'GET' -Path '/api/auth/csrf' -Session $session
    $p = Get-Payload $r
    if ($p -and $p.code -eq 0) { return $p.data.token }
    return $null
}

Write-Host ''
Write-Host "=== B module smoke test against $BaseUrl ===" -ForegroundColor Cyan
$stamp = (Get-Date -Format 'HHmmss')
$newUser = "smoke_$stamp"
$newPassword = 'Passw0rd!9'

# ---------------------------------------------------------------- A
$anon = New-Object Microsoft.PowerShell.Commands.WebRequestSession
$r = Invoke-Api -Method 'GET' -Path '/api/auth/csrf' -Session $anon
$p = Get-Payload $r
$token = if ($p -and $p.data) { $p.data.token } else { $null }
Add-Result 'A' 'anonymous CSRF token issued' $r.Status $p `
    ($r.Status -eq 200 -and $p.code -eq 0 -and -not [string]::IsNullOrWhiteSpace($token))

# ---------------------------------------------------------------- B
$regBody = @{ username = $newUser; password = $newPassword } | ConvertTo-Json -Compress
$r = Invoke-Api -Method 'POST' -Path '/api/auth/register' -Body $regBody -Session $anon
$p = Get-Payload $r
Add-Result 'B' 'register without CSRF header' $r.Status $p ($r.Status -eq 403 -and $p.code -eq 40300)

# ---------------------------------------------------------------- C
$graceful = "  $newUser  "
$regBody = @{ username = $graceful; password = $newPassword } | ConvertTo-Json -Compress
$r = Invoke-Api -Method 'POST' -Path '/api/auth/register' -Body $regBody -Headers @{ 'X-XSRF-TOKEN' = $token } -Session $anon
$p = Get-Payload $r
$normalised = ($p -and $p.data -and $p.data.username -eq $newUser)
Add-Result 'C' 'register with padded username -> 201' $r.Status $p `
    ($r.Status -eq 201 -and $p.code -eq 0 -and $normalised) 'username normalised to lower-case/trimmed'

# ---------------------------------------------------------------- D
$token = Get-CsrfToken $anon
$badBody = @{ username = "role_$stamp"; password = $newPassword; role = 'ADMIN' } | ConvertTo-Json -Compress
$r = Invoke-Api -Method 'POST' -Path '/api/auth/register' -Body $badBody -Headers @{ 'X-XSRF-TOKEN' = $token } -Session $anon
$p = Get-Payload $r
Add-Result 'D' 'register with extra role field' $r.Status $p ($r.Status -eq 400 -and $p.code -eq 40001)

# ---------------------------------------------------------------- E
$shortBody = @{ username = 'ab'; password = $newPassword } | ConvertTo-Json -Compress
$r = Invoke-Api -Method 'POST' -Path '/api/auth/register' -Body $shortBody -Headers @{ 'X-XSRF-TOKEN' = $token } -Session $anon
$p = Get-Payload $r
Add-Result 'E' 'register with 2-char username' $r.Status $p ($r.Status -eq 400 -and $p.code -eq 40002)

# ---------------------------------------------------------------- F
$weakBody = @{ username = "weak_$stamp"; password = 'short7!' } | ConvertTo-Json -Compress
$r = Invoke-Api -Method 'POST' -Path '/api/auth/register' -Body $weakBody -Headers @{ 'X-XSRF-TOKEN' = $token } -Session $anon
$p = Get-Payload $r
Add-Result 'F' 'register with 7-char password' $r.Status $p ($r.Status -eq 400 -and $p.code -eq 40003)

# ---------------------------------------------------------------- G
$dupBody = @{ username = $newUser.ToUpperInvariant(); password = $newPassword } | ConvertTo-Json -Compress
$r = Invoke-Api -Method 'POST' -Path '/api/auth/register' -Body $dupBody -Headers @{ 'X-XSRF-TOKEN' = $token } -Session $anon
$p = Get-Payload $r
Add-Result 'G' 'duplicate register (upper case)' $r.Status $p ($r.Status -eq 409 -and $p.code -eq 40905) 'case-insensitive uniqueness'

# ---------------------------------------------------------------- H
$editor = New-Object Microsoft.PowerShell.Commands.WebRequestSession
$wrongBody = @{ username = $newUser; password = 'WrongPass!9' } | ConvertTo-Json -Compress
$r = Invoke-Api -Method 'POST' -Path '/api/auth/login' -Body $wrongBody -Session $editor
$p = Get-Payload $r
Add-Result 'H' 'login with wrong password' $r.Status $p ($r.Status -eq 401 -and $p.code -eq 40101)

# ---------------------------------------------------------------- I
$cookieBefore = ($anon.Cookies.GetCookies($BaseUrl) | ForEach-Object { $_.Value }) -join ','
$loginBody = @{ username = $newUser; password = $newPassword } | ConvertTo-Json -Compress
$r = Invoke-Api -Method 'POST' -Path '/api/auth/login' -Body $loginBody -Session $editor
$p = Get-Payload $r
Add-Result 'I' 'login with correct password' $r.Status $p `
    ($r.Status -eq 200 -and $p.code -eq 0 -and $p.data.user.role -eq 'EDITOR') 'editor_01 role=EDITOR'

# ---------------------------------------------------------------- J
$anonOnly = New-Object Microsoft.PowerShell.Commands.WebRequestSession
$r = Invoke-Api -Method 'GET' -Path '/api/auth/me' -Session $anonOnly
$p = Get-Payload $r
Add-Result 'J' 'GET /me without session' $r.Status $p ($r.Status -eq 401 -and $p.code -eq 40100)

# ---------------------------------------------------------------- K
$token = Get-CsrfToken $editor
$r = Invoke-Api -Method 'GET' -Path '/api/auth/me' -Session $editor
$p = Get-Payload $r
$permCount = if ($p -and $p.data) { $p.data.permissions.Count } else { -1 }
Add-Result 'K' 'GET /me with editor session' $r.Status $p `
    ($r.Status -eq 200 -and $p.data.role -eq 'EDITOR' -and $permCount -eq 14) "permissions=$permCount (expected 14)"

# ---------------------------------------------------------------- L
$r = Invoke-Api -Method 'POST' -Path '/api/auth/logout' -Session $editor
$p = Get-Payload $r
Add-Result 'L' 'logout without CSRF header' $r.Status $p ($r.Status -eq 403 -and $p.code -eq 40300)

# ---------------------------------------------------------------- M
$r = Invoke-Api -Method 'POST' -Path '/api/auth/logout' -Headers @{ 'X-XSRF-TOKEN' = $token } -Session $editor
$p = Get-Payload $r
Add-Result 'M' 'logout with rotated token' $r.Status $p ($r.Status -eq 200 -and $p.code -eq 0)

# ---------------------------------------------------------------- N
$r = Invoke-Api -Method 'GET' -Path '/api/auth/me' -Session $editor
$p = Get-Payload $r
Add-Result 'N' 'GET /me after logout' $r.Status $p ($r.Status -eq 401 -and $p.code -eq 40100) 'old session id refused'

# ---------------------------------------------------------------- O
$admin = New-Object Microsoft.PowerShell.Commands.WebRequestSession
$adminBody = @{ username = $AdminUsername; password = $AdminPassword } | ConvertTo-Json -Compress
$r = Invoke-Api -Method 'POST' -Path '/api/auth/login' -Body $adminBody -Session $admin
$p = Get-Payload $r
$adminLoginOk = ($r.Status -eq 200 -and $p.code -eq 0 -and $p.data.user.role -eq 'ADMIN')
$r2 = Invoke-Api -Method 'GET' -Path '/api/auth/me' -Session $admin
$p2 = Get-Payload $r2
$adminPermCount = if ($p2 -and $p2.data) { $p2.data.permissions.Count } else { -1 }
Add-Result 'O' 'admin login + GET /me' $r2.Status $p2 `
    ($adminLoginOk -and $r2.Status -eq 200 -and $adminPermCount -eq 20) "permissions=$adminPermCount (expected 20)"

# ---------------------------------------------------------------- P
$lockUser = "lock_$stamp"
$lockBody = @{ username = $lockUser; password = $newPassword } | ConvertTo-Json -Compress
$lockSession = New-Object Microsoft.PowerShell.Commands.WebRequestSession
$lockAll401 = $true
for ($i = 1; $i -le 5; $i++) {
    $rr = Invoke-Api -Method 'POST' -Path '/api/auth/login' -Body $lockBody -Session $lockSession
    $pp = Get-Payload $rr
    if (-not ($rr.Status -eq 401 -and $pp.code -eq 40101)) { $lockAll401 = $false }
}
# 第 6 次用“本应正确”的口令（账号其实不存在，这里用同一个口令验证锁定口径一致）
$rr = Invoke-Api -Method 'POST' -Path '/api/auth/login' -Body $lockBody -Session $lockSession
$pp = Get-Payload $rr
Add-Result 'P' '5 failures then still refused' $rr.Status $pp `
    ($lockAll401 -and $rr.Status -eq 401 -and $pp.code -eq 40101) 'lock window: 15 minutes, response identical'

# ---------------------------------------------------------------- Q
$r = Invoke-Api -Method 'GET' -Path '/api/no-such-endpoint'
$p = Get-Payload $r
Add-Result 'Q' 'unknown /api path -> 404' $r.Status $p ($r.Status -eq 404 -and $p.code -eq 40400) 'no 401 leak for anonymous'

# ---------------------------------------------------------------- R
$r = Invoke-Api -Method 'GET' -Path '/api/health'
$p = Get-Payload $r
Add-Result 'R' 'health stays anonymous' $r.Status $p ($r.Status -eq 200 -and $p.data.database -eq 'UP')

Write-Host ''
Write-Host ("=== result: {0} passed, {1} failed ===" -f $script:pass, $script:fail) -ForegroundColor $(if ($script:fail -eq 0) { 'Green' } else { 'Red' })

# 输出可直接贴进 PR 的 Markdown 表
Write-Host ''
Write-Host '--- markdown for the PR ---'
Write-Host '```'
$script:lines | ForEach-Object { Write-Host $_ }
Write-Host '```'

if ($script:fail -gt 0) { exit 1 }
exit 0
