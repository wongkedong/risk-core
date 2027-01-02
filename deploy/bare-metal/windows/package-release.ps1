# Risk Analytics MVP v1.0 x64 Windows 一键打包脚本
# 用法：powershell -ExecutionPolicy Bypass -File deploy\bare-metal\windows\package-release.ps1
param(
    [string]$Version = $(if ($env:VERSION) { $env:VERSION } else { 'v1.0.0' }),
    [string]$OutputDir = $env:OUTPUT_DIR,
    [switch]$SkipBuild
)

$ErrorActionPreference = 'Stop'
$ScriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$RootDir = (Resolve-Path (Join-Path $ScriptDir '..\..\..')).Path
if (-not $OutputDir) { $OutputDir = Join-Path $RootDir 'release' }
if (-not (Test-Path -LiteralPath $OutputDir)) {
    New-Item -ItemType Directory -Path $OutputDir -Force | Out-Null
}
$OutputDir = (Resolve-Path -LiteralPath $OutputDir).Path
$ReleaseName = "risk-platform-$Version-windows-x64"
$ReleaseDir = Join-Path $OutputDir $ReleaseName

function Invoke-Native([string]$File, [string[]]$Arguments, [string]$WorkDir) {
    Push-Location -LiteralPath $WorkDir
    try {
        & $File @Arguments
        if ($LASTEXITCODE -ne 0) {
            throw "Command failed ($LASTEXITCODE): $File $($Arguments -join ' ')"
        }
    } finally {
        Pop-Location
    }
}

if (-not $SkipBuild) {
    $mvn = Get-Command 'mvn.cmd' -ErrorAction SilentlyContinue
    if (-not $mvn) { $mvn = Get-Command 'mvn' -ErrorAction SilentlyContinue }
    if (-not $mvn) { throw '[FAIL] Maven (mvn) not found in PATH' }
    $pnpm = Get-Command 'pnpm.cmd' -ErrorAction SilentlyContinue
    if (-not $pnpm) { $pnpm = Get-Command 'pnpm' -ErrorAction SilentlyContinue }
    if (-not $pnpm) { throw '[FAIL] pnpm not found in PATH' }

    Write-Host '[package] building backend jar...'
    Invoke-Native $mvn.Source @('-B', '-q', '-DskipTests', 'package') (Join-Path $RootDir 'backend')
    Write-Host '[package] building frontend dist...'
    Invoke-Native $pnpm.Source @('install', '--frozen-lockfile') (Join-Path $RootDir 'frontend')
    Invoke-Native $pnpm.Source @('run', 'build') (Join-Path $RootDir 'frontend')
} else {
    Write-Host '[package] SkipBuild set, reuse existing backend\target and frontend\dist'
}

$Jar = Get-ChildItem -LiteralPath (Join-Path $RootDir 'backend\target') -Filter 'risk-core-*.jar' -File |
    Where-Object { $_.Name -notlike '*.original' } |
    Sort-Object Name |
    Select-Object -First 1
if (-not $Jar) { throw '[FAIL] backend executable jar not found under backend\target' }
$DistIndex = Join-Path $RootDir 'frontend\dist\index.html'
if (-not (Test-Path -LiteralPath $DistIndex)) {
    throw '[FAIL] frontend\dist\index.html not found, run frontend build first'
}

if (Test-Path -LiteralPath $ReleaseDir) {
    Remove-Item -LiteralPath $ReleaseDir -Recurse -Force
}
New-Item -ItemType Directory -Path (Join-Path $ReleaseDir 'backend') -Force | Out-Null
New-Item -ItemType Directory -Path (Join-Path $ReleaseDir 'frontend\dist') -Force | Out-Null
New-Item -ItemType Directory -Path (Join-Path $ReleaseDir 'mysql') -Force | Out-Null
New-Item -ItemType Directory -Path (Join-Path $ReleaseDir 'nginx') -Force | Out-Null
New-Item -ItemType Directory -Path (Join-Path $ReleaseDir 'config') -Force | Out-Null

Copy-Item -LiteralPath $Jar.FullName -Destination (Join-Path $ReleaseDir 'backend\risk-core.jar')
Copy-Item -Path (Join-Path $RootDir 'frontend\dist\*') -Destination (Join-Path $ReleaseDir 'frontend\dist') -Recurse -Force
Copy-Item -LiteralPath (Join-Path $RootDir 'deploy\mysql\init') -Destination (Join-Path $ReleaseDir 'mysql\init') -Recurse -Force
Copy-Item -LiteralPath (Join-Path $RootDir 'deploy\mysql\init-all.ps1') -Destination (Join-Path $ReleaseDir 'mysql\init-all.ps1')
Copy-Item -LiteralPath (Join-Path $RootDir 'deploy\mysql\init-all.sh') -Destination (Join-Path $ReleaseDir 'mysql\init-all.sh')
Copy-Item -LiteralPath (Join-Path $RootDir 'backend\src\main\resources\application-prod.yml') -Destination (Join-Path $ReleaseDir 'config\application-prod.yml')
Copy-Item -LiteralPath (Join-Path $ScriptDir 'start-backend.ps1') -Destination (Join-Path $ReleaseDir 'start-backend.ps1')
Copy-Item -LiteralPath (Join-Path $ScriptDir 'stop-backend.ps1') -Destination (Join-Path $ReleaseDir 'stop-backend.ps1')
Copy-Item -LiteralPath (Join-Path $ScriptDir 'nginx-win.conf') -Destination (Join-Path $ReleaseDir 'nginx\nginx-win.conf')
Copy-Item -LiteralPath (Join-Path $ScriptDir 'env.ps1.example') -Destination (Join-Path $ReleaseDir 'env.ps1.example')
Set-Content -LiteralPath (Join-Path $ReleaseDir 'VERSION') -Value $Version -Encoding ASCII

$ZipPath = Join-Path $OutputDir "$ReleaseName.zip"
if (Test-Path -LiteralPath $ZipPath) {
    Remove-Item -LiteralPath $ZipPath -Force
}
Compress-Archive -Path $ReleaseDir -DestinationPath $ZipPath -Force

Write-Host "[PASS] release directory = $ReleaseDir"
Write-Host "[PASS] release archive   = $ZipPath"
