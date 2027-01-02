# Risk Analytics MVP x64 Windows 受控停止脚本（基于 PID 文件）
param(
    [string]$PidFile = (Join-Path $PSScriptRoot 'risk-backend.pid')
)

$ErrorActionPreference = 'Stop'

if (-not (Test-Path -LiteralPath $PidFile)) {
    Write-Host '[INFO] PID file not found, backend is not running.'
    exit 0
}

$raw = (Get-Content -LiteralPath $PidFile -ErrorAction SilentlyContinue | Select-Object -First 1)
$backendPid = 0
if (-not $raw -or -not [int]::TryParse(("$raw").Trim(), [ref]$backendPid)) {
    Remove-Item -LiteralPath $PidFile -Force -ErrorAction SilentlyContinue
    throw "[FAIL] invalid PID file content: $PidFile"
}

$process = Get-Process -Id $backendPid -ErrorAction SilentlyContinue
if ($process) {
    Stop-Process -Id $backendPid -Force
    Write-Host "[PASS] backend stopped (PID=$backendPid)"
} else {
    Write-Host "[INFO] process $backendPid is not running"
}
Remove-Item -LiteralPath $PidFile -Force -ErrorAction SilentlyContinue
