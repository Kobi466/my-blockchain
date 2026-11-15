package dev.myblockchain.network;

import dev.myblockchain.core.Blockchain;
import dev.myblockchain.network.connection.ConnectionState;
import dev.myblockchain.network.connection.PeerConnection;
import dev.myblockchain.network.peer.PeerManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;

class PeerHeartbeatTest {

    @Test
    @DisplayName("Heartbeat: Node gửi PING, nhận PONG và cập nhật lastSeen")
    void testPingPongKeepsPeerAlive() throws IOException, InterruptedException {
        System.out.println("\n=======================================================");
        System.out.println("=== TEST 1: Heartbeat PING / PONG & Cập nhật lastSeen ===");
        System.out.println("=======================================================");

        long sharedGenesis = System.currentTimeMillis();
        Blockchain chain1 = new Blockchain(2, sharedGenesis);
        Blockchain chain2 = new Blockchain(2, sharedGenesis);

        try (PeerManager node1 = new PeerManager("node-1", 0, chain1);
             PeerManager node2 = new PeerManager("node-2", 0, chain2)) {

            node1.start();
            node2.start();
            System.out.println("[INIT] Khởi động Node 1 (port " + node1.getActualPort() + ") & Node 2 (port " + node2.getActualPort() + ")");

            PeerConnection conn = node1.connectTo("localhost", node2.getActualPort());

            long deadline = System.currentTimeMillis() + 2000;
            while (System.currentTimeMillis() < deadline) {
                if (conn.getState() == ConnectionState.ACTIVE) break;
                Thread.sleep(20);
            }
            assertEquals(ConnectionState.ACTIVE, conn.getState());
            System.out.println("[CONNECT] Bắt tay thành công | State: " + conn.getState());

            long lastSeenBefore = conn.getLastSeen();
            System.out.println("[TRƯỚC PING] lastSeen = " + lastSeenBefore + " ms");

            Thread.sleep(50);

            // Gửi PING tới node 2
            System.out.println("[PING] Node 1 đang gửi gói tin PING tới Node 2...");
            node1.sendPing(conn);

            // Chờ nhận PONG phản hồi
            deadline = System.currentTimeMillis() + 2000;
            while (System.currentTimeMillis() < deadline) {
                if (conn.getLastSeen() > lastSeenBefore) break;
                Thread.sleep(20);
            }

            long lastSeenAfter = conn.getLastSeen();
            System.out.println("[SAU PONG]   lastSeen = " + lastSeenAfter + " ms (tăng +" + (lastSeenAfter - lastSeenBefore) + " ms)");
            System.out.println("[STATUS]     ConnectionState hiện tại: " + conn.getState());

            assertTrue(conn.getLastSeen() > lastSeenBefore, "lastSeen phải được cập nhật sau khi nhận PONG");
            assertEquals(ConnectionState.ACTIVE, conn.getState(), "Kết nối vẫn phải ACTIVE");

            System.out.println("[SUCCESS] Cơ chế PING/PONG hoạt động ổn định, kết nối được duy trì!\n");
        }
    }

    @Test
    @DisplayName("Heartbeat Timeout: Peer không phản hồi vượt quá timeout sẽ bị đóng và xóa khỏi activePeers")
    void testUnresponsivePeerIsDropped() throws IOException, InterruptedException {
        System.out.println("\n=======================================================");
        System.out.println("=== TEST 2: Heartbeat Timeout & Loại bỏ Peer chết ===");
        System.out.println("=======================================================");

        long sharedGenesis = System.currentTimeMillis();
        Blockchain chain1 = new Blockchain(2, sharedGenesis);
        Blockchain chain2 = new Blockchain(2, sharedGenesis);

        try (PeerManager node1 = new PeerManager("node-1", 0, chain1);
             PeerManager node2 = new PeerManager("node-2", 0, chain2)) {

            node1.start();
            node2.start();
            System.out.println("[INIT] Khởi động Node 1 (port " + node1.getActualPort() + ") & Node 2 (port " + node2.getActualPort() + ")");

            PeerConnection conn = node1.connectTo("localhost", node2.getActualPort());

            long deadline = System.currentTimeMillis() + 2000;
            while (System.currentTimeMillis() < deadline) {
                if (conn.getState() == ConnectionState.ACTIVE && node1.getActivePeers().containsKey("node-2")) break;
                Thread.sleep(20);
            }

            assertEquals(1, node1.getActivePeers().size());
            System.out.println("[TRƯỚC TIMEOUT]");
            System.out.println("   -> Active peers của Node 1 : " + node1.getActivePeers().keySet() + " (size: " + node1.getActivePeers().size() + ")");
            System.out.println("   -> Trạng thái kết nối      : " + conn.getState());
            System.out.println("   -> lastSeen                : " + conn.getLastSeen() + " ms");

            // Giả lập timeout: chờ 60ms và kiểm tra với timeout = 40ms
            System.out.println("\n[SIMULATE] Giả lập im lặng 60ms (vượt ngưỡng timeout 40ms)...");
            Thread.sleep(60);
            System.out.println("[HEALTH CHECK] Gọi node1.checkPeerHealth(40)...");
            node1.checkPeerHealth(40);

            System.out.println("\n[SAU TIMEOUT]");
            System.out.println("   -> Active peers của Node 1 : " + node1.getActivePeers().keySet() + " (size: " + node1.getActivePeers().size() + ")");
            System.out.println("   -> Trạng thái kết nối      : " + conn.getState());

            // Node 2 phải bị loại khỏi activePeers của Node 1
            assertEquals(0, node1.getActivePeers().size(), "Peer không phản hồi phải bị xóa khỏi activePeers");
            assertEquals(ConnectionState.DISCONNECTED, conn.getState(), "Kết nối phải chuyển sang DISCONNECTED");

            System.out.println("[SUCCESS] Đã phát hiện timeout, đóng socket và xóa Node 2 khỏi danh sách activePeers!\n");
        }
    }
}