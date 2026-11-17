#!/usr/bin/env bash
set -e

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$SCRIPT_DIR"

echo "=========================================================="
echo "🌟 KHỞI ĐỘNG CỤM BLOCKCHAIN: 1 BOOTSTRAP SEED + 3 GUI NODES"
echo "=========================================================="

# Đảm bảo source đã được biên dịch mới nhất
./mvnw -o compile -q

echo "0. Khởi động Bootstrap Seed Node (chạy ngầm điều phối danh bạ) trên port 8000..."
./run-node.sh --bootstrap --port=8000 > /tmp/blockchain-bootstrap.log 2>&1 &
PID0=$!
sleep 1.5

echo "1. Khởi động Node 1 (GUI) trên port 8001 (kết nối Seed :8000)..."
./run-node.sh --gui --port=8001 --id=node-1 &
PID1=$!
sleep 1.2

echo "2. Khởi động Node 2 (GUI) trên port 8002 (kết nối Seed :8000)..."
./run-node.sh --gui --port=8002 --id=node-2 &
PID2=$!
sleep 1.2

echo "3. Khởi động Node 3 (GUI) trên port 8003 (kết nối Seed :8000)..."
./run-node.sh --gui --port=8003 --id=node-3 &
PID3=$!

echo "=========================================================="
echo "✅ Đã bật thành công cụm mạng Blockchain:"
echo "   - Bootstrap Seed Node : PID $PID0 (Port 8000, log: /tmp/blockchain-bootstrap.log)"
echo "   - Node 1 GUI         : PID $PID1 (Port 8001)"
echo "   - Node 2 GUI         : PID $PID2 (Port 8002)"
echo "   - Node 3 GUI         : PID $PID3 (Port 8003)"
echo "   -> Các node 8001, 8002, 8003 sẽ tự động bắt tay qua Seed 8000"
echo "Để tắt toàn bộ cụm: chạy ./stop-nodes.sh"
echo "=========================================================="
