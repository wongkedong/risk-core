#!/usr/bin/env bash
# Risk Analytics MVP - MySQL 全量初始化脚本（Phase 1-4C 按序幂等执行）
# 用法：
#   ./deploy/mysql/init-all.sh
#   MYSQL_HOST=127.0.0.1 MYSQL_PORT=3307 MYSQL_USER=root MYSQL_PASSWORD=risk_mvp_root ./deploy/mysql/init-all.sh
# 无本机 mysql 客户端时自动回退到 docker exec（容器名由 MYSQL_CONTAINER 指定，默认 risk-mvp-mysql）
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
INIT_DIR="$SCRIPT_DIR/init"

MYSQL_HOST="${MYSQL_HOST:-127.0.0.1}"
MYSQL_PORT="${MYSQL_PORT:-3307}"
MYSQL_USER="${MYSQL_USER:-root}"
MYSQL_PASSWORD="${MYSQL_PASSWORD:-risk_mvp_root}"
MYSQL_CONTAINER="${MYSQL_CONTAINER:-risk-mvp-mysql}"
MYSQL_BIN="${MYSQL_BIN:-mysql}"
USE_DOCKER="${USE_DOCKER:-auto}"

if [ ! -d "$INIT_DIR" ]; then
  echo "[FAIL] init directory not found: $INIT_DIR" >&2
  exit 1
fi

FILES=()
while IFS= read -r file; do
  [ -n "$file" ] && FILES+=("$file")
done < <(find "$INIT_DIR" -maxdepth 1 -type f -name '*.sql' | sort)

if [ "${#FILES[@]}" -eq 0 ]; then
  echo "[FAIL] no SQL scripts found in $INIT_DIR" >&2
  exit 1
fi

use_docker="0"
if [ "$USE_DOCKER" = "1" ]; then
  use_docker="1"
elif [ "$USE_DOCKER" = "auto" ] && ! command -v "$MYSQL_BIN" >/dev/null 2>&1; then
  use_docker="1"
fi

if [ "$use_docker" = "1" ]; then
  if ! command -v docker >/dev/null 2>&1; then
    echo "[FAIL] mysql client not found and docker is unavailable" >&2
    exit 1
  fi
  if [ -z "$(docker inspect -f '{{.State.Running}}' "$MYSQL_CONTAINER" 2>/dev/null || true)" ] ||
     [ "$(docker inspect -f '{{.State.Running}}' "$MYSQL_CONTAINER" 2>/dev/null || true)" != "true" ]; then
    echo "[FAIL] MySQL container is not running: $MYSQL_CONTAINER" >&2
    exit 1
  fi
  echo "[INFO] Using docker exec into container: $MYSQL_CONTAINER"
else
  if ! command -v "$MYSQL_BIN" >/dev/null 2>&1; then
    echo "[FAIL] mysql client not found: $MYSQL_BIN" >&2
    exit 1
  fi
  echo "[INFO] Using mysql client $MYSQL_BIN -> ${MYSQL_HOST}:${MYSQL_PORT}"
fi

run_sql_file() {
  local file="$1"
  local name
  name="$(basename "$file")"
  echo "[INIT] $name"
  if [ "$use_docker" = "1" ]; then
    local docker_args=(exec -i "$MYSQL_CONTAINER" mysql "-u$MYSQL_USER" --default-character-set=utf8mb4)
    if [ -n "$MYSQL_PASSWORD" ]; then
      docker_args+=("-p$MYSQL_PASSWORD")
    fi
    docker "${docker_args[@]}" < "$file"
  else
    local mysql_args=(-h "$MYSQL_HOST" -P "$MYSQL_PORT" "-u$MYSQL_USER" --default-character-set=utf8mb4)
    if [ -n "$MYSQL_PASSWORD" ]; then
      mysql_args+=("-p$MYSQL_PASSWORD")
    fi
    "$MYSQL_BIN" "${mysql_args[@]}" < "$file"
  fi
}

for file in "${FILES[@]}"; do
  run_sql_file "$file"
done

echo "[PASS] MySQL initialization completed (${#FILES[@]} scripts, idempotent)."
