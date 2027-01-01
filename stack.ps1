# Risk Analytics MVP one-click stack start/stop (Windows PowerShell)
# Usage:
#   .\stack.ps1 start    Start MySQL + backend + Nginx production stack
#   .\stack.ps1 stop     Stop all containers (MySQL data volume kept)
#   .\stack.ps1 status   Show container status
param(
    [ValidateSet('start', 'stop', 'status')]
    [string]$Action = 'start'
)

$ErrorActionPreference = 'Stop'
$RootDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$BackendDir = Join-Path $RootDir 'backend'
$FrontendDir = Join-Path $RootDir 'frontend'
$NginxConf = Join-Path $RootDir 'deploy\nginx\nginx.conf'
$Net = 'risk-mvp-net'
$BackendName = 'risk-mvp-backend'
$NginxName = 'risk-mvp-nginx'
$MysqlName = 'risk-mvp-mysql'

function Test-DockerEngine {
    $prev = $ErrorActionPreference
    $ErrorActionPreference = 'SilentlyContinue'
    try {
        & docker version *> $null
        return ($LASTEXITCODE -eq 0)
    } catch {
        return $false
    } finally {
        $ErrorActionPreference = $prev
    }
}

function Assert-Docker {
    if (Test-DockerEngine) {
        return
    }
    Write-Host '[INFO] Docker engine not running, trying to launch Docker Desktop...'
    $desktop = 'F:\DockerDesktop\Docker Desktop.exe'
    if (-not (Test-Path -LiteralPath $desktop)) {
        $desktop = 'C:\Program Files\Docker\Docker\Docker Desktop.exe'
    }
    if (-not (Test-Path -LiteralPath $desktop)) {
        throw 'Docker Desktop not found. Please start Docker engine manually.'
    }
    Start-Process -FilePath $desktop
    for ($i = 0; $i -lt 60; $i++) {
        Start-Sleep -Seconds 2
        if (Test-DockerEngine) {
            return
        }
    }
    throw 'Docker engine startup timed out. Please start Docker Desktop manually.'
}

function Test-ContainerExists([string]$Name) {
    $prev = $ErrorActionPreference
    $ErrorActionPreference = 'SilentlyContinue'
    try {
        & docker inspect $Name *> $null
        return ($LASTEXITCODE -eq 0)
    } catch {
        return $false
    } finally {
        $ErrorActionPreference = $prev
    }
}

function Remove-ContainerIfExists([string]$Name) {
    if (Test-ContainerExists $Name) {
        & docker rm -f $Name | Out-Null
    }
}

function Get-ContainerHealth([string]$Name) {
    $prev = $ErrorActionPreference
    $ErrorActionPreference = 'SilentlyContinue'
    try {
        return (& docker exec $Name curl -sS -m 2 http://127.0.0.1:8080/api/health 2>$null | Out-String)
    } catch {
        return ''
    } finally {
        $ErrorActionPreference = $prev
    }
}

function Get-HostHealth {
    $prev = $ErrorActionPreference
    $ErrorActionPreference = 'SilentlyContinue'
    try {
        return (& curl.exe -sS -m 2 http://127.0.0.1/api/health 2>$null | Out-String)
    } catch {
        return ''
    } finally {
        $ErrorActionPreference = $prev
    }
}

function Start-Stack {
    Assert-Docker

    $localCfg = Join-Path $BackendDir 'src\main\resources\application-local.yml'
    if (-not (Test-Path -LiteralPath $localCfg)) {
        $template = Join-Path $BackendDir 'src\main\resources\application-local.yml.example'
        Copy-Item -LiteralPath $template -Destination $localCfg
        Write-Host '[WARN] Created application-local.yml from template; verify ClickHouse settings.'
    }

    $distIndex = Join-Path $FrontendDir 'dist\index.html'
    if (-not (Test-Path -LiteralPath $distIndex)) {
        Write-Host '[STEP 1/5] Building frontend dist...'
        Push-Location $FrontendDir
        try {
            & pnpm install
            if ($LASTEXITCODE -ne 0) { throw 'pnpm install failed' }
            & pnpm run build
            if ($LASTEXITCODE -ne 0) { throw 'pnpm run build failed' }
        } finally {
            Pop-Location
        }
    } else {
        Write-Host '[STEP 1/5] Frontend dist already exists.'
    }

    Write-Host '[STEP 2/5] Compiling backend and copying dependencies...'
    Push-Location $BackendDir
    try {
        & mvn -q test-compile dependency:copy-dependencies -DoutputDirectory=target/dependency
        if ($LASTEXITCODE -ne 0) { throw 'Maven compile or dependency copy failed' }
    } finally {
        Pop-Location
    }

    Write-Host '[STEP 3/5] Starting MySQL container...'
    Push-Location $RootDir
    try {
        & docker compose -f deploy/mysql/docker-compose.yml up -d
        if ($LASTEXITCODE -ne 0) { throw 'MySQL container startup failed' }
    } finally {
        Pop-Location
    }

    $prev = $ErrorActionPreference
    $ErrorActionPreference = 'SilentlyContinue'
    & docker network inspect $Net *> $null
    $netExists = ($LASTEXITCODE -eq 0)
    $ErrorActionPreference = $prev
    if (-not $netExists) {
        & docker network create $Net | Out-Null
    }

    Write-Host '[STEP 4/5] Starting backend container...'
    $classes = (Join-Path $BackendDir 'target\classes').Replace('\', '/')
    $deps = (Join-Path $BackendDir 'target\dependency').Replace('\', '/')
    Remove-ContainerIfExists $BackendName
    & docker run -d --name $BackendName --network $Net `
        --add-host=host.docker.internal:host-gateway `
        -e SPRING_PROFILES_ACTIVE=local `
        -e MYSQL_HOST=host.docker.internal `
        -v "${classes}:/app/classes:ro" `
        -v "${deps}:/app/deps:ro" `
        eclipse-temurin:17-jre `
        java -cp "/app/classes:/app/deps/*" com.risk.RiskCoreApplication | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'Backend container startup failed' }

    $ready = $false
    for ($i = 0; $i -lt 45; $i++) {
        Start-Sleep -Seconds 1
        $health = Get-ContainerHealth $BackendName
        if ($health -match '"status"\s*:\s*"UP"') {
            $ready = $true
            break
        }
    }
    if (-not $ready) {
        throw 'Backend health check failed. Inspect: docker logs risk-mvp-backend'
    }

    Write-Host '[STEP 5/5] Starting Nginx container...'
    $backendIp = (& docker inspect -f '{{range .NetworkSettings.Networks}}{{.IPAddress}}{{end}}' $BackendName).Trim()
    $dist = (Join-Path $FrontendDir 'dist').Replace('\', '/')
    $conf = $NginxConf.Replace('\', '/')
    Remove-ContainerIfExists $NginxName
    & docker run -d --name $NginxName --network $Net -p 80:80 `
        --add-host="host.docker.internal:$backendIp" `
        -v "${dist}:/usr/share/nginx/html:ro" `
        -v "${conf}:/etc/nginx/conf.d/default.conf:ro" `
        nginx:1.27-alpine | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'Nginx container startup failed' }

    $nginxReady = $false
    for ($i = 0; $i -lt 15; $i++) {
        Start-Sleep -Seconds 1
        $health = Get-HostHealth
        if ($health -match '"status"\s*:\s*"UP"') {
            $nginxReady = $true
            break
        }
    }
    if (-not $nginxReady) {
        throw 'Nginx proxy health check failed. Inspect: docker logs risk-mvp-nginx'
    }

    Write-Host '[PASS] Stack is up at http://127.0.0.1/ (user: tester / Risk@123456)'
}

function Stop-Stack {
    Assert-Docker
    foreach ($name in @($NginxName, $BackendName, $MysqlName)) {
        if (Test-ContainerExists $name) {
            & docker stop $name | Out-Null
            Write-Host "[STOP] $name"
        }
    }
    Write-Host '[PASS] All stack containers stopped (MySQL data volume kept).'
}

function Show-Status {
    Assert-Docker
    & docker ps -a --filter "name=risk-mvp" --format 'table {{.Names}}\t{{.Status}}\t{{.Ports}}'
}

switch ($Action) {
    'start' { Start-Stack }
    'stop' { Stop-Stack }
    'status' { Show-Status }
}
