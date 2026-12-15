package dev.myblockchain.network;

import dev.myblockchain.core.Block;
import dev.myblockchain.core.Blockchain;
import dev.myblockchain.core.Mempool;
import dev.myblockchain.core.Transaction;
import dev.myblockchain.core.Wallet;
import dev.myblockchain.network.peer.PeerManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;

class PeerSyncTest {

    private Transaction createSignedTx(String receiver, long amount) {
        Wallet sender = new Wallet();
        Transaction tx = new Transaction(sender.getAddress(), receiver, amount, sender.getPublicKeyHex());
        tx.sign(sender.getPrivateKey());
        return tx;
    }

    @Test
    @DisplayName("Sync 1: Node mới gia nhập (Height 1) kết nối Node cũ (Height 4) tự động đồng bộ đầy đủ các block")
    void testLateJoiningNodeSyncsFullChain() throws IOException, InterruptedException {
        System.out.println("\n=======================================================");
        System.out.println("=== TEST 1: Late-Joining Node Syncs Full Chain ===");
        System.out.println("=======================================================");

        long sharedGenesisTime = System.currentTimeMillis();
        Blockchain chain1 = new Blockchain(2, sharedGenesisTime);
        Blockchain chain2 = new Blockchain(2, sharedGenesisTime);

        Mempool mempool1 = new Mempool();
        Mempool mempool2 = new Mempool();

        // 1. Node 1 tự đào trước 3 block -> Chiều cao đạt 4 (Genesis + 3 blocks)
        System.out.println("[MINING] Node 1 đang tự đào trước 3 blocks...");
        chain1.minePendingTransactions("miner-1", mempool1, 10);
        chain1.minePendingTransactions("miner-1", mempool1, 10);
        chain1.minePendingTransactions("miner-1", mempool1, 10);

        System.out.println("[STATE TRƯỚC SYNC]");
        System.out.println("   -> Node 1 | Height: " + chain1.getSize() + " | Latest Hash: " + chain1.getLatestBlock().getHash());
        System.out.println("   -> Node 2 | Height: " + chain2.getSize() + " | Latest Hash: " + chain2.getLatestBlock().getHash());

        assertEquals(4, chain1.getSize());
        assertEquals(1, chain2.getSize(), "Node 2 khởi động muộn chỉ có Genesis block");

        try (PeerManager node1 = new PeerManager("node-1", 0, chain1, mempool1);
             PeerManager node2 = new PeerManager("node-2", 0, chain2, mempool2)) {

            node1.start();
            node2.start();
            System.out.println("\n[NETWORK] Khởi động Node 1 (port " + node1.getActualPort() + ") & Node 2 (port " + node2.getActualPort() + ")");

            // 2. Node 2 (Height 1) chủ động kết nối sang Node 1 (Height 4)
            System.out.println("[CONNECT] Node 2 (Height 1) chủ động kết nối -> Node 1 (Height 4)...");
            node2.connectTo("localhost", node1.getActualPort());

            // 3. Chờ tối đa 2.5 giây để chu trình đồng bộ hoàn tất
            long deadline = System.currentTimeMillis() + 2500;
            while (System.currentTimeMillis() < deadline) {
                if (chain2.getSize() == chain1.getSize()) {
                    break;
                }
                Thread.sleep(20);
            }

            System.out.println("\n[STATE SAU SYNC]");
            System.out.println("   -> Node 1 | Height: " + chain1.getSize() + " | Latest Hash: " + chain1.getLatestBlock().getHash());
            System.out.println("   -> Node 2 | Height: " + chain2.getSize() + " | Latest Hash: " + chain2.getLatestBlock().getHash());
            System.out.println("   -> Chuỗi Node 2 hợp lệ (isChainValid)? " + chain2.isChainValid());

            // 4. Kiểm chứng Node 2 đã bắt kịp 100%
            assertEquals(4, chain2.getSize(), "Node 2 phải tự động đồng bộ lên 4 blocks");
            assertEquals(chain1.getLatestBlock().getHash(), chain2.getLatestBlock().getHash(),
                    "Hash block mới nhất của Node 2 phải khớp với Node 1");
            assertTrue(chain2.isChainValid(), "Chuỗi đồng bộ của Node 2 phải hợp lệ tuyệt đối");

            System.out.println("[SUCCESS] Node 2 đã đồng bộ thành công từ Height 1 lên Height 4!\n");
        }
    }

    @Test
    @DisplayName("Sync 2: Đồng bộ kèm dọn dẹp Mempool khi block mới chứa các pending transactions")
    void testSyncCleansUpMempoolTransactions() throws IOException, InterruptedException {
        System.out.println("\n=======================================================");
        System.out.println("=== TEST 2: Sync Cleans Up Mempool Transactions ===");
        System.out.println("=======================================================");

        long sharedGenesisTime = System.currentTimeMillis();
        Blockchain chain1 = new Blockchain(2, sharedGenesisTime);
        Blockchain chain2 = new Blockchain(2, sharedGenesisTime);

        Mempool mempool1 = new Mempool();
        Mempool mempool2 = new Mempool();

        Wallet sender = new Wallet();
        // Cả 2 chain cùng có 1 block ban đầu cấp vốn 50 coin cho sender
        Block fundBlock = chain1.minePendingTransactions(sender.getAddress(), mempool1, 10);
        chain2.addMinedBlock(fundBlock);

        // Node 2 có sẵn 1 transaction trong mempool chờ xử lý
        Transaction pendingTx = new Transaction(sender.getAddress(), "Bob", 15L, sender.getPublicKeyHex());
        pendingTx.sign(sender.getPrivateKey());
        System.out.println("[TX] Tạo giao dịch chờ | TxID: " + pendingTx.getTxId() + " | Receiver: Bob | Amount: 15");

        mempool2.addTransaction(pendingTx);
        assertEquals(1, mempool2.size());

        // Node 1 đóng gói đúng transaction đó vào block và đào
        mempool1.addTransaction(pendingTx);
        System.out.println("[MINING] Node 1 đưa Tx vào Mempool 1 và tiến hành đào Block...");
        chain1.minePendingTransactions("miner-1", mempool1, 10);
        assertEquals(3, chain1.getSize());

        System.out.println("\n[STATE TRƯỚC SYNC]");
        System.out.println("   -> Node 1 | Height: " + chain1.getSize() + " | Mempool size: " + mempool1.size() + " | Latest Hash: " + chain1.getLatestBlock().getHash());
        System.out.println("   -> Node 2 | Height: " + chain2.getSize() + " | Mempool size: " + mempool2.size() + " (đang giữ pendingTx)");

        try (PeerManager node1 = new PeerManager("node-1", 0, chain1, mempool1);
             PeerManager node2 = new PeerManager("node-2", 0, chain2, mempool2)) {

            node1.start();
            node2.start();
            System.out.println("\n[NETWORK] Khởi động Node 1 (port " + node1.getActualPort() + ") & Node 2 (port " + node2.getActualPort() + ")");

            // Node 1 kết nối sang Node 2 (Node 2 nhận HANDSHAKE với Height 3 > Height 2)
            System.out.println("[CONNECT] Node 1 (Height 3) chủ động kết nối -> Node 2 (Height 2)...");
            node1.connectTo("localhost", node2.getActualPort());

            long deadline = System.currentTimeMillis() + 2500;
            while (System.currentTimeMillis() < deadline) {
                if (chain2.getSize() == 3) {
                    break;
                }
                Thread.sleep(20);
            }

            System.out.println("\n[STATE SAU SYNC]");
            System.out.println("   -> Node 1 | Height: " + chain1.getSize() + " | Mempool size: " + mempool1.size() + " | Latest Hash: " + chain1.getLatestBlock().getHash());
            System.out.println("   -> Node 2 | Height: " + chain2.getSize() + " | Mempool size: " + mempool2.size() + " | Latest Hash: " + chain2.getLatestBlock().getHash());
            System.out.println("   -> Mempool 2 còn chứa pendingTx không? " + mempool2.contains(pendingTx.getTxId()));

            assertEquals(3, chain2.getSize());
            assertEquals(chain1.getLatestBlock().getHash(), chain2.getLatestBlock().getHash());
            assertEquals(0, mempool2.size(), "Mempool của Node 2 phải tự động xóa transaction đã lên chuỗi");

            System.out.println("[SUCCESS] Đã đồng bộ chuỗi và tự động dọn dẹp Mempool của Node 2!\n");
        }
    }

    @Test
    @DisplayName("Sync 3: Fork Reorg tự động chuyển nhánh yếu sang nhánh mạnh hơn và hoàn trả giao dịch nhánh phụ vào Mempool")
    void testForkReorgSyncsHeavierChainAndRestoresOrphanedTx() throws IOException, InterruptedException {
        long sharedGenesisTime = System.currentTimeMillis();
        Blockchain chainStrong = new Blockchain(2, sharedGenesisTime);
        Blockchain chainWeak = new Blockchain(2, sharedGenesisTime);

        Mempool mempoolStrong = new Mempool();
        Mempool mempoolWeak = new Mempool();

        Wallet sender = new Wallet();
        // Block #1 chung nhau: cấp 50 coin cho sender
        Block sharedBlock1 = chainStrong.minePendingTransactions(sender.getAddress(), mempoolStrong, 10);
        assertTrue(chainWeak.addMinedBlock(sharedBlock1));

        // Nhánh yếu (Node 2) đào Block #2 riêng chứa orphanedTx (chuyển 15 coin cho Bob)
        Transaction orphanedTx = new Transaction(sender.getAddress(), "Bob", 15L, sender.getPublicKeyHex());
        orphanedTx.sign(sender.getPrivateKey());
        assertTrue(mempoolWeak.addTransaction(orphanedTx));
        chainWeak.minePendingTransactions("miner-weak", mempoolWeak, 10);
        assertEquals(3, chainWeak.getSize());
        assertEquals(0, mempoolWeak.size());

        // Nhánh mạnh (Node 1) đào thêm 2 block (#2 và #3) -> height 4 > height 3 (Chainwork cao hơn)
        chainStrong.minePendingTransactions("miner-strong", mempoolStrong, 10);
        chainStrong.minePendingTransactions("miner-strong", mempoolStrong, 10);
        assertEquals(4, chainStrong.getSize());

        try (PeerManager nodeStrong = new PeerManager("node-strong", 0, chainStrong, mempoolStrong);
             PeerManager nodeWeak = new PeerManager("node-weak", 0, chainWeak, mempoolWeak)) {

            nodeStrong.start();
            nodeWeak.start();

            nodeWeak.connectTo("localhost", nodeStrong.getActualPort());

            long deadline = System.currentTimeMillis() + 3000;
            while (System.currentTimeMillis() < deadline) {
                if (chainWeak.getSize() == 4
                        && chainStrong.getLatestBlock().getHash().equals(chainWeak.getLatestBlock().getHash())) {
                    break;
                }
                Thread.sleep(20);
            }

            assertEquals(4, chainWeak.getSize(), "Node nhánh yếu phải Reorg lên height 4 của nhánh mạnh");
            assertEquals(chainStrong.getLatestBlock().getHash(), chainWeak.getLatestBlock().getHash(),
                    "Hash đỉnh chuỗi của Node nhánh yếu phải khớp với nhánh mạnh");
            assertTrue(mempoolWeak.contains(orphanedTx.getTxId()),
                    "Giao dịch bị bỏ từ nhánh phụ phải được hoàn trả lại vào Mempool để chờ đào lại");
        }
    }
}