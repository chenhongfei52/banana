#!/bin/bash
# LogAgent 启动脚本
# 用法: ./start.sh [配置文件路径]

set -e

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
APP_DIR="$(dirname "$SCRIPT_DIR")"
JAR_FILE="$APP_DIR/target/log-agent-1.0.0.jar"
CONFIG_FILE="${1:-$APP_DIR/src/main/resources/config.yaml}"
LOG_DIR="$APP_DIR/logs"
PID_FILE="$APP_DIR/log-agent.pid"

# 创建日志目录
mkdir -p "$LOG_DIR"

# 检查 JAR 文件
if [ ! -f "$JAR_FILE" ]; then
    echo "ERROR: JAR 文件不存在: $JAR_FILE"
    echo "请先运行: mvn package"
    exit 1
fi

# 检查配置文件
if [ ! -f "$CONFIG_FILE" ]; then
    echo "ERROR: 配置文件不存在: $CONFIG_FILE"
    exit 1
fi

# 检查是否已运行
if [ -f "$PID_FILE" ]; then
    PID=$(cat "$PID_FILE")
    if kill -0 "$PID" 2>/dev/null; then
        echo "LogAgent 已在运行 (PID: $PID)"
        exit 0
    else
        rm -f "$PID_FILE"
    fi
fi

# 启动应用
echo "启动 LogAgent..."
echo "配置文件: $CONFIG_FILE"
echo "日志目录: $LOG_DIR"

nohup java \
    -Xms256m -Xmx512m \
    -XX:+ExitOnOutOfMemoryError \
    -Dlogfile.name=log-agent \
    -jar "$JAR_FILE" "$CONFIG_FILE" \
    >> "$LOG_DIR/stdout.log" 2>&1 &

PID=$!
echo $PID > "$PID_FILE"
echo "LogAgent 已启动 (PID: $PID)"
echo "日志输出: $LOG_DIR/stdout.log"
