#!/usr/bin/env bash

echo "Đang dừng các Blockchain Nodes đang chạy..."
pkill -f "Main.*--port=800" 2>/dev/null || true
pkill -f "Main.*--bootstrap" 2>/dev/null || true
pkill -f "Main.*--gui" 2>/dev/null || true
pkill -f "run-node.sh" 2>/dev/null || true
echo "✅ Đã dừng toàn bộ các nodes."
