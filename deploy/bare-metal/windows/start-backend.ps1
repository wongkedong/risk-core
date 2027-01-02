# Risk Analytics MVP x64 Windows 受控启动脚本（基于 PID 文件与日志重定向）
param(
    [string]$EnvFile = (Join-Path $PSScriptRoot 'env.ps1'),
    [string]$JarPath = (Join-Path $PSScriptRoot 'backend\risk-core.jar'),
    [string]$LogDir = '',
    [string]$PidFile = (Join-Path $PSScriptRoot 'risk-backend.pid'),
    [string]$JavaExe = 'java'
)

$ErrorActionPreference = 'Stop'

if (-not (Test-Path -LiteralPath $EnvFile)) {
    throw "[FAIL] env file not found: $EnvFile (copy env.ps1.example to env.ps1 first)"
}
. $EnvFile

if (-not (Test-Path -LiteralPath $JarPath)) {
    throw "[FAIL] backend jar not found: $JarPath"
}

if (Test-Path -LiteralPath $PidFile) {
    $oldRaw = (Get-Content -LiteralPath $PidFile -ErrorAction SilentlyContinue | Select-Object -First 1)
    $oldPid = 0
    if ($oldRaw -and [int]::TryParse(("$oldRaw").Trim(), [ref]$oldPid)) {
        if (Get-Process -Id $oldPid -ErrorAction SilentlyContinue) {
            throw "[FAIL] backend already running (PID=$oldPid)"
        }
    }
    Remove-Item -LiteralPath $PidFile -Force
}

if (-not $LogDir) {
    if ($env:LOG_DIR) { $LogDir = $env:LOG_DIR } else { $LogDir = Join-Path $PSScriptRoot 'logs' }
}
if (-not (Test-Path -LiteralPath $LogDir)) {
    New-Item -ItemType Directory -Path $LogDir -Force | Out-Null
}
if (-not $env:SPRING_PROFILES_ACTIVE) { $env:SPRING_PROFILES_ACTIVE = 'prod' }
if (-not $env:SERVER_PORT) { $env:SERVER_PORT = '8080' }
$env:LOG_DIR = $LogDir

$javaCmd = Get-Command $JavaExe -ErrorAction SilentlyContinue
if (-not $javaCmd) {
    throw "[FAIL] java executable not found: $JavaExe"
}

$stdoutLog = Join-Path $LogDir 'backend.out.log'
$stderrLog = Join-Path $LogDir 'backend.err.log'
$configDir = Join-Path $PSScriptRoot 'config'
$javaArgs = @(
    '-Xms256m',
    '-Xmx1g',
    '-XX:+UseG1GC',
    '-XX:+HeapDumpOnOutOfMemoryError',
    "-XX:HeapDumpPath=$LogDir",
    "-Dlogging.file.path=$LogDir",
    '-jar',
    $JarPath
)
if (Test-Path -LiteralPath $configDir) {
    $prodConfig = (Join-Path $configDir 'application-prod.yml').Replace('\', '/')
    $javaArgs += "--spring.config.additional-location=optional:file:$prodConfig"
}

$process = Start-Process -FilePath $javaCmd.Source `
    -ArgumentList $javaArgs `
    -WorkingDirectory $PSScriptRoot `
    -RedirectStandardOutput $stdoutLog `
    -RedirectStandardError $stderrLog `
    -WindowStyle Hidden `
    -PassThru

Start-Sleep -Seconds 2
if ($process.HasExited) {
    throw "[FAIL] backend exited immediately (code=$($process.ExitCode)), inspect $stderrLog"
}
Set-Content -LiteralPath $PidFile -Value $process.Id -Encoding ASCII

Write-Host "[PASS] backend started (PID=$($process.Id))"
Write-Host "[INFO] stdout log: $stdoutLog"
Write-Host "[INFO] stderr log: $stderrLog"
