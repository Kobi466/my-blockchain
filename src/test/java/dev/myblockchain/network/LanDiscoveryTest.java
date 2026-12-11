package dev.myblockchain.network;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import dev.myblockchain.core.Blockchain;
import dev.myblockchain.core.Mempool;
import dev.myblockchain.network.lan.LanDiscovery;
import dev.myblockchain.network.peer.PeerManager;

class LanDiscoveryTest {

    @Test
    @DisplayName("parseBeacon phân tích đúng gói tin hợp lệ và từ chối gói tin lỗi/khác chuỗi/chính mình")
    void testParseBeaconValidation() {
        String localId = "node-A";
        String genesisPrefix = "00001234abcd";

        // Hợp lệ
        Optional<LanDiscovery.DiscoveredPeer> valid = LanDiscovery.parseBeacon(
                "MYBC_LAN_V1|node-B|8000|00001234abcd",
                "192.168.1.25",
                localId,
                genesisPrefix
        );
        assertTrue(valid.isPresent());
        assertEquals("node-B", valid.get().nodeId());
        assertEquals("192.168.1.25", valid.get().host());
        assertEquals(8000, valid.get().tcpPort());
        assertEquals("00001234abcd", valid.get().genesisHashPrefix());

        // Bỏ qua chính mình
        assertTrue(LanDiscovery.parseBeacon("MYBC_LAN_V1|node-A|8000|00001234abcd", "192.168.1.10", localId, genesisPrefix).isEmpty());

        // Từ chối khác genesis hash (khác difficulty/chuỗi)
        assertTrue(LanDiscovery.parseBeacon("MYBC_LAN_V1|node-B|8000|ffffffffffff", "192.168.1.25", localId, genesisPrefix).isEmpty());

        // Từ chối sai magic, sai port, sai số trường, quá dài, null
        assertTrue(LanDiscovery.parseBeacon("WRONG_MAGIC|node-B|8000|00001234abcd", "192.168.1.25", localId, genesisPrefix).isEmpty());
        assertTrue(LanDiscovery.parseBeacon("MYBC_LAN_V1|node-B|0|00001234abcd", "192.168.1.25", localId, genesisPrefix).isEmpty());
        assertTrue(LanDiscovery.parseBeacon("MYBC_LAN_V1|node-B|70000|00001234abcd", "192.168.1.25", localId, genesisPrefix).isEmpty());
        assertTrue(LanDiscovery.parseBeacon("MYBC_LAN_V1|node-B|notaport|00001234abcd", "192.168.1.25", localId, genesisPrefix).isEmpty());
        assertTrue(LanDiscovery.parseBeacon("MYBC_LAN_V1|node-B|8000", "192.168.1.25", localId, genesisPrefix).isEmpty());
        assertTrue(LanDiscovery.parseBeacon(null, "192.168.1.25", localId, genesisPrefix).isEmpty());
        assertTrue(LanDiscovery.parseBeacon("MYBC_LAN_V1|" + "a".repeat(300) + "|8000|00001234abcd", "192.168.1.25", localId, genesisPrefix).isEmpty());
    }

    @Test
    @DisplayName("isSelfAddress phân biệt đúng nhiều máy khác IP chạy cùng cổng (Same-Port)")
    void testIsSelfAddressSamePortDifferentHost() throws Exception {
        Blockchain chain = new Blockchain(1);
        try (PeerManager pm = new PeerManager("node-local", 0, chain, new Mempool())) {
            pm.setPersistencePath(null);
            pm.setPublicHost("192.168.1.10");
            pm.start();

            int port = pm.getActualPort();
            // Cùng port, cùng IP local hoặc loopback -> là chính mình
            assertTrue(pm.isSelfAddress("127.0.0.1", port));
            assertTrue(pm.isSelfAddress("localhost", port));
            assertTrue(pm.isSelfAddress("192.168.1.10", port));

            // Cùng port nhưng IP máy khác trong LAN -> KHÔNG phải chính mình
            assertFalse(pm.isSelfAddress("192.168.1.25", port));
            // Khác port trên cùng IP -> KHÔNG phải chính mình
            assertFalse(pm.isSelfAddress("192.168.1.10", port + 1));
        }
    }

    @Test
    @DisplayName("2 Node tự tìm thấy nhau qua LAN UDP Multicast và bắt tay thành công không cần Seed Node")
    void testAutoDiscoveryWithoutSeedNode() throws Exception {
        int testMulticastPort = 18888;
        Blockchain chainA = new Blockchain(1);
        Blockchain chainB = new Blockchain(1);
        Blockchain chainDifferent = new Blockchain(2); // Khác difficulty -> khác genesis hash

        try (PeerManager nodeA = new PeerManager("lan-node-A", 0, chainA, new Mempool());
             PeerManager nodeB = new PeerManager("lan-node-B", 0, chainB, new Mempool());
             PeerManager nodeOther = new PeerManager("lan-node-C", 0, chainDifferent, new Mempool())) {

            nodeA.setPersistencePath(null);
            nodeB.setPersistencePath(null);
            nodeOther.setPersistencePath(null);

            nodeA.setEnableLanDiscovery(true);
            nodeA.setLanDiscoveryPort(testMulticastPort);
            nodeA.setLanAnnounceIntervalMs(200L);

            nodeB.setEnableLanDiscovery(true);
            nodeB.setLanDiscoveryPort(testMulticastPort);
            nodeB.setLanAnnounceIntervalMs(200L);

            nodeOther.setEnableLanDiscovery(true);
            nodeOther.setLanDiscoveryPort(testMulticastPort);
            nodeOther.setLanAnnounceIntervalMs(200L);

            nodeA.start();
            nodeB.start();
            nodeOther.start();

            // Chờ tối đa 5 giây để nodeA và nodeB tự phát hiện & bắt tay qua UDP Multicast
            long deadline = System.currentTimeMillis() + 5_000L;
            while (System.currentTimeMillis() < deadline) {
                if (nodeA.getActivePeers().containsKey("lan-node-B")
                        && nodeB.getActivePeers().containsKey("lan-node-A")) {
                    break;
                }
                Thread.sleep(100);
            }

            assertTrue(nodeA.getActivePeers().containsKey("lan-node-B"),
                    "nodeA phải tự tìm thấy và kết nối tới nodeB qua LAN Discovery");
            assertTrue(nodeB.getActivePeers().containsKey("lan-node-A"),
                    "nodeB phải nhận được kết nối từ nodeA qua LAN Discovery");

            // Node khác genesis hash (difficulty=2) không được kết nối vào mạng của difficulty=1
            assertFalse(nodeA.getActivePeers().containsKey("lan-node-C"),
                    "nodeA không được kết nối tới node khác genesis hash");
            assertFalse(nodeOther.getActivePeers().containsKey("lan-node-A"),
                    "nodeOther không được kết nối tới node khác genesis hash");
        }
    }
}
