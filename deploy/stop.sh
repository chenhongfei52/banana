#!/bin/bash
# LogAgent 停止脚本 - 优雅关闭

set -e

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
APP_DIR="$(dirname "$SCRIPT_DIR")"
PID_FILE="$APP_DIR/log-agent.pid"
TIMEOUT=30

if [ ! -f "$PID_FILE" ]; then
    echo "PID 文件不存在，尝试查找进程..."
    PID=$(pgrep -f "log-agent-1.0.0.jar" | head -1)
    if [ -z "$PID" ]; then
        echo "LogAgent 未运行"
        exit 0
    fi
else
    PID=$(cat "$PID_FILE")
fi

echo "停止 LogAgent (PID: $PID)..."

# 优雅关闭 - 发送 SIGTERM
kill -TERM "$PID" 2>/dev/null || true

# 等待进程结束
count=0
while kill -0 "$PID" 2>/dev/null; do
    count=$((count + 1))
    if [ $count -ge $TIMEOUT ]; then
        echo "强制终止..."
        kill -9 "$PID" 2>/dev/null || true
        break
    fi
    sleep 1
done

# 清理 PID 文件
rm -f "$PID_FILE"
echo "LogAgent 已停止"
