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

class PeerGossipTest {

    private Transaction createSignedTx(String receiver, long amount) {
        Wallet sender = new Wallet();
        Transaction tx = new Transaction(sender.getAddress(), receiver, amount, sender.getPublicKeyHex());
        tx.sign(sender.getPrivateKey());
        return tx;
    }

    @Test
    @DisplayName("Gossip: Lan truyền Transaction và Block qua mạng 3 Node (Node1 <-> Node2 <-> Node3)")
    void testGossipTransactionAndBlockAcrossThreeNodes() throws IOException, InterruptedException {
        System.out.println("\n=======================================================");
        System.out.println("=== BẮT ĐẦU TEST: 3-Node Gossip Protocol ===");
        System.out.println("=======================================================");
        long sharedGenesisTime = System.currentTimeMillis();
        Blockchain chain1 = new Blockchain(2, sharedGenesisTime);
        Blockchain chain2 = new Blockchain(2, sharedGenesisTime);
        Blockchain chain3 = new Blockchain(2, sharedGenesisTime);


        Mempool mempool1 = new Mempool();
        Mempool mempool2 = new Mempool();
        Mempool mempool3 = new Mempool();

        Wallet sender = new Wallet();
        // Cả 3 chain cùng thống nhất 1 block ban đầu để cấp vốn 50 coin cho sender
        Block initialBlock = chain1.minePendingTransactions(sender.getAddress(), mempool1, 10);
        chain2.addMinedBlock(initialBlock);
        chain3.addMinedBlock(initialBlock);

        try (PeerManager node1 = new PeerManager("node-1", 0, chain1, mempool1);
             PeerManager node2 = new PeerManager("node-2", 0, chain2, mempool2);
             PeerManager node3 = new PeerManager("node-3", 0, chain3, mempool3)) {

            node1.start();
            node2.start();
            node3.start();
            System.out.println("[INIT] Đã khởi động 3 nodes:");
            System.out.println("   -> Node 1 port: " + node1.getActualPort());
            System.out.println("   -> Node 2 port: " + node2.getActualPort());
            System.out.println("   -> Node 3 port: " + node3.getActualPort());

            // Thiết lập topo tuyến tính: Node 1 <-> Node 2 <-> Node 3
            System.out.println("\n[TOPOLOGY] Đang thiết lập kết nối: Node 1 <-> Node 2 <-> Node 3...");
            node1.connectTo("localhost", node2.getActualPort());
            node2.connectTo("localhost", node3.getActualPort());

            // Đợi bắt tay hoàn tất giữa các node
            long deadline = System.currentTimeMillis() + 5000;
            while (System.currentTimeMillis() < deadline) {
                if (node1.getActivePeers().containsKey("node-2") &&
                    node2.getActivePeers().containsKey("node-1") &&
                    node2.getActivePeers().containsKey("node-3") &&
                    node3.getActivePeers().containsKey("node-2")) {
                    break;
                }
                Thread.sleep(20);
            }

            assertEquals(1, node1.getActivePeers().size());
            assertEquals(2, node2.getActivePeers().size());
            assertEquals(1, node3.getActivePeers().size());
            System.out.println("[TOPOLOGY] Kết nối thành công!");
            System.out.println("   -> Peers của Node 1: " + node1.getActivePeers().keySet());
            System.out.println("   -> Peers của Node 2: " + node2.getActivePeers().keySet());
            System.out.println("   -> Peers của Node 3: " + node3.getActivePeers().keySet());

            // -------------------------------------------------------------
            // PHẦN 1: GOSSIP TRANSACTION (Node 1 -> Node 2 -> Node 3)
            // -------------------------------------------------------------
            System.out.println("\n--- PHẦN 1: GOSSIP TRANSACTION (Node 1 -> Node 2 -> Node 3) ---");
            Transaction tx = new Transaction(sender.getAddress(), "Bob", 25L, sender.getPublicKeyHex());
            tx.sign(sender.getPrivateKey());
            System.out.println("[TX] Đã tạo giao dịch mới:");
            System.out.println("   -> TxID    : " + tx.getTxId());
            System.out.println("   -> Người nhận: Bob | Số lượng: 25");

            // Node 1 đưa tx vào mempool của mình và phát sóng
            assertTrue(mempool1.addTransaction(tx));
            System.out.println("[NODE-1] Đã thêm tx vào Mempool 1 và đang broadcast...");
            node1.broadcastTransaction(tx);

            // Chờ tx lan truyền tới Node 3 (bắc cầu qua Node 2)
            deadline = System.currentTimeMillis() + 2000;
            while (System.currentTimeMillis() < deadline) {
                if (mempool3.contains(tx.getTxId())) {
                    break;
                }
                Thread.sleep(20);
            }

            System.out.println("[GOSSIP CHECK] Trạng thái Mempool sau khi lan truyền:");
            System.out.println("   -> Mempool 1 chứa tx? " + mempool1.contains(tx.getTxId()) + " (size: " + mempool1.size() + ")");
            System.out.println("   -> Mempool 2 chứa tx? " + mempool2.contains(tx.getTxId()) + " (size: " + mempool2.size() + ")");
            System.out.println("   -> Mempool 3 chứa tx? " + mempool3.contains(tx.getTxId()) + " (size: " + mempool3.size() + ")");

            assertTrue(mempool2.contains(tx.getTxId()), "Node 2 phải nhận được tx qua Gossip");
            assertTrue(mempool3.contains(tx.getTxId()), "Node 3 phải nhận được tx được relay qua Node 2");
            System.out.println("[SUCCESS] Giao dịch đã lan truyền thành công qua cả 3 nodes!");

            // -------------------------------------------------------------
            // PHẦN 2: GOSSIP BLOCK (Node 3 đào khối -> phát sóng về Node 2 & 1)
            // -------------------------------------------------------------
            System.out.println("\n--- PHẦN 2: GOSSIP BLOCK (Node 3 -> Node 2 -> Node 1) ---");
            System.out.println("[NODE-3] Đang tiến hành đào (mine) block mới từ Mempool 3...");
            Block minedBlock = chain3.minePendingTransactions("miner-3", mempool3, 10);
            assertNotNull(minedBlock);
            assertEquals(3, chain3.getSize());
            assertEquals(0, mempool3.size(), "Mempool Node 3 phải rỗng sau khi đào");

            System.out.println("[MINED] Node 3 đã đào thành công Block mới:");
            System.out.println("   -> Block Hash   : " + minedBlock.getHash());
            System.out.println("   -> Chain 3 size : " + chain3.getSize());
            System.out.println("   -> Mempool 3 size sau khi đào: " + mempool3.size());

            // Node 3 phát sóng Block vừa đào
            System.out.println("[NODE-3] Đang broadcast Block vừa đào tới mạng...");
            node3.broadcastBlock(minedBlock);

            // Chờ Block lan truyền tới cả Node 1 và Node 2
            deadline = System.currentTimeMillis() + 3000;
            while (System.currentTimeMillis() < deadline) {
                if (chain1.getSize() == 3 && chain2.getSize() == 3) {
                    break;
                }
                Thread.sleep(20);
            }

            System.out.println("\n[SYNC CHECK] Trạng thái Blockchain và Mempool của toàn mạng:");
            System.out.println("   -> Node 1 | Chain size: " + chain1.getSize() + " | Latest Hash: " + chain1.getLatestBlock().getHash() + " | Mempool size: " + mempool1.size());
            System.out.println("   -> Node 2 | Chain size: " + chain2.getSize() + " | Latest Hash: " + chain2.getLatestBlock().getHash() + " | Mempool size: " + mempool2.size());
            System.out.println("   -> Node 3 | Chain size: " + chain3.getSize() + " | Latest Hash: " + chain3.getLatestBlock().getHash() + " | Mempool size: " + mempool3.size());

            // Kiểm chứng Blockchain ở cả 3 node đồng nhất tuyệt đối
            assertEquals(3, chain2.getSize(), "Node 2 phải cập nhật lên 3 blocks");
            assertEquals(3, chain1.getSize(), "Node 1 phải cập nhật lên 3 blocks");
            assertEquals(minedBlock.getHash(), chain1.getLatestBlock().getHash(), "Hash block mới nhất ở Node 1 phải khớp với Node 3");
            assertEquals(minedBlock.getHash(), chain2.getLatestBlock().getHash(), "Hash block mới nhất ở Node 2 phải khớp với Node 3");

            // Kiểm chứng Mempool ở Node 1 và Node 2 đã tự động xóa giao dịch đã lên chuỗi
            assertEquals(0, mempool1.size(), "Mempool Node 1 phải tự dọn dẹp tx đã nằm trong block mới");
            assertEquals(0, mempool2.size(), "Mempool Node 2 phải tự dọn dẹp tx đã nằm trong block mới");

            System.out.println("\n=======================================================");
            System.out.println("=== HOÀN TẤT: Toàn bộ 3 Node đã đồng bộ Block & Mempool ===");
            System.out.println("=======================================================\n");
        }
    }

    @Test
    @DisplayName("P2P Solvency Filter: Khi nhận giao dịch qua gossip, drop ngay lập tức nếu người gửi không đủ tiền")
    void testP2PSolvencyFilterDropsInsolventTransaction() throws Exception {
        System.out.println("\n=== TEST: P2P Solvency Filter Drops Insolvent Tx ===");
        long sharedGenesisTime = System.currentTimeMillis();
        Blockchain chain1 = new Blockchain(2, sharedGenesisTime);
        Blockchain chain2 = new Blockchain(2, sharedGenesisTime);
        Blockchain chain3 = new Blockchain(2, sharedGenesisTime);

        Mempool mempool1 = new Mempool();
        Mempool mempool2 = new Mempool();
        Mempool mempool3 = new Mempool();

        try (PeerManager node1 = new PeerManager("node-1", 0, chain1, mempool1);
             PeerManager node2 = new PeerManager("node-2", 0, chain2, mempool2);
             PeerManager node3 = new PeerManager("node-3", 0, chain3, mempool3)) {

            node1.start();
            node2.start();
            node3.start();

            // Topology: node1 <-> node2 <-> node3
            node1.connectTo("localhost", node2.getActualPort());
            node2.connectTo("localhost", node3.getActualPort());

            long deadline = System.currentTimeMillis() + 2000;
            while (System.currentTimeMillis() < deadline) {
                if (node1.getActivePeers().containsKey("node-2") &&
                    node2.getActivePeers().containsKey("node-1") &&
                    node2.getActivePeers().containsKey("node-3") &&
                    node3.getActivePeers().containsKey("node-2")) {
                    break;
                }
                Thread.sleep(20);
            }

            // Kịch bản 1: Kẻ tấn công có 0 coin trên chuỗi gửi giao dịch 10 coin
            Wallet zeroBalanceWallet = new Wallet();
            Transaction spamTx = new Transaction(zeroBalanceWallet.getAddress(), "Victim", 10L, zeroBalanceWallet.getPublicKeyHex());
            spamTx.sign(zeroBalanceWallet.getPrivateKey());

            // Node 1 broadcast trực tiếp thông điệp TRANSACTION qua peer
            node1.broadcastTransaction(spamTx);

            Thread.sleep(200);

            // Node 2 và Node 3 phải drop ngay lập tức, không lưu vào mempool, không broadcast rác
            assertFalse(mempool2.contains(spamTx.getTxId()), "Node 2 phải drop giao dịch của ví 0 coin");
            assertFalse(mempool3.contains(spamTx.getTxId()), "Node 3 không nhận được giao dịch rác");
            assertEquals(0, mempool2.size());
            assertEquals(0, mempool3.size());

            // Kịch bản 2: Ví có 50 coin trên chuỗi nhưng đã có 40 coin chờ xuất (Available = 10 coin)
            Wallet fundedWallet = new Wallet();
            Block fundBlock = chain1.minePendingTransactions(fundedWallet.getAddress(), mempool1, 10);
            chain2.addMinedBlock(fundBlock);
            chain3.addMinedBlock(fundBlock);

            // Giả lập Node 2 và Node 3 đã có sẵn 1 pending tx 40 coin trong mempool
            Transaction pending40 = new Transaction(fundedWallet.getAddress(), "Bob", 40L, fundedWallet.getPublicKeyHex());
            pending40.sign(fundedWallet.getPrivateKey());
            mempool2.addTransaction(pending40);
            mempool3.addTransaction(pending40);
            assertEquals(1, mempool2.size());
            assertEquals(40L, mempool2.getPendingOutgoing(fundedWallet.getAddress()));
            assertEquals(40L, mempool3.getPendingOutgoing(fundedWallet.getAddress()));

            // Node 1 gửi thêm 1 giao dịch 20 coin (20 > available 10)
            Transaction overspendingTx = new Transaction(fundedWallet.getAddress(), "Charlie", 20L, fundedWallet.getPublicKeyHex());
            overspendingTx.sign(fundedWallet.getPrivateKey());
            node1.broadcastTransaction(overspendingTx);

            Thread.sleep(200);

            // Cả Node 2 và Node 3 phải drop overspendingTx do không đủ số dư khả dụng (50 - 40 = 10 < 20)
            assertFalse(mempool2.contains(overspendingTx.getTxId()), "Node 2 phải từ chối overspending transaction");
            assertFalse(mempool3.contains(overspendingTx.getTxId()), "Node 3 phải từ chối overspending transaction");
            assertEquals(1, mempool2.size(), "Mempool Node 2 chỉ giữ pendingTx 40 ban đầu");
            assertEquals(1, mempool3.size(), "Mempool Node 3 chỉ giữ pendingTx 40 ban đầu");
        }
    }
}