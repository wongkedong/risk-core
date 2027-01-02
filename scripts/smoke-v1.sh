#!/usr/bin/env bash
# Risk Analytics MVP v1.0 黑盒端到端冒烟脚本（Linux / macOS）
# 仅执行只读查询、登录、流式导出与越权探测，不修改任何业务数据，可重复执行。
# 用法：./scripts/smoke-v1.sh [BASE_URL]
# 默认 BASE_URL=http://localhost:8080，可用环境变量覆盖 TESTER_PASSWORD / ANALYST_PASSWORD。
set -uo pipefail

BASE_URL="${1:-${BASE_URL:-http://localhost:8080}}"
BASE_URL="${BASE_URL%/}"
TESTER_USERNAME="${TESTER_USERNAME:-tester}"
TESTER_PASSWORD="${TESTER_PASSWORD:-Risk@123456}"
ANALYST_USERNAME="${ANALYST_USERNAME:-analyst}"
ANALYST_PASSWORD="${ANALYST_PASSWORD:-Risk@123456}"
CURL_BIN="${CURL_BIN:-curl}"
SLEEP_SECONDS="${SMOKE_POLL_SECONDS:-1}"

TMP_DIR="$(mktemp -d 2>/dev/null || mktemp -d -t risk-smoke)"
trap 'rm -rf "$TMP_DIR"' EXIT

HTTP_STATUS=""
TESTER_TOKEN=""
BASELINE_AUDIT_ID="0"

fail() {
  echo "[FAIL] $*" >&2
  exit 1
}

pass() {
  echo "[PASS] $*"
}

request() {
  local method="$1"
  local path="$2"
  local out="$3"
  local token="${4:-}"
  local data="${5:-}"
  local max_time="${6:-60}"
  local args=(-sS --max-time "$max_time" -o "$out" -w '%{http_code}' -X "$method")
  if [ -n "$token" ]; then
    args+=(-H "Authorization: Bearer $token")
  fi
  if [ -n "$data" ]; then
    args+=(-H "Content-Type: application/json" --data-binary "$data")
  fi
  args+=("$BASE_URL$path")
  if ! HTTP_STATUS="$("$CURL_BIN" "${args[@]}")"; then
    fail "transport error: $method $path"
  fi
}

expect_status() {
  local expected="$1"
  local label="$2"
  if [ "$HTTP_STATUS" != "$expected" ]; then
    fail "$label expected HTTP $expected, got $HTTP_STATUS"
  fi
}

expect_ok_body() {
  local file="$1"
  local label="$2"
  if ! grep -q '"code":"OK"' "$file"; then
    fail "$label response code is not OK"
  fi
}

expect_non_empty_data() {
  local file="$1"
  local label="$2"
  if grep -q '"data":null' "$file" || grep -q '"data":\[\]' "$file"; then
    fail "$label returned empty data"
  fi
}

json_string_field() {
  local file="$1"
  local key="$2"
  grep -o "\"${key}\":\"[^\"]*\"" "$file" 2>/dev/null | head -n 1 | sed 's/^[^:]*:"//; s/"$//'
}

json_first_id() {
  local file="$1"
  grep -o '"id":[0-9][0-9]*' "$file" 2>/dev/null | head -n 1 | cut -d: -f2
}

# 1/8 健康探针
request GET "/api/health" "$TMP_DIR/health.json"
expect_status "200" "GET /api/health"
if ! grep -q '"status":"UP"' "$TMP_DIR/health.json"; then
  fail "GET /api/health status is not UP: $(cat "$TMP_DIR/health.json")"
fi
pass "1/8 GET /api/health returns 200 and status=UP"

# 2/8 tester(ADMIN) 登录并记录审计基线
LOGIN_BODY="{\"username\":\"${TESTER_USERNAME}\",\"password\":\"${TESTER_PASSWORD}\"}"
request POST "/api/auth/login" "$TMP_DIR/tester-login.json" "" "$LOGIN_BODY"
expect_status "200" "tester login"
expect_ok_body "$TMP_DIR/tester-login.json" "tester login"
TESTER_TOKEN="$(json_string_field "$TMP_DIR/tester-login.json" accessToken)"
if [ -z "$TESTER_TOKEN" ]; then
  fail "tester login response missing accessToken"
fi
request GET "/api/admin/audit-logs?username=${TESTER_USERNAME}&page=1&size=1" \
  "$TMP_DIR/audit-baseline.json" "$TESTER_TOKEN"
expect_status "200" "GET /api/admin/audit-logs baseline"
BASELINE_AUDIT_ID="$(json_first_id "$TMP_DIR/audit-baseline.json")"
BASELINE_AUDIT_ID="${BASELINE_AUDIT_ID:-0}"
pass "2/8 tester(ADMIN) login succeeded and accessToken acquired"

# 3/8 字典、指标元数据与已发布台账菜单
request GET "/api/meta/dicts" "$TMP_DIR/dicts.json" "$TESTER_TOKEN"
expect_status "200" "GET /api/meta/dicts"
expect_ok_body "$TMP_DIR/dicts.json" "GET /api/meta/dicts"
expect_non_empty_data "$TMP_DIR/dicts.json" "GET /api/meta/dicts"

request GET "/api/platform/metrics/catalog?moduleKey=overview" "$TMP_DIR/metrics.json" "$TESTER_TOKEN"
expect_status "200" "GET /api/platform/metrics/catalog"
expect_ok_body "$TMP_DIR/metrics.json" "metrics catalog"
expect_non_empty_data "$TMP_DIR/metrics.json" "GET /api/platform/metrics/catalog"

request GET "/api/reports/menus" "$TMP_DIR/report-menus.json" "$TESTER_TOKEN"
expect_status "200" "GET /api/reports/menus"
expect_ok_body "$TMP_DIR/report-menus.json" "GET /api/reports/menus"
expect_non_empty_data "$TMP_DIR/report-menus.json" "GET /api/reports/menus"
pass "3/8 dicts, metric catalog and published report menus fetched"

# 4/8 产品总览、持仓资产配置、交易统计核心查询
request GET "/api/meta/system-context" "$TMP_DIR/context.json" "$TESTER_TOKEN"
expect_status "200" "GET /api/meta/system-context"
expect_ok_body "$TMP_DIR/context.json" "system-context"
PLATFORM_DATE="$(json_string_field "$TMP_DIR/context.json" platformDate)"
if [ -z "$PLATFORM_DATE" ]; then
  fail "system-context missing platformDate"
fi

request GET "/api/meta/portfolios" "$TMP_DIR/portfolios.json" "$TESTER_TOKEN"
expect_status "200" "GET /api/meta/portfolios"
expect_ok_body "$TMP_DIR/portfolios.json" "portfolios"
PORT_ID="$(json_string_field "$TMP_DIR/portfolios.json" portId)"
if [ -z "$PORT_ID" ]; then
  fail "no readable portfolio returned by /api/meta/portfolios"
fi

request GET "/api/analytics/overview/records?portIds=${PORT_ID}&startDate=${PLATFORM_DATE}&endDate=${PLATFORM_DATE}&page=1&size=5" \
  "$TMP_DIR/overview.json" "$TESTER_TOKEN"
expect_status "200" "overview records"
expect_ok_body "$TMP_DIR/overview.json" "overview records"

request GET "/api/analytics/holding/allocation?portIds=${PORT_ID}&bizDate=${PLATFORM_DATE}&penetrationMode=DIRECT&dimension=SEC_TYPE" \
  "$TMP_DIR/allocation.json" "$TESTER_TOKEN"
expect_status "200" "holding allocation"
expect_ok_body "$TMP_DIR/allocation.json" "holding allocation"

request GET "/api/analytics/trade/summary?portIds=${PORT_ID}&startDate=${PLATFORM_DATE}&endDate=${PLATFORM_DATE}" \
  "$TMP_DIR/trade-summary.json" "$TESTER_TOKEN"
expect_status "200" "trade summary"
expect_ok_body "$TMP_DIR/trade-summary.json" "trade summary"
pass "4/8 overview, holding allocation and trade summary queries returned 200"

# 5/8 已发布标杆台账查询
REPORT_BODY="{\"portIds\":[\"${PORT_ID}\"],\"startDate\":\"${PLATFORM_DATE}\",\"endDate\":\"${PLATFORM_DATE}\",\"filters\":[],\"page\":1,\"size\":5}"
request POST "/api/reports/holding_valuation_ledger/query" "$TMP_DIR/report-query.json" \
  "$TESTER_TOKEN" "$REPORT_BODY"
expect_status "200" "report holding_valuation_ledger query"
expect_ok_body "$TMP_DIR/report-query.json" "report query"
pass "5/8 published report holding_valuation_ledger query returned 200"

# 6/8 流式导出 UTF-8 BOM 校验
request GET "/api/analytics/overview/export?portIds=${PORT_ID}&startDate=${PLATFORM_DATE}&endDate=${PLATFORM_DATE}" \
  "$TMP_DIR/overview-export.csv" "$TESTER_TOKEN" "" 120
expect_status "200" "overview streaming export"
BOM_HEX="$(od -An -tx1 -N3 "$TMP_DIR/overview-export.csv" | tr -d ' \n')"
if [ "$BOM_HEX" != "efbbbf" ]; then
  fail "streaming export missing UTF-8 BOM, first bytes=$BOM_HEX"
fi
pass "6/8 streaming export returned 200 with UTF-8 BOM (EF BB BF)"

# 7/8 analyst(USER) 越权拦截
ANALYST_BODY="{\"username\":\"${ANALYST_USERNAME}\",\"password\":\"${ANALYST_PASSWORD}\"}"
request POST "/api/auth/login" "$TMP_DIR/analyst-login.json" "" "$ANALYST_BODY"
expect_status "200" "analyst login"
expect_ok_body "$TMP_DIR/analyst-login.json" "analyst login"
ANALYST_TOKEN="$(json_string_field "$TMP_DIR/analyst-login.json" accessToken)"
if [ -z "$ANALYST_TOKEN" ]; then
  fail "analyst login response missing accessToken"
fi
request GET "/api/admin/users" "$TMP_DIR/analyst-admin-users.json" "$ANALYST_TOKEN"
if [ "$HTTP_STATUS" != "403" ]; then
  fail "analyst GET /api/admin/users expected HTTP 403, got $HTTP_STATUS"
fi
if ! grep -q '"code":"FORBIDDEN"' "$TMP_DIR/analyst-admin-users.json"; then
  fail "analyst GET /api/admin/users missing FORBIDDEN response"
fi
pass "7/8 analyst(USER) blocked by GET /api/admin/users with 403"

# 8/8 审计异步落盘（登录、查询、导出 + durationMs）
AUDIT_READY="0"
for _ in $(seq 1 15); do
  request GET "/api/admin/audit-logs?username=${TESTER_USERNAME}&page=1&size=100" \
    "$TMP_DIR/audit.json" "$TESTER_TOKEN"
  if [ "$HTTP_STATUS" = "200" ] \
    && grep -q '"code":"OK"' "$TMP_DIR/audit.json" \
    && grep -q '"category":"AUTH"' "$TMP_DIR/audit.json" \
    && grep -q '"category":"QUERY"' "$TMP_DIR/audit.json" \
    && grep -q '"category":"EXPORT"' "$TMP_DIR/audit.json" \
    && grep -q '"durationMs":[0-9]' "$TMP_DIR/audit.json" \
    && ! grep -q '"durationMs":null' "$TMP_DIR/audit.json"; then
    LATEST_AUDIT_ID="$(json_first_id "$TMP_DIR/audit.json")"
    if [ -n "$LATEST_AUDIT_ID" ] && [ "$LATEST_AUDIT_ID" -gt "$BASELINE_AUDIT_ID" ]; then
      AUDIT_READY="1"
      break
    fi
  fi
  sleep "$SLEEP_SECONDS"
done
if [ "$AUDIT_READY" != "1" ]; then
  fail "audit logs for AUTH/QUERY/EXPORT with durationMs not persisted in time"
fi
pass "8/8 audit logs persisted AUTH/QUERY/EXPORT records with durationMs"

echo "[PASS] v1.0 smoke test all 8 checks passed (baseUrl=${BASE_URL})"
