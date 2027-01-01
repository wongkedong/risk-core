# Risk Analytics MVP 一键自检脚本（Windows PowerShell）
# 步骤：1) Maven 全量门禁测试  2) Java 行数巡检  3) 前端类型/规范/单测  4) 前端行数巡检
$ErrorActionPreference = 'Stop'

$ScriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$RootDir = Split-Path -Parent $ScriptDir
$BackendDir = Join-Path $RootDir 'backend'
$JavaSrcDir = Join-Path $BackendDir 'src\main\java'
$FrontendDir = Join-Path $RootDir 'frontend'
$FrontendSrcDir = Join-Path $FrontendDir 'src'

Write-Host '[STEP 1/4] Running backend architecture & SQL gate tests...'
Push-Location $BackendDir
try {
    & mvn test
    $MvnExit = $LASTEXITCODE
} finally {
    Pop-Location
}
if ($MvnExit -ne 0) {
    Write-Host '[FAIL] Maven test failed.'
    exit 1
}

Write-Host '[STEP 2/4] Checking Java source file line counts...'
$Failed = $false
$JavaFiles = Get-ChildItem -Path $JavaSrcDir -Recurse -Filter '*.java' -File | Sort-Object FullName
foreach ($File in $JavaFiles) {
    $Lines = @(Get-Content -LiteralPath $File.FullName).Count
    $Rel = $File.FullName.Substring($RootDir.Length + 1).Replace('\', '/')
    if ($Lines -gt 500) {
        Write-Host "[FAIL] $Rel ($Lines lines > 500)"
        $Failed = $true
    }
    elseif ($Lines -gt 300) {
        Write-Host "[WARN] $Rel ($Lines lines > 300)"
    }
}

if ($Failed) {
    Write-Host '[FAIL] Architecture & SQL lint checks failed.'
    exit 1
}

Write-Host '[STEP 3/4] Running frontend typecheck, lint & tests...'
$FrontendPkg = Join-Path $FrontendDir 'package.json'
if (Test-Path -LiteralPath $FrontendPkg) {
    Push-Location $FrontendDir
    try {
        & pnpm run typecheck
        $TypeExit = $LASTEXITCODE
        if ($TypeExit -eq 0) {
            & pnpm run lint
            $LintExit = $LASTEXITCODE
        } else {
            $LintExit = $TypeExit
        }
        if ($LintExit -eq 0) {
            & pnpm run test
            $TestExit = $LASTEXITCODE
        } else {
            $TestExit = $LintExit
        }
    } finally {
        Pop-Location
    }
    if ($TypeExit -ne 0 -or $LintExit -ne 0 -or $TestExit -ne 0) {
        Write-Host '[FAIL] Frontend typecheck/lint/test failed.'
        exit 1
    }
} else {
    Write-Host '[WARN] frontend/package.json not found, skipping frontend gates.'
}

Write-Host '[STEP 4/4] Checking frontend source file line counts...'
if (Test-Path -LiteralPath $FrontendSrcDir) {
    $FeFailed = $false
    $FeFiles = Get-ChildItem -Path $FrontendSrcDir -Recurse -File |
        Where-Object { $_.Extension -eq '.ts' -or $_.Extension -eq '.vue' } |
        Sort-Object FullName
    foreach ($File in $FeFiles) {
        $Lines = @(Get-Content -LiteralPath $File.FullName).Count
        $Rel = $File.FullName.Substring($RootDir.Length + 1).Replace('\', '/')
        if ($Lines -gt 500) {
            Write-Host "[FAIL] $Rel ($Lines lines > 500)"
            $FeFailed = $true
        }
        elseif ($Lines -gt 300) {
            Write-Host "[WARN] $Rel ($Lines lines > 300)"
        }
    }
    if ($FeFailed) {
        Write-Host '[FAIL] Frontend file line count check failed.'
        exit 1
    }
}

Write-Host '[PASS] Architecture & SQL lint checks passed.'
exit 0
