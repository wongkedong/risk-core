# Risk Analytics MVP v1.0 黑盒端到端冒烟脚本（Windows PowerShell）
# 仅执行只读查询、登录、流式导出与越权探测，不修改任何业务数据，可重复执行。
param(
    [string]$BaseUrl = $(if ($env:BASE_URL) { $env:BASE_URL } else { 'http://localhost:8080' }),
    [string]$TesterUsername = $(if ($env:TESTER_USERNAME) { $env:TESTER_USERNAME } else { 'tester' }),
    [string]$TesterPassword = $(if ($env:TESTER_PASSWORD) { $env:TESTER_PASSWORD } else { 'Risk@123456' }),
    [string]$AnalystUsername = $(if ($env:ANALYST_USERNAME) { $env:ANALYST_USERNAME } else { 'analyst' }),
    [string]$AnalystPassword = $(if ($env:ANALYST_PASSWORD) { $env:ANALYST_PASSWORD } else { 'Risk@123456' }),
    [int]$PollIntervalSeconds = 1
)

$ErrorActionPreference = 'Stop'
$BaseUrl = $BaseUrl.TrimEnd('/')
$TempDir = Join-Path ([System.IO.Path]::GetTempPath()) ("risk-smoke-" + [Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $TempDir -Force | Out-Null

function Fail([string]$Message) {
    Write-Host "[FAIL] $Message"
    Remove-Item -LiteralPath $TempDir -Recurse -Force -ErrorAction SilentlyContinue
    exit 1
}

function Pass([string]$Message) {
    Write-Host "[PASS] $Message"
}

function Invoke-Http {
    param(
        [string]$Method,
        [string]$Path,
        [string]$Token = '',
        [string]$JsonBody = '',
        [string]$OutputFile = '',
        [int]$TimeoutSeconds = 60
    )
    $request = [System.Net.HttpWebRequest]::Create("$BaseUrl$Path")
    $request.Method = $Method
    $request.Timeout = $TimeoutSeconds * 1000
    $request.ReadWriteTimeout = $TimeoutSeconds * 1000
    $request.Accept = '*/*'
    if ($Token) {
        $request.Headers.Add('Authorization', "Bearer $Token")
    }
    if ($JsonBody) {
        $request.ContentType = 'application/json; charset=utf-8'
        $bytes = [System.Text.Encoding]::UTF8.GetBytes($JsonBody)
        $request.ContentLength = $bytes.Length
        $stream = $request.GetRequestStream()
        try {
            $stream.Write($bytes, 0, $bytes.Length)
        } finally {
            $stream.Close()
        }
    }
    try {
        $response = [System.Net.HttpWebResponse]$request.GetResponse()
    } catch [System.Net.WebException] {
        if ($_.Exception.Response) {
            $response = [System.Net.HttpWebResponse]$_.Exception.Response
        } else {
            throw
        }
    }
    try {
        $status = [int]$response.StatusCode
        $content = ''
        if ($OutputFile) {
            $respStream = $response.GetResponseStream()
            $fileStream = [System.IO.File]::Create($OutputFile)
            try {
                $respStream.CopyTo($fileStream)
            } finally {
                $fileStream.Close()
                $respStream.Close()
            }
        } else {
            $reader = New-Object System.IO.StreamReader($response.GetResponseStream(), [System.Text.Encoding]::UTF8)
            try {
                $content = $reader.ReadToEnd()
            } finally {
                $reader.Close()
            }
        }
        return @{ Status = $status; Content = $content }
    } finally {
        $response.Close()
    }
}

function Convert-JsonOrFail([string]$Content, [string]$Label) {
    try {
        return $Content | ConvertFrom-Json
    } catch {
        throw "$Label response is not valid JSON"
    }
}

function Get-FirstItemId($AuditJson) {
    $items = @($AuditJson.data.items)
    if ($items.Count -eq 0) { return 0 }
    return [long]$items[0].id
}

# 1/8 健康探针
$health = Invoke-Http -Method 'GET' -Path '/api/health'
if ($health.Status -ne 200) { Fail "GET /api/health expected HTTP 200, got $($health.Status)" }
$healthJson = $null
try { $healthJson = $health.Content | ConvertFrom-Json } catch { Fail 'GET /api/health response is not valid JSON' }
if ($healthJson.status -ne 'UP') { Fail "GET /api/health status is not UP: $($health.Content)" }
Pass '1/8 GET /api/health returns 200 and status=UP'

# 2/8 tester(ADMIN) 登录并记录审计基线
$testerLoginBody = @{ username = $TesterUsername; password = $TesterPassword } | ConvertTo-Json -Compress
$testerLogin = Invoke-Http -Method 'POST' -Path '/api/auth/login' -JsonBody $testerLoginBody
if ($testerLogin.Status -ne 200) { Fail "tester login expected HTTP 200, got $($testerLogin.Status)" }
$testerLoginJson = Convert-JsonOrFail $testerLogin.Content 'tester login'
if ($testerLoginJson.code -ne 'OK' -or -not $testerLoginJson.data.accessToken) {
    Fail 'tester login response missing accessToken'
}
$testerToken = [string]$testerLoginJson.data.accessToken

$baselineAudit = Invoke-Http -Method 'GET' -Path "/api/admin/audit-logs?username=$TesterUsername&page=1&size=1" -Token $testerToken
if ($baselineAudit.Status -ne 200) { Fail "audit baseline expected HTTP 200, got $($baselineAudit.Status)" }
$baselineJson = Convert-JsonOrFail $baselineAudit.Content 'audit baseline'
$baselineAuditId = Get-FirstItemId $baselineJson
Pass '2/8 tester(ADMIN) login succeeded and accessToken acquired'

# 3/8 字典、指标元数据与已发布台账菜单
$dicts = Invoke-Http -Method 'GET' -Path '/api/meta/dicts' -Token $testerToken
if ($dicts.Status -ne 200) { Fail "GET /api/meta/dicts expected HTTP 200, got $($dicts.Status)" }
$dictsJson = Convert-JsonOrFail $dicts.Content 'dicts'
if ($dictsJson.code -ne 'OK' -or @($dictsJson.data).Count -eq 0) { Fail 'GET /api/meta/dicts returned empty data' }

$metrics = Invoke-Http -Method 'GET' -Path '/api/platform/metrics/catalog?moduleKey=overview' -Token $testerToken
if ($metrics.Status -ne 200) { Fail "metrics catalog expected HTTP 200, got $($metrics.Status)" }
$metricsJson = Convert-JsonOrFail $metrics.Content 'metrics catalog'
if ($metricsJson.code -ne 'OK' -or @($metricsJson.data).Count -eq 0) { Fail 'metrics catalog returned empty data' }

$menus = Invoke-Http -Method 'GET' -Path '/api/reports/menus' -Token $testerToken
if ($menus.Status -ne 200) { Fail "GET /api/reports/menus expected HTTP 200, got $($menus.Status)" }
$menusJson = Convert-JsonOrFail $menus.Content 'report menus'
if ($menusJson.code -ne 'OK' -or @($menusJson.data).Count -eq 0) { Fail 'GET /api/reports/menus returned empty data' }
Pass '3/8 dicts, metric catalog and published report menus fetched'

# 4/8 产品总览、持仓资产配置、交易统计核心查询
$context = Invoke-Http -Method 'GET' -Path '/api/meta/system-context' -Token $testerToken
if ($context.Status -ne 200) { Fail "system-context expected HTTP 200, got $($context.Status)" }
$contextJson = Convert-JsonOrFail $context.Content 'system-context'
$platformDate = [string]$contextJson.data.platformDate
if (-not $platformDate) { Fail 'system-context missing platformDate' }

$portfolios = Invoke-Http -Method 'GET' -Path '/api/meta/portfolios' -Token $testerToken
if ($portfolios.Status -ne 200) { Fail "portfolios expected HTTP 200, got $($portfolios.Status)" }
$portfoliosJson = Convert-JsonOrFail $portfolios.Content 'portfolios'
$portfolioItems = @($portfoliosJson.data)
if ($portfolioItems.Count -eq 0 -or -not $portfolioItems[0].portId) { Fail 'no readable portfolio returned' }
$portId = [string]$portfolioItems[0].portId

$overview = Invoke-Http -Method 'GET' -Path "/api/analytics/overview/records?portIds=$portId&startDate=$platformDate&endDate=$platformDate&page=1&size=5" -Token $testerToken
if ($overview.Status -ne 200) { Fail "overview records expected HTTP 200, got $($overview.Status)" }
$overviewJson = Convert-JsonOrFail $overview.Content 'overview'
if ($overviewJson.code -ne 'OK') { Fail 'overview records response code is not OK' }

$allocation = Invoke-Http -Method 'GET' -Path "/api/analytics/holding/allocation?portIds=$portId&bizDate=$platformDate&penetrationMode=DIRECT&dimension=SEC_TYPE" -Token $testerToken
if ($allocation.Status -ne 200) { Fail "holding allocation expected HTTP 200, got $($allocation.Status)" }
$allocationJson = Convert-JsonOrFail $allocation.Content 'allocation'
if ($allocationJson.code -ne 'OK') { Fail 'holding allocation response code is not OK' }

$trade = Invoke-Http -Method 'GET' -Path "/api/analytics/trade/summary?portIds=$portId&startDate=$platformDate&endDate=$platformDate" -Token $testerToken
if ($trade.Status -ne 200) { Fail "trade summary expected HTTP 200, got $($trade.Status)" }
$tradeJson = Convert-JsonOrFail $trade.Content 'trade summary'
if ($tradeJson.code -ne 'OK') { Fail 'trade summary response code is not OK' }
Pass '4/8 overview, holding allocation and trade summary queries returned 200'

# 5/8 已发布标杆台账查询
$reportBody = @{
    portIds = @($portId)
    startDate = $platformDate
    endDate = $platformDate
    filters = @()
    page = 1
    size = 5
} | ConvertTo-Json -Depth 5 -Compress
$reportQuery = Invoke-Http -Method 'POST' -Path '/api/reports/holding_valuation_ledger/query' -Token $testerToken -JsonBody $reportBody
if ($reportQuery.Status -ne 200) { Fail "report query expected HTTP 200, got $($reportQuery.Status)" }
$reportJson = Convert-JsonOrFail $reportQuery.Content 'report query'
if ($reportJson.code -ne 'OK') { Fail 'report query response code is not OK' }
Pass '5/8 published report holding_valuation_ledger query returned 200'

# 6/8 流式导出 UTF-8 BOM 校验
$exportFile = Join-Path $TempDir 'overview-export.csv'
$export = Invoke-Http -Method 'GET' -Path "/api/analytics/overview/export?portIds=$portId&startDate=$platformDate&endDate=$platformDate" -Token $testerToken -OutputFile $exportFile -TimeoutSeconds 120
if ($export.Status -ne 200) { Fail "streaming export expected HTTP 200, got $($export.Status)" }
$bytes = [System.IO.File]::ReadAllBytes($exportFile)
if ($bytes.Length -lt 3 -or $bytes[0] -ne 0xEF -or $bytes[1] -ne 0xBB -or $bytes[2] -ne 0xBF) {
    Fail 'streaming export missing UTF-8 BOM (EF BB BF)'
}
Pass '6/8 streaming export returned 200 with UTF-8 BOM (EF BB BF)'

# 7/8 analyst(USER) 越权拦截
$analystLoginBody = @{ username = $AnalystUsername; password = $AnalystPassword } | ConvertTo-Json -Compress
$analystLogin = Invoke-Http -Method 'POST' -Path '/api/auth/login' -JsonBody $analystLoginBody
if ($analystLogin.Status -ne 200) { Fail "analyst login expected HTTP 200, got $($analystLogin.Status)" }
$analystLoginJson = Convert-JsonOrFail $analystLogin.Content 'analyst login'
if ($analystLoginJson.code -ne 'OK' -or -not $analystLoginJson.data.accessToken) {
    Fail 'analyst login response missing accessToken'
}
$analystToken = [string]$analystLoginJson.data.accessToken
$forbidden = Invoke-Http -Method 'GET' -Path '/api/admin/users' -Token $analystToken
if ($forbidden.Status -ne 403) { Fail "analyst GET /api/admin/users expected HTTP 403, got $($forbidden.Status)" }
$forbiddenJson = Convert-JsonOrFail $forbidden.Content 'analyst admin users'
if ($forbiddenJson.code -ne 'FORBIDDEN') { Fail 'analyst admin users response code is not FORBIDDEN' }
Pass '7/8 analyst(USER) blocked by GET /api/admin/users with 403'

# 8/8 审计异步落盘（登录、查询、导出 + durationMs）
$auditReady = $false
for ($i = 0; $i -lt 15; $i++) {
    $audit = Invoke-Http -Method 'GET' -Path "/api/admin/audit-logs?username=$TesterUsername&page=1&size=100" -Token $testerToken
    if ($audit.Status -eq 200) {
        $auditJson = Convert-JsonOrFail $audit.Content 'audit logs'
        $items = @($auditJson.data.items)
        $categories = @($items | ForEach-Object { $_.category })
        $allHaveDuration = $items.Count -gt 0
        foreach ($item in $items) {
            if ($null -eq $item.durationMs) { $allHaveDuration = $false; break }
        }
        $latestAuditId = Get-FirstItemId $auditJson
        if (@($categories | Where-Object { $_ -eq 'AUTH' }).Count -gt 0 `
            -and @($categories | Where-Object { $_ -eq 'QUERY' }).Count -gt 0 `
            -and @($categories | Where-Object { $_ -eq 'EXPORT' }).Count -gt 0 `
            -and $allHaveDuration `
            -and $latestAuditId -gt $baselineAuditId) {
            $auditReady = $true
            break
        }
    }
    Start-Sleep -Seconds $PollIntervalSeconds
}
if (-not $auditReady) { Fail 'audit logs for AUTH/QUERY/EXPORT with durationMs not persisted in time' }
Pass '8/8 audit logs persisted AUTH/QUERY/EXPORT records with durationMs'

Remove-Item -LiteralPath $TempDir -Recurse -Force -ErrorAction SilentlyContinue
Write-Host "[PASS] v1.0 smoke test all 8 checks passed (baseUrl=$BaseUrl)"
exit 0
