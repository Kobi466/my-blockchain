package dev.myblockchain.network;

import dev.myblockchain.core.Blockchain;
import dev.myblockchain.network.connection.ConnectionState;
import dev.myblockchain.network.peer.PeerManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;

class PeerDiscoveryTest {

    @Test
    @DisplayName("Peer Discovery: Node A kết nối Node B, Node B chia sẻ Node C -> Node A tự động kết nối Node C")
    void testAutomaticPeerDiscoveryAndConnection() throws IOException, InterruptedException {
        System.out.println("\n=== TEST: Automatic Peer Discovery ===");

        long sharedGenesis = System.currentTimeMillis();
        Blockchain chainA = new Blockchain(2, sharedGenesis);
        Blockchain chainB = new Blockchain(2, sharedGenesis);
        Blockchain chainC = new Blockchain(2, sharedGenesis);

        try (PeerManager nodeA = new PeerManager("node-A", 0, chainA);
             PeerManager nodeB = new PeerManager("node-B", 0, chainB);
             PeerManager nodeC = new PeerManager("node-C", 0, chainC)) {

            nodeA.start();
            nodeB.start();
            nodeC.start();

            // 1. Node B kết nối với Node C trước -> B và C đã là active peers của nhau
            nodeB.connectTo("localhost", nodeC.getActualPort());

            long deadline = System.currentTimeMillis() + 2000;
            while (System.currentTimeMillis() < deadline) {
                if (nodeB.getActivePeers().containsKey("node-C") && nodeC.getActivePeers().containsKey("node-B")) {
                    break;
                }
                Thread.sleep(20);
            }
            assertTrue(nodeB.getActivePeers().containsKey("node-C"));
            assertTrue(nodeC.getActivePeers().containsKey("node-B"));
            System.out.println("[SETUP] Node B <-> Node C connected successfully!");

            // 2. Node A chỉ biết Node B, chủ động kết nối tới Node B
            // Khi handshake xong: Node A gửi GET_PEERS tới Node B
            // Node B trả về danh sách có Node C
            // Node A nhận PEERS và tự động mở socket connectTo("localhost", portC)!
            nodeA.connectTo("localhost", nodeB.getActualPort());

            // 3. Chờ Node A tự động phát hiện và kết nối thành công với Node C
            deadline = System.currentTimeMillis() + 3000;
            while (System.currentTimeMillis() < deadline) {
                if (nodeA.getActivePeers().containsKey("node-C") && nodeC.getActivePeers().containsKey("node-A")) {
                    break;
                }
                Thread.sleep(20);
            }

            // 4. Kiểm chứng kết quả khám phá mạng
            assertTrue(nodeA.getActivePeers().containsKey("node-B"), "Node A phải kết nối với Node B");
            assertTrue(nodeA.getActivePeers().containsKey("node-C"), "Node A phải tự động khám phá và kết nối với Node C");
            assertEquals(ConnectionState.ACTIVE, nodeA.getActivePeers().get("node-C").getState());

            assertTrue(nodeC.getActivePeers().containsKey("node-A"), "Node C cũng phải chấp nhận kết nối từ Node A");
            assertEquals(ConnectionState.ACTIVE, nodeC.getActivePeers().get("node-A").getState());

            assertEquals(2, nodeA.getActivePeers().size(), "Node A có đủ 2 peers: B và C");
            assertEquals(2, nodeB.getActivePeers().size(), "Node B có đủ 2 peers: A và C");
            assertEquals(2, nodeC.getActivePeers().size(), "Node C có đủ 2 peers: A và B");

            System.out.println("[SUCCESS] Full mesh network established automatically via Peer Discovery!");
        }
    }
}