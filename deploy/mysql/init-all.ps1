# Risk Analytics MVP - MySQL 全量初始化脚本（Phase 1-4C 按序幂等执行）
# 用法：
#   powershell -ExecutionPolicy Bypass -File deploy/mysql/init-all.ps1
#   powershell -ExecutionPolicy Bypass -File deploy/mysql/init-all.ps1 -UseDocker -Container risk-mvp-mysql
param(
    [string]$MysqlHost = $(if ($env:MYSQL_HOST) { $env:MYSQL_HOST } else { '127.0.0.1' }),
    [int]$Port = $(if ($env:MYSQL_PORT) { [int]$env:MYSQL_PORT } else { 3307 }),
    [string]$User = $(if ($env:MYSQL_USER) { $env:MYSQL_USER } else { 'root' }),
    [string]$Password = $(if ($env:MYSQL_PASSWORD) { $env:MYSQL_PASSWORD } else { 'risk_mvp_root' }),
    [string]$Container = $(if ($env:MYSQL_CONTAINER) { $env:MYSQL_CONTAINER } else { 'risk-mvp-mysql' }),
    [string]$MysqlExe = $env:MYSQL_BIN,
    [switch]$UseDocker
)

$ErrorActionPreference = 'Stop'
$ScriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$InitDir = Join-Path $ScriptDir 'init'

if (-not (Test-Path -LiteralPath $InitDir)) {
    throw "[FAIL] init directory not found: $InitDir"
}

$Files = Get-ChildItem -LiteralPath $InitDir -File -Filter '*.sql' |
    Sort-Object Name
if ($Files.Count -eq 0) {
    throw "[FAIL] no SQL scripts found in $InitDir"
}

function Resolve-MysqlExe([string]$Configured) {
    if ($Configured) {
        if (Test-Path -LiteralPath $Configured) { return $Configured }
        $cmd = Get-Command $Configured -ErrorAction SilentlyContinue
        if ($cmd) { return $cmd.Source }
        return $null
    }
    $cmd = Get-Command 'mysql' -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }
    $candidates = @(
        'C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe',
        'C:\Program Files\MySQL\MySQL Server 8.4\bin\mysql.exe'
    )
    foreach ($candidate in $candidates) {
        if (Test-Path -LiteralPath $candidate) { return $candidate }
    }
    return $null
}

$ResolvedExe = Resolve-MysqlExe $MysqlExe
if (-not $UseDocker -and -not $ResolvedExe) {
    $UseDocker = $true
}

if ($UseDocker) {
    $docker = Get-Command 'docker' -ErrorAction SilentlyContinue
    if (-not $docker) { throw '[FAIL] mysql client not found and docker is unavailable' }
    $state = (& docker inspect -f '{{.State.Running}}' $Container 2>$null | Out-String).Trim()
    if ($LASTEXITCODE -ne 0 -or $state -ne 'true') {
        throw "[FAIL] MySQL container is not running: $Container"
    }
    Write-Host "[INFO] Using docker exec into container: $Container"
} else {
    Write-Host "[INFO] Using mysql client $ResolvedExe -> ${MysqlHost}:${Port}"
}

$PrevOutputEncoding = $OutputEncoding
$OutputEncoding = New-Object System.Text.UTF8Encoding($false)
try {
    foreach ($File in $Files) {
        Write-Host "[INIT] $($File.Name)"
        if ($UseDocker) {
            $CmdArgs = @('exec', '-i', $Container, 'mysql', "-u$User", '--default-character-set=utf8mb4')
            if ($Password) { $CmdArgs += "-p$Password" }
            Get-Content -LiteralPath $File.FullName -Raw -Encoding UTF8 |
                & docker @CmdArgs
        } else {
            $CmdArgs = @('-h', $MysqlHost, '-P', "$Port", "-u$User", '--default-character-set=utf8mb4')
            if ($Password) { $CmdArgs += "-p$Password" }
            Get-Content -LiteralPath $File.FullName -Raw -Encoding UTF8 |
                & $ResolvedExe @CmdArgs
        }
        if ($LASTEXITCODE -ne 0) {
            throw "[FAIL] failed to execute $($File.Name) (exit=$LASTEXITCODE)"
        }
    }
} finally {
    $OutputEncoding = $PrevOutputEncoding
}

Write-Host "[PASS] MySQL initialization completed ($($Files.Count) scripts, idempotent)."
