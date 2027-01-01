#!/bin/sh
# Risk Analytics MVP 一键自检脚本（Linux/macOS）
# 步骤：1) Maven 全量门禁测试  2) Java 行数巡检  3) 前端类型/规范/单测  4) 前端行数巡检
set -u

SCRIPT_DIR=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
ROOT_DIR=$(CDPATH= cd -- "$SCRIPT_DIR/.." && pwd)
BACKEND_DIR="$ROOT_DIR/backend"
JAVA_SRC_DIR="$BACKEND_DIR/src/main/java"
FRONTEND_DIR="$ROOT_DIR/frontend"
FRONTEND_SRC_DIR="$FRONTEND_DIR/src"

echo "[STEP 1/4] Running backend architecture & SQL gate tests..."
if ! (cd "$BACKEND_DIR" && mvn test); then
    echo "[FAIL] Maven test failed."
    exit 1
fi

echo "[STEP 2/4] Checking Java source file line counts..."
FAIL=0
FILE_LIST=$(find "$JAVA_SRC_DIR" -type f -name '*.java' 2>/dev/null | sort)
OLD_IFS=$IFS
IFS='
'
for FILE in $FILE_LIST; do
    [ -n "$FILE" ] || continue
    LINES=$(wc -l < "$FILE" | tr -d ' ')
    REL=${FILE#"$ROOT_DIR"/}
    if [ "$LINES" -gt 500 ]; then
        echo "[FAIL] $REL ($LINES lines > 500)"
        FAIL=1
    elif [ "$LINES" -gt 300 ]; then
        echo "[WARN] $REL ($LINES lines > 300)"
    fi
done
IFS=$OLD_IFS

if [ "$FAIL" -ne 0 ]; then
    echo "[FAIL] Architecture & SQL lint checks failed."
    exit 1
fi

echo "[STEP 3/4] Running frontend typecheck, lint & tests..."
if [ -f "$FRONTEND_DIR/package.json" ]; then
    if ! (cd "$FRONTEND_DIR" && pnpm run typecheck && pnpm run lint && pnpm run test); then
        echo "[FAIL] Frontend typecheck/lint/test failed."
        exit 1
    fi
else
    echo "[WARN] frontend/package.json not found, skipping frontend gates."
fi

echo "[STEP 4/4] Checking frontend source file line counts..."
if [ -d "$FRONTEND_SRC_DIR" ]; then
    FE_FAIL=0
    FE_FILE_LIST=$(find "$FRONTEND_SRC_DIR" -type f \( -name '*.ts' -o -name '*.vue' \) 2>/dev/null | sort)
    OLD_IFS=$IFS
    IFS='
'
    for FILE in $FE_FILE_LIST; do
        [ -n "$FILE" ] || continue
        LINES=$(wc -l < "$FILE" | tr -d ' ')
        REL=${FILE#"$ROOT_DIR"/}
        if [ "$LINES" -gt 500 ]; then
            echo "[FAIL] $REL ($LINES lines > 500)"
            FE_FAIL=1
        elif [ "$LINES" -gt 300 ]; then
            echo "[WARN] $REL ($LINES lines > 300)"
        fi
    done
    IFS=$OLD_IFS
    if [ "$FE_FAIL" -ne 0 ]; then
        echo "[FAIL] Frontend file line count check failed."
        exit 1
    fi
fi

echo "[PASS] Architecture & SQL lint checks passed."
exit 0
