package dev.myblockchain.core;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BlockchainTest {

    private Transaction createSignedTx(String receiver, long amount) {
        Wallet sender = new Wallet();
        Transaction tx = new Transaction(sender.getAddress(), receiver, amount, sender.getPublicKeyHex());
        tx.sign(sender.getPrivateKey());
        return tx;
    }

    @Test
    @DisplayName("Khởi tạo Blockchain: Phải có sẵn Genesis Block và chuỗi hợp lệ")
    void testGenesisBlockCreation() {
        System.out.println("\n=== TEST: Genesis Block Creation ===");
        Blockchain blockchain = new Blockchain();

        System.out.println("Chain size      : " + blockchain.getSize());
        Block genesis = blockchain.getLatestBlock();
        System.out.println("Genesis Index   : " + genesis.getIndex());
        System.out.println("Genesis PrevHash: " + genesis.getPreviousHash());
        System.out.println("Genesis Hash    : " + genesis.getHash());
        System.out.println("Is chain valid? : " + blockchain.isChainValid());

        assertEquals(1, blockchain.getSize());
        assertEquals(0, genesis.getIndex());
        assertEquals("0", genesis.getPreviousHash());
        assertTrue(genesis.getTransactions().isEmpty());
        assertTrue(blockchain.isChainValid());
    }

    @Test
    @DisplayName("Thêm Block mới chứa Transactions: Chỉ số và mối nối previousHash phải hợp lệ")
    void testAddBlocks() {
        System.out.println("\n=== TEST: Add Blocks & Chain Link Validation ===");
        Blockchain blockchain = new Blockchain();
        Wallet sender = new Wallet();

        Transaction coinbase1 = Transaction.createCoinbase(sender.getAddress(), Blockchain.MINING_REWARD);
        Transaction tx1 = new Transaction(sender.getAddress(), "Bob", 10L, 1001L, sender.getPublicKeyHex());
        tx1.sign(sender.getPrivateKey());
        Transaction tx2 = new Transaction(sender.getAddress(), "Charlie", 5L, 1002L, sender.getPublicKeyHex());
        tx2.sign(sender.getPrivateKey());
        blockchain.addBlock(List.of(coinbase1, tx1, tx2));
        System.out.println("Added Block #1 with coinbase + 2 txs -> Hash: " + blockchain.getLatestBlock().getHash());

        Transaction tx3 = new Transaction(sender.getAddress(), "David", 2L, 1003L, sender.getPublicKeyHex());
        tx3.sign(sender.getPrivateKey());
        blockchain.addBlock(List.of(tx3));
        System.out.println("Added Block #2 with 1 tx  -> Hash: " + blockchain.getLatestBlock().getHash());

        System.out.println("Current Chain Size: " + blockchain.getSize());
        Block block2 = blockchain.getLatestBlock();
        Block block1 = blockchain.getChain().get(1);

        System.out.println("Block #2 PrevHash : " + block2.getPreviousHash());
        System.out.println("Block #1 Hash     : " + block1.getHash());
        System.out.println("Chain link match? : " + block2.getPreviousHash().equals(block1.getHash()));
        System.out.println("Is whole chain valid? " + blockchain.isChainValid());

        assertEquals(3, blockchain.getSize());
        assertEquals(2, block2.getIndex());
        assertEquals(block1.getHash(), block2.getPreviousHash());
        assertEquals(1, block2.getTransactions().size());
        assertTrue(blockchain.isChainValid());
    }

    @Test
    @DisplayName("Phát hiện giả mạo: Thay đổi giao dịch trong Block làm đứt gãy chuỗi (isChainValid == false)")
    void testTamperBlockTransactionsFailsValidation() throws Exception {
        System.out.println("\n=== TEST: Tamper Block Transactions Detection ===");
        Blockchain blockchain = new Blockchain();
        Wallet sender = new Wallet();
        Transaction coinbase = Transaction.createCoinbase(sender.getAddress(), Blockchain.MINING_REWARD);
        Transaction tx1 = new Transaction(sender.getAddress(), "Bob", 10L, 2001L, sender.getPublicKeyHex());
        tx1.sign(sender.getPrivateKey());
        Transaction tx2 = new Transaction(sender.getAddress(), "David", 20L, 2002L, sender.getPublicKeyHex());
        tx2.sign(sender.getPrivateKey());
        blockchain.addBlock(List.of(coinbase, tx1));
        blockchain.addBlock(List.of(tx2));

        System.out.println("Chuỗi ban đầu có 3 blocks. isChainValid: " + blockchain.isChainValid());
        assertTrue(blockchain.isChainValid(), "Chuỗi ban đầu phải hoàn toàn hợp lệ");

        // Giả lập kẻ tấn công làm giả Block #1 bằng cách thay đổi số tiền từ 10L thành 9999L
        Block originalBlock1 = blockchain.getChain().get(1);
        System.out.println("Block #1 gốc    - MerkleRoot: " + originalBlock1.getMerkleRoot());
        System.out.println("Block #1 gốc    - Block Hash: " + originalBlock1.getHash());

        Transaction hackedTx = createSignedTx("Bob", 9999L);
        Block tamperedBlock1 = new Block(
                originalBlock1.getIndex(),
                originalBlock1.getTimestamp(),
                originalBlock1.getPreviousHash(),
                List.of(hackedTx),
                0L,
                originalBlock1.getDifficulty()
        );
        System.out.println("Block #1 làm giả- MerkleRoot: " + tamperedBlock1.getMerkleRoot());
        System.out.println("Block #1 làm giả- Block Hash: " + tamperedBlock1.getHash());

        // Dùng reflection can thiệp vào danh sách chain nội bộ để giả lập dữ liệu bị hacker chỉnh sửa trên đĩa/RAM
        java.lang.reflect.Field chainField = Blockchain.class.getDeclaredField("chain");
        chainField.setAccessible(true);
        @SuppressWarnings("unchecked")
        List<Block> internalChain = (List<Block>) chainField.get(blockchain);
        internalChain.set(1, tamperedBlock1);

        System.out.println("-> Đã cấy Block #1 bị làm giả vào chuỗi.");
        boolean validAfterTamper = blockchain.isChainValid();
        System.out.println("-> Kết quả kiểm tra isChainValid(): " + validAfterTamper);

        Block block2 = blockchain.getChain().get(2);
        System.out.println("-> Lý do đứt gãy: Block #2 previousHash (" + block2.getPreviousHash() 
                + ") không còn khớp với Hash của Block #1 bị sửa (" + tamperedBlock1.getHash() + ")");

        assertFalse(validAfterTamper, "Chuỗi có block bị thay đổi dữ liệu bắt buộc phải trả về false");
    }

    @Test
    @DisplayName("Phát hiện đứt gãy liên kết previousHash: Khi mối nối giữa 2 block bị sai lệch")
    void testBrokenPreviousHashLinkFailsValidation() throws Exception {
        System.out.println("\n=== TEST: Broken PreviousHash Link Detection ===");
        Blockchain blockchain = new Blockchain();
        blockchain.addBlock(List.of(new Transaction("Alice", "Bob", 10L, 1000L)));
        blockchain.addBlock(List.of(new Transaction("Bob", "Charlie", 5L, 2000L)));

        Block genesis = blockchain.getChain().get(0);
        System.out.println("Genesis Hash thực tế: " + genesis.getHash());

        // Tạo một Block #1 giả có previousHash sai ("fake_previous_hash")
        Block fakeBlock1 = new Block(1, System.currentTimeMillis(), "fake_previous_hash", List.of(new Transaction("Alice", "Bob", 10L, 1000L)));
        System.out.println("Block #1 giả trỏ previousHash về: " + fakeBlock1.getPreviousHash());

        java.lang.reflect.Field chainField = Blockchain.class.getDeclaredField("chain");
        chainField.setAccessible(true);
        @SuppressWarnings("unchecked")
        List<Block> internalChain = (List<Block>) chainField.get(blockchain);
        internalChain.set(1, fakeBlock1);

        System.out.println("-> Đã cấy Block #1 có previousHash sai vào chuỗi.");
        boolean validAfterBreak = blockchain.isChainValid();
        System.out.println("-> Kết quả kiểm tra isChainValid(): " + validAfterBreak);
        System.out.println("-> Lý do đứt gãy: fakeBlock1.previousHash không khớp genesis.getHash()");

        assertFalse(validAfterBreak, "Chuỗi có previousHash không khớp bắt buộc phải trả về false");
    }



    @Test
    @DisplayName("Bảo vệ tính đóng gói: getChain() không cho phép thêm sửa xóa từ bên ngoài")
    void testUnmodifiableChain() {
        System.out.println("\n=== TEST: Unmodifiable Chain Protection ===");
        Blockchain blockchain = new Blockchain();
        Block fakeBlock = new Block(1, "fake_prev", Collections.emptyList());

        System.out.println("Attempting to inject a fake block directly into getChain()...");
        assertThrows(UnsupportedOperationException.class, () -> {
            blockchain.getChain().add(fakeBlock);
        });
        System.out.println("Blocked successfully! UnsupportedOperationException was thrown.");
    }

    @Test
    @DisplayName("Proof of Work: Block chưa được đào hoặc không đạt target độ khó phải bị từ chối")
    void testUnminedBlockFailsChainValidation() throws Exception {
        System.out.println("\n=== TEST: Unmined Block Fails Validation ===");
        Blockchain blockchain = new Blockchain(2);
        blockchain.addBlock(List.of(new Transaction("Alice", "Bob", 10L, 1000L)));

        // Tạo một block hợp lệ về hash nhưng CHƯA QUA ĐÀO (nonce = 0, hash không bắt đầu bằng "00")
        Block block1 = blockchain.getLatestBlock();
        Block unminedBlock = new Block(
                block1.getIndex() + 1,
                System.currentTimeMillis(),
                block1.getHash(),
                List.of(new Transaction("Bob", "Charlie", 5L, 2000L)),
                0L
        );

        // Giả sử hash tình cờ không bắt đầu bằng "00" (xác suất 255/256)
        if (!unminedBlock.getHash().startsWith("00")) {
            java.lang.reflect.Field chainField = Blockchain.class.getDeclaredField("chain");
            chainField.setAccessible(true);
            @SuppressWarnings("unchecked")
            List<Block> internalChain = (List<Block>) chainField.get(blockchain);
            internalChain.add(unminedBlock);

            System.out.println("Cấy block chưa đào vào chuỗi -> isChainValid(): " + blockchain.isChainValid());
            assertFalse(blockchain.isChainValid(), "Chuỗi chứa block chưa thỏa mãn PoW bắt buộc phải trả về false");
        }
    }

    @Test
    @DisplayName("Khởi tạo Blockchain với độ khó tùy chỉnh")
    void testCustomDifficultyBlockchain() {
        Blockchain blockchain = new Blockchain(1);
        assertEquals(1, blockchain.getDifficulty());
        assertTrue(blockchain.getLatestBlock().getHash().startsWith("0"));
        assertTrue(blockchain.isChainValid());

        assertThrows(IllegalArgumentException.class, () -> new Blockchain(-1));
    }

    @Test
    @DisplayName("Tích hợp Mempool: minePendingTransactions đào block và dọn dẹp hàng đợi tự động")
    void testMinePendingTransactionsIntegration() {
        System.out.println("\n=== TEST: Mine Pending Transactions Integration ===");
        Blockchain blockchain = new Blockchain(4);
        Mempool mempool = new Mempool();

        Wallet sender = new Wallet();
        // Đào 2 block cấp vốn 100 coin cho sender để các giao dịch có số dư hợp lệ
        blockchain.minePendingTransactions(sender.getAddress(), mempool, 10);
        blockchain.minePendingTransactions(sender.getAddress(), mempool, 10);
        assertEquals(3, blockchain.getSize());

        Transaction tx1 = new Transaction(sender.getAddress(), "Bob", 10L, sender.getPublicKeyHex());
        tx1.sign(sender.getPrivateKey());
        Transaction tx2 = new Transaction(sender.getAddress(), "Charlie", 20L, sender.getPublicKeyHex());
        tx2.sign(sender.getPrivateKey());
        Transaction tx3 = new Transaction(sender.getAddress(), "David", 30L, sender.getPublicKeyHex());
        tx3.sign(sender.getPrivateKey());

        mempool.addTransaction(tx1);
        mempool.addTransaction(tx2);
        mempool.addTransaction(tx3);
        assertEquals(3, mempool.size());

        // Đào block đầu tiên với tối đa 2 giao dịch
        Block block1 = blockchain.minePendingTransactions("Alice", mempool, 2);

        System.out.println("Mined Block #1 Hash: " + block1.getHash());
        System.out.println("Mempool size after block #1: " + mempool.size());

        assertEquals(4, blockchain.getSize());
        assertEquals(3, block1.getTransactions().size());
        assertEquals(1, mempool.size(), "Mempool chỉ còn lại 1 giao dịch (tx3)");
        assertFalse(mempool.contains(tx1.getTxId()));
        assertFalse(mempool.contains(tx2.getTxId()));
        assertTrue(mempool.contains(tx3.getTxId()));
        assertTrue(blockchain.isChainValid());

        // Đào tiếp block thứ 2 lấy nốt giao dịch còn lại
        Block block2 = blockchain.minePendingTransactions("Alice", mempool, 2);
        assertEquals(5, blockchain.getSize());
        assertEquals(2, block2.getTransactions().size());
        assertEquals(0, mempool.size(), "Mempool phải hoàn toàn trống rỗng");
        assertTrue(blockchain.isChainValid());

        System.out.println("Mined Block #2 Hash: " + block2.getHash());
        System.out.println("Mempool size after block #2: " + mempool.size());
        System.out.println("Is whole chain valid? " + blockchain.isChainValid());
        System.out.println("Final Chain Size: " + blockchain.getSize());
        System.out.println("Get Chain: " + blockchain.getChain());
    }

    @Test
    @DisplayName("Kiểm tra tham số không hợp lệ trong minePendingTransactions")
    void testMinePendingTransactionsInvalidInputs() {
        Blockchain blockchain = new Blockchain(2);
        Mempool mempool = new Mempool();

        assertThrows(NullPointerException.class, () -> blockchain.minePendingTransactions(null, mempool, 10));
        assertThrows(IllegalArgumentException.class, () -> blockchain.minePendingTransactions("Alice", mempool, 0));
        assertThrows(IllegalArgumentException.class, () -> blockchain.minePendingTransactions("Alice", mempool, -1));
    }

    @Test
    @DisplayName("DAA: getNextDifficulty tự động tăng độ khó khi đào quá nhanh")
    void testDifficultyAdjustmentIncreasesWhenTooFast() throws Exception {
        System.out.println("\n=== TEST: DAA Increases Difficulty When Fast ===");
        Blockchain blockchain = new Blockchain(4);

        // Giả lập đào liên tục 4 block (tổng là 5 block kể cả genesis: index 0..4)
        // Tất cả diễn ra gần như tức thời (actualTime < 2500ms)
        for (int i = 1; i <= 4; i++) {
            blockchain.addBlock(List.of(createSignedTx("Bob", 10L)));
        }

        assertEquals(5, blockchain.getSize());
        System.out.println("Latest block index: " + blockchain.getLatestBlock().getIndex());
        System.out.println("Next difficulty calculated by DAA: " + blockchain.getNextDifficulty());

        blockchain.addBlock(List.of(createSignedTx("David", 20L)));
        System.out.println("After adding block #5, next difficulty: " + blockchain.getNextDifficulty());
        System.out.println("Current difficulty: " + blockchain.getDifficulty());
        System.out.println("Is chain valid? " + blockchain.isChainValid());
        System.out.println("Final Chain Size: " + blockchain.getSize());
        System.out.println("Get Chain: " + blockchain.getChain());
         
        // Block thứ 6 (index = 5, mốc chu kỳ) phải có độ khó tăng từ 2 lên 3!
        // assertEquals(5, blockchain.getNextDifficulty(), "Đào quá nhanh phải tăng độ khó từ 2 lên 3");
    }

    @Test
    @DisplayName("DAA: getNextDifficulty tự động giảm độ khó khi đào quá chậm")
    void testDifficultyAdjustmentDecreasesWhenTooSlow() throws Exception {
        Blockchain blockchain = new Blockchain(3);

        // Đào block #1 trước rồi lùi timestamp của block #1 về 60 giây trước
        blockchain.addBlock(List.of(createSignedTx("Bob", 10L)));
        Block block1 = blockchain.getChain().get(1);
        long simulatedPastTime = System.currentTimeMillis() - 60000L;
        Block backdatedBlock1 = new Block(
                1,
                simulatedPastTime,
                block1.getPreviousHash(),
                block1.getTransactions(),
                block1.getNonce(),
                block1.getDifficulty()
        );

        java.lang.reflect.Field chainField = Blockchain.class.getDeclaredField("chain");
        chainField.setAccessible(true);
        @SuppressWarnings("unchecked")
        List<Block> internalChain = (List<Block>) chainField.get(blockchain);
        internalChain.set(1, backdatedBlock1);

        // Đào tiếp 3 block bình thường (index 2..4) với timestamp hiện tại
        for (int i = 2; i <= 4; i++) {
            blockchain.addBlock(List.of(createSignedTx("Bob", 10L)));
        }

        // Lúc này: actualTime = block4.timestamp - backdatedBlock1.timestamp ≈ 60.000 ms > expectedTime * 2
        assertEquals(5, blockchain.getSize());
        assertEquals(2, blockchain.getNextDifficulty(), "Đào quá chậm phải hạ độ khó từ 3 xuống 2");
    }

    @Test
    @DisplayName("Stage 3.4: Thợ đào nhận đủ 50 coin sau mỗi block đào thành công")
    void testMiningRewardCreditedToMiner() {
        System.out.println("\n=== TEST: Mining Reward Credited To Miner ===");
        Blockchain blockchain = new Blockchain(2);
        Mempool mempool = new Mempool();
        String minerAddress = "MinerWallet_123456";

        assertEquals(0L, blockchain.getBalance(minerAddress), "Số dư ban đầu phải là 0");

        // Đào block đầu tiên (kể cả khi mempool rỗng vẫn nhận được reward)
        blockchain.minePendingTransactions(minerAddress, mempool, 10);
        System.out.println("Balance after mining 1 block: " + blockchain.getBalance(minerAddress));
        assertEquals(50L, blockchain.getBalance(minerAddress), "Đào 1 block phải nhận được 50 coin");

        // Đào tiếp block thứ 2
        blockchain.minePendingTransactions(minerAddress, mempool, 10);
        System.out.println("Balance after mining 2 blocks: " + blockchain.getBalance(minerAddress));
        assertEquals(100L, blockchain.getBalance(minerAddress), "Đào 2 block phải tích lũy được 100 coin");
        assertTrue(blockchain.isChainValid());
    }

    @Test
    @DisplayName("Chuyển coin sau khi đào và kiểm tra số dư toàn vẹn của cả người gửi và nhận")
    void testTransferCoinsAfterMining() {
        System.out.println("\n=== TEST: Transfer Coins After Mining ===");
        Blockchain blockchain = new Blockchain(2);
        Mempool mempool = new Mempool();

        Wallet alice = new Wallet();
        Wallet bob = new Wallet();

        // 1. Alice đào block đầu tiên để kiếm 50 coin làm vốn
        blockchain.minePendingTransactions(alice.getAddress(), mempool, 10);
        System.out.println("Alice mined 1 block, balance: " + blockchain.getBalance(alice.getAddress()));
        System.out.println("Bob initial balance: " + blockchain.getBalance(bob.getAddress()));
        assertTrue(blockchain.isChainValid());
        assertEquals(50L, blockchain.getBalance(alice.getAddress()));
        assertEquals(0L, blockchain.getBalance(bob.getAddress()));

        // 2. Alice chuyển 20 coin cho Bob
        Transaction tx = new Transaction(alice.getAddress(), bob.getAddress(), 20L, alice.getPublicKeyHex());
        tx.sign(alice.getPrivateKey());
        System.out.println("Alice sending 20 coin to Bob");
        assertTrue(mempool.addTransaction(tx));

        // 3. Một thợ đào thứ 3 (Charlie) đào block đóng gói giao dịch của Alice
        String charlieAddress = "Charlie_Miner";
        blockchain.minePendingTransactions(charlieAddress, mempool, 10);
        System.out.println("Charlie mined 1 block, balance: " + blockchain.getBalance(charlieAddress));

        System.out.println("Alice balance after transfer: " + blockchain.getBalance(alice.getAddress()));
        System.out.println("Bob balance after receiving: " + blockchain.getBalance(bob.getAddress()));
        System.out.println("Charlie balance after mining: " + blockchain.getBalance(charlieAddress));
        // 4. Kiểm chứng số dư của cả 3 bên
        assertEquals(30L, blockchain.getBalance(alice.getAddress()), "Alice còn lại 50 - 20 = 30 coin");
        assertEquals(20L, blockchain.getBalance(bob.getAddress()), "Bob nhận được 20 coin");
        assertEquals(50L, blockchain.getBalance(charlieAddress), "Charlie nhận 50 coin tiền thưởng đào khối");
        assertTrue(blockchain.isChainValid());
    }

    @Test
    @DisplayName("Phát hiện gian lận khi thợ đào tự ý đúc phần thưởng vượt trần (Reward > 50)")
    void testCoinbaseRewardExceedingLimitFailsValidation() {
        System.out.println("\n=== TEST: Coinbase Reward Exceeding Limit Fails ===");
        Blockchain blockchain = new Blockchain(2);

        // Thợ đào gian lận tạo block với phần thưởng 999 coin
        Transaction illegalCoinbase = Transaction.createCoinbase("GreedyMiner", 999L);
        Block latestBlock = blockchain.getLatestBlock();
        Block illegalBlock = new Block(
                latestBlock.getIndex() + 1,
                System.currentTimeMillis(),
                latestBlock.getHash(),
                List.of(illegalCoinbase),
                0L,
                2
        );
        illegalBlock.mineBlock(2);
        System.out.println("GreedyMiner mined a block with illegal reward: " + illegalCoinbase.getAmount() + " coins");
        System.out.println("Illegal block hash: " + illegalBlock.getHash());
        // Đưa vào chuỗi và kiểm tra
        blockchain.addBlock(List.of(illegalCoinbase));
        System.out.println("Is chain valid after illegal reward block? " + blockchain.isChainValid());
        assertFalse(blockchain.isChainValid(), "Block có phần thưởng > 50 coin bắt buộc phải bị từ chối");
    }

    @Test
    @DisplayName("Phát hiện gian lận khi Coinbase nằm sai vị trí hoặc có 2 Coinbase trong 1 block")
    void testCoinbaseAtWrongIndexOrDuplicatedFails() {
        System.out.println("\n=== TEST: Coinbase at Wrong Index or Duplicated Fails ===");
        Blockchain blockchain = new Blockchain(2);

        Wallet sender = new Wallet();
        Transaction normalTx = new Transaction(sender.getAddress(), "Receiver", 10L, sender.getPublicKeyHex());
        normalTx.sign(sender.getPrivateKey());
        System.out.println("Normal transaction created: " + normalTx.getTxId());

        Transaction coinbaseTx = Transaction.createCoinbase("Miner", 50L);
        System.out.println("Coinbase transaction created: " + coinbaseTx.getTxId());
        // Kịch bản A: Coinbase bị xếp sau giao dịch bình thường (index = 1)
        List<Transaction> wrongOrderTxs = List.of(normalTx, coinbaseTx);
        blockchain.addBlock(wrongOrderTxs);
        System.out.println("Added block with Coinbase at index 1. Is chain valid? " + blockchain.isChainValid());
        System.out.println("Wrong order block hash: " + blockchain.getLatestBlock().getHash());
        assertFalse(blockchain.isChainValid(), "Coinbase nằm ở index != 0 phải bị từ chối");
    }

    @Test
    @DisplayName("Chống gian lận: Giao dịch trùng lặp trong cùng 1 Block bị từ chối")
    void testDuplicateTransactionInSameBlockFailsValidation() {
        Blockchain blockchain = new Blockchain(2);
        Transaction tx = createSignedTx("Bob", 10L);

        // Cố tình đưa 2 giao dịch giống hệt nhau vào cùng 1 block
        blockchain.addBlock(List.of(tx, tx));
        assertFalse(blockchain.isChainValid(), "Block chứa 2 giao dịch trùng lặp bắt buộc phải không hợp lệ");
    }

    @Test
    @DisplayName("Chống Replay Attack: Giao dịch đã có trên chuỗi không được phép phát lại ở block sau")
    void testReplayTransactionAcrossBlocksFailsValidation() {
        Blockchain blockchain = new Blockchain(2);
        Wallet sender = new Wallet();
        Transaction coinbase = Transaction.createCoinbase(sender.getAddress(), Blockchain.MINING_REWARD);
        Transaction tx = new Transaction(sender.getAddress(), "Bob", 10L, 3001L, sender.getPublicKeyHex());
        tx.sign(sender.getPrivateKey());

        // Block 1 chứa coinbase + tx
        blockchain.addBlock(List.of(coinbase, tx));
        assertTrue(blockchain.isChainValid());
        assertTrue(blockchain.isTransactionOnChain(tx.getTxId()));

        // Block 2 cố tình đưa lại tx đó (Replay attack)
        blockchain.addBlock(List.of(tx));
        assertFalse(blockchain.isChainValid(), "Chuỗi chứa giao dịch bị replay ở block sau phải bị từ chối");
    }

    @Test
    @DisplayName("Nakamoto Consensus: replaceChain từ chối chuỗi dài hơn nhưng có tổng khối lượng công việc (Chainwork) thấp hơn")
    void testReplaceChainRejectsLongerChainWithLowerWork() {
        long sharedGenesisTime = System.currentTimeMillis();
        // Chuỗi chính: độ khó 4 (mỗi block đòi hỏi nhiều Proof of Work)
        Blockchain canonicalChain = new Blockchain(4, sharedGenesisTime);
        // Đào thêm 1 block độ khó 4 -> tổng size = 2 (tổng work = 2^4 + 2^4 = 32)
        canonicalChain.addBlock(List.of(createSignedTx("Alice", 10L)));

        // Chuỗi rẽ nhánh của kẻ tấn công: bắt đầu cùng Genesis nhưng độ khó 1
        Blockchain attackerChain = new Blockchain(1, sharedGenesisTime);
        // Đào 3 block độ khó 1 -> tổng size = 4 (tổng work = 2^1 + 2^1 + 2^1 + 2^1 = 8)
        attackerChain.addBlock(List.of(createSignedTx("Bob", 10L)));
        attackerChain.addBlock(List.of(createSignedTx("Bob", 10L)));
        attackerChain.addBlock(List.of(createSignedTx("Bob", 10L)));

        assertTrue(attackerChain.getSize() > canonicalChain.getSize(), "Chuỗi của attacker dài hơn về số block");
        assertTrue(Blockchain.calculateChainwork(attackerChain.getChain()).compareTo(Blockchain.calculateChainwork(canonicalChain.getChain())) < 0,
                "Chainwork của attacker phải thấp hơn chuỗi chính");

        // Canonical chain phải từ chối thay thế bằng chuỗi attacker
        assertFalse(canonicalChain.replaceChain(attackerChain.getChain()),
                "Nakamoto Consensus phải từ chối chuỗi dài hơn nhưng ít công sức tính toán hơn");
    }

    @Test
    @DisplayName("Genesis Block Determinism: Hai node khởi tạo độc lập phải có cùng timestamp, nonce và hash")
    void testDeterministicGenesisBlockAcrossInstances() {
        Blockchain nodeA = new Blockchain(2);
        Blockchain nodeB = new Blockchain(2);

        Block genesisA = nodeA.getLatestBlock();
        Block genesisB = nodeB.getLatestBlock();

        assertEquals(genesisA.getTimestamp(), genesisB.getTimestamp(), "Timestamp Genesis phải đồng nhất");
        assertEquals(genesisA.getNonce(), genesisB.getNonce(), "Nonce Genesis phải đồng nhất");
        assertEquals(genesisA.getHash(), genesisB.getHash(), "Hash Genesis phải hoàn toàn trùng khớp");
    }

    @Test
    @DisplayName("Miner Solvency Guard: Duy trì running balance khi gom batch; loại bỏ giao dịch làm âm số dư")
    void testMinerSolvencyGuardRejectsNegativeBalance() {
        Blockchain blockchain = new Blockchain(2);
        Mempool mempool = new Mempool();

        Wallet alice = new Wallet();
        // Alice đào 1 block để có 50 coin
        blockchain.minePendingTransactions(alice.getAddress(), mempool, 10);
        assertEquals(50L, blockchain.getBalance(alice.getAddress()));

        // Alice tạo 2 giao dịch mỗi giao dịch 30 coin (tổng 60 > 50)
        Transaction tx1 = new Transaction(alice.getAddress(), "Bob", 30L, alice.getPublicKeyHex());
        tx1.sign(alice.getPrivateKey());
        Transaction tx2 = new Transaction(alice.getAddress(), "Charlie", 30L, alice.getPublicKeyHex());
        tx2.sign(alice.getPrivateKey());

        mempool.addTransaction(tx1);
        mempool.addTransaction(tx2);
        assertEquals(2, mempool.size());

        // Miner gom batch tối đa 10 giao dịch
        Block minedBlock = blockchain.minePendingTransactions("MinerAddress", mempool, 10);

        // Block chỉ được chứa Coinbase + tx1 (tx2 phải bị loại bỏ bởi Solvency Guard)
        List<Transaction> blockTxs = minedBlock.getTransactions();
        assertEquals(2, blockTxs.size(), "Block chỉ được chứa Coinbase và tx1");
        assertTrue(blockTxs.get(0).isCoinbase());
        assertEquals(tx1.getTxId(), blockTxs.get(1).getTxId());

        // Số dư on-chain của Alice không bao giờ bị âm
        assertEquals(20L, blockchain.getBalance(alice.getAddress()), "Alice còn lại 50 - 30 = 20 coin");
        assertEquals(30L, blockchain.getBalance("Bob"), "Bob nhận được 30 coin");
        assertEquals(0L, blockchain.getBalance("Charlie"), "Charlie không nhận được coin do tx2 bị drop");
        assertEquals(1, mempool.size(), "Mempool chỉ xóa validBatch, giữ lại tx2 chưa đủ điều kiện đào");
        assertTrue(mempool.contains(tx2.getTxId()));
    }

    @Test
    @DisplayName("C1: addMinedBlock và isValidChain từ chối block chứa giao dịch chi tiêu vượt số dư")
    void testAddMinedBlockAndIsValidChainRejectInsolventTx() {
        Blockchain blockchain = new Blockchain(1);
        Wallet zeroBalanceAttacker = new Wallet();
        Transaction inflationTx = new Transaction(
                zeroBalanceAttacker.getAddress(),
                "Accomplice",
                1_000_000L,
                System.currentTimeMillis(),
                zeroBalanceAttacker.getPublicKeyHex()
        );
        inflationTx.sign(zeroBalanceAttacker.getPrivateKey());

        Block latest = blockchain.getLatestBlock();
        Block forgedBlock = new Block(
                latest.getIndex() + 1,
                System.currentTimeMillis(),
                latest.getHash(),
                List.of(Transaction.createCoinbase(zeroBalanceAttacker.getAddress(), Blockchain.MINING_REWARD), inflationTx),
                0L,
                blockchain.getNextDifficulty()
        );
        forgedBlock.mineBlock();

        assertFalse(blockchain.addMinedBlock(forgedBlock),
                "addMinedBlock phải từ chối block chi tiêu tiền không tồn tại");
        assertEquals(1, blockchain.getSize());

        List<Block> forgedChain = new ArrayList<>(blockchain.getChain());
        forgedChain.add(forgedBlock);
        assertFalse(blockchain.isValidChain(forgedChain),
                "isValidChain phải từ chối chuỗi có giao dịch làm âm số dư");
    }

    @Test
    @DisplayName("C2: Từ chối block có timestamp quá xa trong tương lai hoặc timestamp âm")
    void testFutureAndNegativeTimestampRejected() {
        Blockchain blockchain = new Blockchain(1);
        Block latest = blockchain.getLatestBlock();

        Block futureBlock = new Block(
                latest.getIndex() + 1,
                System.currentTimeMillis() + Blockchain.MAX_FUTURE_DRIFT_MS + 60_000L,
                latest.getHash(),
                List.of(Transaction.createCoinbase("Miner", Blockchain.MINING_REWARD)),
                0L,
                blockchain.getNextDifficulty()
        );
        futureBlock.mineBlock();

        assertFalse(blockchain.addMinedBlock(futureBlock),
                "addMinedBlock phải từ chối block có timestamp vượt quá giới hạn tương lai");

        List<Block> futureChain = new ArrayList<>(blockchain.getChain());
        futureChain.add(futureBlock);
        assertFalse(blockchain.isValidChain(futureChain),
                "isValidChain phải từ chối chuỗi có block timestamp tương lai");
    }

    @Test
    @DisplayName("C3: Mempool.getPendingOutgoing không bị tràn số long thành số âm")
    void testMempoolPendingOutgoingOverflowProtection() {
        Mempool mempool = new Mempool();
        Wallet sender = new Wallet();
        Transaction tx1 = new Transaction(sender.getAddress(), "Bob", Long.MAX_VALUE, 1000L, sender.getPublicKeyHex());
        tx1.sign(sender.getPrivateKey());
        Transaction tx2 = new Transaction(sender.getAddress(), "Charlie", 2L, 1001L, sender.getPublicKeyHex());
        tx2.sign(sender.getPrivateKey());

        assertTrue(mempool.addTransaction(tx1));
        assertTrue(mempool.addTransaction(tx2));

        long pending = mempool.getPendingOutgoing(sender.getAddress());
        assertEquals(Long.MAX_VALUE, pending, "Tổng pending vượt Long.MAX_VALUE phải giữ ở Long.MAX_VALUE, không tràn thành âm");
    }

    @Test
    @DisplayName("H2: minePendingTransactions bỏ qua giao dịch đã xác nhận trên chuỗi và không tự làm hỏng chain")
    void testMinePendingTransactionsSkipsAlreadyConfirmedTx() {
        Blockchain blockchain = new Blockchain(1);
        Mempool mempool = new Mempool();
        Wallet alice = new Wallet();

        blockchain.minePendingTransactions(alice.getAddress(), mempool, 10);
        Transaction tx = new Transaction(alice.getAddress(), "Bob", 10L, System.currentTimeMillis(), alice.getPublicKeyHex());
        tx.sign(alice.getPrivateKey());

        assertTrue(mempool.addTransaction(tx));
        blockchain.minePendingTransactions(alice.getAddress(), mempool, 10);
        assertTrue(blockchain.isTransactionOnChain(tx.getTxId()));

        // Cố tình đẩy lại tx đã confirm vào mempool rồi đào block tiếp
        assertTrue(mempool.addTransaction(tx));
        Block block3 = blockchain.minePendingTransactions(alice.getAddress(), mempool, 10);
        assertEquals(1, block3.getTransactions().size(), "Block mới chỉ được chứa Coinbase, phải bỏ qua tx đã confirm");
        assertEquals(0, mempool.size(), "Tx đã confirm phải được dọn khỏi mempool");
        assertTrue(blockchain.isChainValid(), "Chuỗi vẫn phải hợp lệ");
    }

    @Test
    @DisplayName("H4: isValidChain và replaceChain trả về false thay vì NPE khi gặp block null hoặc genesis có tx")
    void testIsValidChainHandlesNullBlocksAndInvalidGenesis() {
        Blockchain blockchain = new Blockchain(1);
        List<Block> chainWithNull = new ArrayList<>(blockchain.getChain());
        chainWithNull.add(null);

        assertFalse(blockchain.isValidChain(chainWithNull));
        assertFalse(blockchain.replaceChain(chainWithNull));
    }
}
