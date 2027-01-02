#!/usr/bin/env bash
# Risk Analytics MVP v1.0 x86_64 Linux 一键打包发布脚本
# 用法：bash deploy/bare-metal/linux/package-release.sh
# 可选环境变量：VERSION（默认 v1.0.0）、OUTPUT_DIR（默认 release/）、SKIP_BUILD=1 复用已构建产物
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "$SCRIPT_DIR/../../.." && pwd)"

VERSION="${VERSION:-v1.0.0}"
TARGET_ARCH="${TARGET_ARCH:-x86_64}"
OUTPUT_DIR="${OUTPUT_DIR:-$ROOT_DIR/release}"
SKIP_BUILD="${SKIP_BUILD:-0}"
RELEASE_NAME="risk-platform-${VERSION}-linux-${TARGET_ARCH}"

log() {
  echo "[package] $*"
}

require_cmd() {
  if ! command -v "$1" >/dev/null 2>&1; then
    echo "[FAIL] required command not found: $1" >&2
    exit 1
  fi
}

require_cmd mvn
require_cmd pnpm
require_cmd tar

if [ "$SKIP_BUILD" != "1" ]; then
  log "building backend jar..."
  (cd "$ROOT_DIR/backend" && mvn -B -q -DskipTests package)

  log "building frontend dist..."
  (cd "$ROOT_DIR/frontend" && pnpm install --frozen-lockfile && pnpm run build)
else
  log "SKIP_BUILD=1, reuse existing backend/target and frontend/dist"
fi

JAR_FILE="$(find "$ROOT_DIR/backend/target" -maxdepth 1 -type f -name 'risk-core-*.jar' ! -name '*.original' | sort | head -n 1)"
if [ -z "$JAR_FILE" ]; then
  echo "[FAIL] backend executable jar not found under backend/target" >&2
  exit 1
fi
if [ ! -f "$ROOT_DIR/frontend/dist/index.html" ]; then
  echo "[FAIL] frontend/dist/index.html not found, run frontend build first" >&2
  exit 1
fi

mkdir -p "$OUTPUT_DIR"
OUTPUT_DIR="$(cd "$OUTPUT_DIR" && pwd)"
RELEASE_DIR="$OUTPUT_DIR/$RELEASE_NAME"

log "assembling release directory: $RELEASE_DIR"
rm -rf "$RELEASE_DIR"
mkdir -p \
  "$RELEASE_DIR/backend" \
  "$RELEASE_DIR/frontend/dist" \
  "$RELEASE_DIR/mysql" \
  "$RELEASE_DIR/systemd" \
  "$RELEASE_DIR/nginx" \
  "$RELEASE_DIR/config"

cp "$JAR_FILE" "$RELEASE_DIR/backend/risk-core.jar"
cp -R "$ROOT_DIR/frontend/dist/." "$RELEASE_DIR/frontend/dist/"
cp -R "$ROOT_DIR/deploy/mysql/init" "$RELEASE_DIR/mysql/init"
cp "$ROOT_DIR/deploy/mysql/init-all.sh" "$RELEASE_DIR/mysql/init-all.sh"
chmod +x "$RELEASE_DIR/mysql/init-all.sh"
cp "$ROOT_DIR/backend/src/main/resources/application-prod.yml" "$RELEASE_DIR/config/application-prod.yml"
cp "$SCRIPT_DIR/risk-platform.service" "$RELEASE_DIR/systemd/risk-platform.service"
cp "$SCRIPT_DIR/nginx-site.conf" "$RELEASE_DIR/nginx/nginx-site.conf"
cp "$SCRIPT_DIR/env.conf.example" "$RELEASE_DIR/env.conf.example"
printf '%s\n' "$VERSION" > "$RELEASE_DIR/VERSION"

log "creating archive..."
tar -C "$OUTPUT_DIR" -czf "$OUTPUT_DIR/${RELEASE_NAME}.tar.gz" "$RELEASE_NAME"

log "PASS: release directory = $RELEASE_DIR"
log "PASS: release archive   = $OUTPUT_DIR/${RELEASE_NAME}.tar.gz"
