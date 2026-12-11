package dev.myblockchain.cli;

import dev.myblockchain.core.Block;
import dev.myblockchain.core.Transaction;
import dev.myblockchain.core.Wallet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class NodePersistenceTest {

    @Test
    @DisplayName("NodeStorage: Giữ nguyên nodeId cố định qua nhiều lần khởi động lại")
    void testPersistentNodeId(@TempDir Path tempDir) throws Exception {
        String firstId = NodeStorage.loadOrCreateNodeId(tempDir, "node-8000", false);
        String secondId = NodeStorage.loadOrCreateNodeId(tempDir, "node-8000", false);

        assertNotNull(firstId);
        assertTrue(firstId.startsWith("node-8000-"));
        assertEquals(firstId, secondId, "nodeId phải giữ nguyên khi khởi động lại cùng dataDir");
        assertFalse(Files.exists(tempDir.resolve("node-id.txt.tmp")), "Không được để lại file .tmp");
    }

    @Test
    @DisplayName("NodeStorage: Lưu và khôi phục Wallet giữ nguyên địa chỉ và khả năng ký giao dịch")
    void testSaveAndLoadWallet(@TempDir Path tempDir) throws Exception {
        NodeStorage storage = new NodeStorage(tempDir);
        Wallet original = new Wallet();
        storage.saveWallet(original);

        Optional<Wallet> loadedOpt = storage.loadWallet();
        assertTrue(loadedOpt.isPresent(), "Phải nạp lại được ví đã lưu");

        Wallet loaded = loadedOpt.get();
        assertEquals(original.getAddress(), loaded.getAddress());
        assertEquals(original.getPublicKeyHex(), loaded.getPublicKeyHex());

        // Thử ký giao dịch bằng ví vừa nạp lại
        Wallet receiver = new Wallet();
        Transaction tx = new Transaction(loaded.getAddress(), receiver.getAddress(), 10L, loaded.getPublicKeyHex());
        tx.sign(loaded.getPrivateKey());
        assertTrue(tx.isSignatureValid(), "Ví khôi phục từ đĩa phải ký được giao dịch hợp lệ");
        assertFalse(Files.exists(tempDir.resolve("wallet.json.tmp")), "Không được để lại file .tmp");
    }

    @Test
    @DisplayName("BlockchainNode: Tắt node và bật lại giữ nguyên ví, chuỗi khối, số dư và danh bạ peers")
    void testFullNodeRestartPersistence(@TempDir Path tempDir) throws Exception {
        Path nodeADir = tempDir.resolve("node-A");
        Path nodeBDir = tempDir.resolve("node-B");

        String nodeAId = NodeStorage.loadOrCreateNodeId(nodeADir, "node-A", false);
        String walletAddressBefore;
        String latestHashBefore;
        int chainSizeBefore;
        long balanceBefore;
        String confirmedTxId;

        Wallet externalReceiver = new Wallet();

        // Phiên 1: Khởi động Node B (peer) và Node A, kết nối, đào block, gửi giao dịch rồi tắt Node A
        try (BlockchainNode nodeB = new BlockchainNode("peer-B", 0, 1, nodeBDir)) {
            nodeB.start();

            try (BlockchainNode nodeA = new BlockchainNode(nodeAId, 0, 1, nodeADir)) {
                nodeA.start();
                nodeA.connectPeer("127.0.0.1", nodeB.getActualPort());

                // Chờ handshake hoàn tất
                long deadline = System.currentTimeMillis() + 3_000L;
                while (System.currentTimeMillis() < deadline && nodeA.getActivePeers().isEmpty()) {
                    Thread.sleep(50);
                }
                assertFalse(nodeA.getActivePeers().isEmpty(), "Node A phải kết nối được tới Node B");

                // Đào block #1 để có 50 coin, sau đó gửi 15 coin và đào block #2
                nodeA.mineBlock(10);
                Transaction tx = nodeA.sendTransaction(externalReceiver.getAddress(), 15L);
                confirmedTxId = tx.getTxId();
                Block block2 = nodeA.mineBlock(10);

                walletAddressBefore = nodeA.getActiveWallet().getAddress();
                latestHashBefore = block2.getHash();
                chainSizeBefore = nodeA.getChainSize();
                balanceBefore = nodeA.getBalance(walletAddressBefore); // 50 + 50 - 15 = 85
                assertEquals(3, chainSizeBefore);
                assertEquals(85L, balanceBefore);
            }

            // Xác nhận các file bền vững đã được ghi xuống đĩa
            assertTrue(Files.exists(nodeADir.resolve("wallet.json")));
            assertTrue(Files.exists(nodeADir.resolve("chain.json")));
            assertTrue(Files.exists(nodeADir.resolve("peers.json")));

            // Phiên 2: Khởi động lại Node A mới hoàn toàn trên cùng dataDir
            String reloadedNodeId = NodeStorage.loadOrCreateNodeId(nodeADir, "node-A", false);
            assertEquals(nodeAId, reloadedNodeId);

            try (BlockchainNode restartedA = new BlockchainNode(reloadedNodeId, 0, 1, nodeADir)) {
                assertEquals(walletAddressBefore, restartedA.getActiveWallet().getAddress(),
                        "Phải khôi phục đúng địa chỉ ví cũ");
                assertEquals(chainSizeBefore, restartedA.getChainSize(),
                        "Phải khôi phục đúng chiều cao chuỗi khối");
                assertEquals(latestHashBefore, restartedA.getBlockchain().getLatestBlock().getHash(),
                        "Phải khôi phục đúng hash block mới nhất");
                assertEquals(balanceBefore, restartedA.getBalance(walletAddressBefore),
                        "Phải giữ nguyên số dư coin sau khi bật lại");
                assertTrue(restartedA.getBlockchain().isTransactionOnChain(confirmedTxId),
                        "Phải khôi phục chỉ mục chainTxIds để chống replay");

                // Khi start(), Node A phải tự đọc peers.json và nối lại vào Node B
                restartedA.start();
                long deadline = System.currentTimeMillis() + 5_000L;
                while (System.currentTimeMillis() < deadline && !restartedA.getActivePeers().containsKey("peer-B")) {
                    Thread.sleep(100);
                }
                assertTrue(restartedA.getActivePeers().containsKey("peer-B"),
                        "Node A phải tự động kết nối lại với peer-B từ peers.json");
            }
        }
    }

    @Test
    @DisplayName("BlockchainNode: Từ chối chain.json bị giả mạo trên đĩa và khởi động an toàn từ Genesis")
    void testCorruptedOrTamperedChainRejectedOnRestart(@TempDir Path tempDir) throws Exception {
        Path nodeDir = tempDir.resolve("node-tampered");

        // Tạo chuỗi hợp lệ 2 block rồi đóng
        try (BlockchainNode node = new BlockchainNode("node-tampered", 0, 1, nodeDir)) {
            node.mineBlock(10);
            assertEquals(2, node.getChainSize());
        }

        // Giả mạo file chain.json (sửa số tiền thưởng 50 -> 999999)
        Path chainFile = nodeDir.resolve("chain.json");
        String originalJson = Files.readString(chainFile, StandardCharsets.UTF_8);
        String tamperedJson = originalJson.replace("\"amount\" : 50", "\"amount\" : 999999");
        assertNotEquals(originalJson, tamperedJson, "Phải sửa được trường amount trong chain.json");
        Files.writeString(chainFile, tamperedJson, StandardCharsets.UTF_8);

        // Khởi động lại: phải từ chối chuỗi giả mạo và quay về Genesis (size = 1)
        try (BlockchainNode restarted = new BlockchainNode("node-tampered", 0, 1, nodeDir)) {
            assertEquals(1, restarted.getChainSize(),
                    "Chuỗi giả mạo trên đĩa phải bị từ chối bởi isValidChain/replaceChain");
            assertTrue(restarted.getBlockchain().isChainValid());
        }
    }
}
