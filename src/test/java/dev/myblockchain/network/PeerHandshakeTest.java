package dev.myblockchain.network;

import dev.myblockchain.core.Blockchain;
import dev.myblockchain.network.connection.ConnectionState;
import dev.myblockchain.network.connection.PeerConnection;
import dev.myblockchain.network.peer.PeerManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;

class PeerHandshakeTest {

    @Test
    @DisplayName("P2P Handshake: Khởi động 2 Node Localhost, kết nối và bắt tay chuyển sang ACTIVE thành công")
    void testTwoNodesHandshakeSuccess() throws IOException, InterruptedException {
        System.out.println("\n=== TEST: Two Nodes P2P Handshake ===");

        Blockchain chainNode1 = new Blockchain(2);
        Blockchain chainNode2 = new Blockchain(2);

        try (PeerManager node1 = new PeerManager("node-1", 0, chainNode1);
             PeerManager node2 = new PeerManager("node-2", 0, chainNode2)) {

            node1.start();
            node2.start();

            assertTrue(node1.getActualPort() > 0);
            assertTrue(node2.getActualPort() > 0);

            // Node 1 chủ động kết nối tới cổng của Node 2
            PeerConnection connFrom1To2 = node1.connectTo("localhost", node2.getActualPort());

            // Chờ tối đa 2.0 giây để chu trình bắt tay mạng hoàn tất
            long deadline = System.currentTimeMillis() + 2000;
            while (System.currentTimeMillis() < deadline) {
                if (connFrom1To2.getState() == ConnectionState.ACTIVE &&
                        node1.getActivePeers().containsKey("node-2") &&
                        node2.getActivePeers().containsKey("node-1")) {
                    break;
                }
                Thread.sleep(1000);
            }

            // Kiểm chứng ở phía Node 1
            assertEquals(ConnectionState.ACTIVE, connFrom1To2.getState(), "Kết nối từ Node 1 sang Node 2 phải đạt trạng thái ACTIVE");
            assertTrue(connFrom1To2.isConnected());
            assertNotNull(node1.getActivePeers().get("node-2"), "Node 1 phải ghi nhận node-2 trong activePeers");
            assertEquals("node-2", connFrom1To2.getRemotePeerInfo().nodeId());

            // Kiểm chứng ở phía Node 2
            assertEquals(1, node2.getActivePeers().size(), "Node 2 phải ghi nhận đúng 1 peer hoạt động");
            PeerConnection connAtNode2 = node2.getActivePeers().get("node-1");
            assertNotNull(connAtNode2, "Node 2 phải ghi nhận node-1 trong activePeers");
            assertEquals(ConnectionState.ACTIVE, connAtNode2.getState(), "Kết nối tại Node 2 cũng phải đạt trạng thái ACTIVE");
            assertEquals("node-1", connAtNode2.getRemotePeerInfo().nodeId());

            System.out.println("Handshake verified successfully between Node 1 and Node 2!");
        }
    }
}