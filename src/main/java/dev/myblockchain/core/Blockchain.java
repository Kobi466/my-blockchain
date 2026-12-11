package dev.myblockchain.core;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

public class Blockchain {
    public static final int DEFAULT_DIFFICULTY = 5;
    public static final int DIFFICULTY_ADJUSTMENT_INTERVAL = 5;
    public static final long TARGET_BLOCK_TIME_MS = 1000L;
    public static final long MINING_REWARD = 50L;
    public static final long DEFAULT_GENESIS_TIMESTAMP = 1731800000000L;
    
    private final int difficulty;
    private final List<Block> chain;
    private final Set<String> chainTxIds = new HashSet<>();
    private volatile Consumer<List<Block>> onChainChanged;

    public Blockchain() {
        this(DEFAULT_DIFFICULTY);
    }

     public Blockchain(int difficulty) {
        this(difficulty, DEFAULT_GENESIS_TIMESTAMP);
    }

    public Blockchain(int difficulty, long genesisTimestamp) {
        if (difficulty <= 0) {
            throw new IllegalArgumentException("Difficulty must be strictly positive");
        }
        this.difficulty = difficulty;
        this.chain = new ArrayList<>();
        var genesisBlock = createGenesisBlock(genesisTimestamp);
        genesisBlock.mineBlock(this.difficulty);
        this.chain.add(genesisBlock);
    }

    private Block createGenesisBlock(long timestamp) {
        return new Block(0, timestamp, "0", Collections.emptyList(), 0L, this.difficulty);
    }

    public void setOnChainChanged(Consumer<List<Block>> listener) {
        this.onChainChanged = listener;
    }

    private void notifyChainChanged() {
        Consumer<List<Block>> listener = this.onChainChanged;
        if (listener != null) {
            try {
                listener.accept(new ArrayList<>(this.chain));
            } catch (Exception e) {
                System.err.println("[Blockchain] Lỗi khi chạy callback onChainChanged: " + e.getMessage());
            }
        }
    }

    public synchronized Block getLatestBlock() {
        return this.chain.get(this.chain.size() - 1);
    }

    /**
     * Thuật toán tự điều chỉnh độ khó (DAA):
     * Sau mỗi chu kỳ DIFFICULTY_ADJUSTMENT_INTERVAL blocks, tính toán lại độ khó dựa trên thời gian thực tế.
     */
    public synchronized int getNextDifficulty() {
        return computeNextDifficulty(this.chain);
    }

    private static int computeNextDifficulty(List<Block> chain) {
        Block latestBlock = chain.get(chain.size() - 1);
        int nextIndex = latestBlock.getIndex() + 1;
        if (nextIndex % DIFFICULTY_ADJUSTMENT_INTERVAL != 0) {
            return latestBlock.getDifficulty();
        }
        Block previousAdjustmentBlock = chain.get(chain.size() - DIFFICULTY_ADJUSTMENT_INTERVAL);
        long actualTimeTaken = latestBlock.getTimestamp() - previousAdjustmentBlock.getTimestamp();
        long expectedTime = TARGET_BLOCK_TIME_MS * (DIFFICULTY_ADJUSTMENT_INTERVAL - 1);
        int currentDifficulty = latestBlock.getDifficulty();
        if (actualTimeTaken < expectedTime / 2) {
            return Math.min(64, currentDifficulty + 1);
        }
        if (actualTimeTaken > expectedTime * 2) {
            return Math.max(1, currentDifficulty - 1);
        }
        return currentDifficulty;
    }


    /**
     * Đào block mới từ Mempool và tự động chèn Coinbase Reward cho thợ đào ở vị trí đầu tiên (index 0).
     *
     * @param minerAddress Địa chỉ ví của thợ đào nhận thưởng.
     * @param mempool      Hàng đợi giao dịch Mempool.
     * @param maxBatchSize Số lượng giao dịch tối đa lấy từ Mempool.
     * @return Block mới được đào thành công và đã thêm vào chuỗi.
     */
    public synchronized Block minePendingTransactions(String minerAddress, Mempool mempool, int maxBatchSize){
        Objects.requireNonNull(minerAddress, "Miner address cannot be null");
        if (minerAddress.isEmpty()) {
            throw new IllegalArgumentException("Miner address cannot be empty");
        }
        if (minerAddress.trim().isEmpty()) {
            throw new IllegalArgumentException("Miner address cannot be blank");
        }
        Objects.requireNonNull(mempool, "Mempool cannot be null");
        if (maxBatchSize <= 0) {
            throw new IllegalArgumentException("Max batch size must be greater than zero");
        }

        // Tạo giao dịch Coinbase thưởng cho thợ đào giao dich đầu tiên trong block, không cần người gửi (from).
        Transaction coinbaseTx = Transaction.createCoinbase(minerAddress, MINING_REWARD);
        List<Transaction> pendingBatch = mempool.peekBatch(maxBatchSize).stream()
            .filter(tx -> !tx.isCoinbase())
            .toList();

        // Lọc giao dịch đảm bảo không làm âm số dư của người gửi (Miner Solvency Guard)
        Map<String, Long> runningBalances = new HashMap<>();
        List<Transaction> validBatch = new ArrayList<>();
        for (Transaction tx : pendingBatch) {
            long bal = runningBalances.computeIfAbsent(tx.getFrom(), this::getBalance);
            if (bal >= tx.getAmount()) {
                validBatch.add(tx);
                runningBalances.put(tx.getFrom(), bal - tx.getAmount());
                if (tx.getTo() != null && !tx.getTo().isEmpty()) {
                    long toBal = runningBalances.computeIfAbsent(tx.getTo(), this::getBalance);
                    runningBalances.put(tx.getTo(), toBal + tx.getAmount());
                }
            }
        }

        List<Transaction> transactionsToMine = new ArrayList<>();
        transactionsToMine.add(0, coinbaseTx); // Thêm giao dịch Coinbase vào đầu danh sách giao dịch
        transactionsToMine.addAll(validBatch); // Thêm các giao dịch hợp lệ từ Mempool
        Block latestBlock = this.getLatestBlock();
        int nextDifficulty = this.getNextDifficulty();
        Block newBlock = new Block(
            latestBlock.getIndex() + 1, 
            System.currentTimeMillis(), 
            latestBlock.getHash(), 
            transactionsToMine, 
            0L, 
            nextDifficulty
        );
        newBlock.mineBlock(nextDifficulty);
        this.chain.add(newBlock);
        for (Transaction tx : transactionsToMine) {
            if (!tx.isCoinbase()) {
                this.chainTxIds.add(tx.getTxId());
            }
        }
        mempool.removeTransactions(pendingBatch);
        notifyChainChanged();
        return newBlock;
    }

    public synchronized void addBlock(List<Transaction> transactions) {
        Block latestBlock = this.getLatestBlock();
        int nextDifficulty = this.getNextDifficulty();
        Block newBlock = new Block(
            latestBlock.getIndex() + 1, 
            System.currentTimeMillis(), 
            latestBlock.getHash(), 
            transactions,
            0L,
            nextDifficulty
        );
        newBlock.mineBlock(nextDifficulty);
        this.chain.add(newBlock);
        if (transactions != null) {
            for (Transaction tx : transactions) {
                if (!tx.isCoinbase()) {
                    this.chainTxIds.add(tx.getTxId());
                }
            }
        }
        notifyChainChanged();
    }

    /**
     * Thẩm định và tiếp nhận một khối đã được đào từ một node khác trên mạng P2P gửi tới.
     *
     * @param block Khối nhận được từ mạng ngang hàng.
     * @return true nếu khối hợp lệ và đã được nối thành công vào chuỗi, false nếu khối không hợp lệ.
     */
    public synchronized boolean addMinedBlock(Block block) {
        if (block == null) {
            return false;
        }

        Block latestBlock = this.getLatestBlock();

        if (block.getIndex() != latestBlock.getIndex() + 1) {
            return false;
        }

        if (!block.getPreviousHash().equals(latestBlock.getHash())) {
            return false;
        }

        if (block.getTimestamp()<latestBlock.getTimestamp()) {
            return false;
        }

        if (block.getDifficulty()!=computeNextDifficulty(this.chain)) {
            return false;
        }

        if (!block.getHash().equals(block.calculateHash())) {
            return false;
        }

        String expectedTarget = "0".repeat(block.getDifficulty());
        if (!block.getHash().startsWith(expectedTarget) || block.getDifficulty() <= 0) {
            return false;
        }

        String expectedMerkleRoot = MerkleTree.calculateMerkleRoot(block.getTransactions());
        if (!Objects.equals(block.getMerkleRoot(), expectedMerkleRoot)) {
            return false;
        }

        // Kiểm tra quy tắc Coinbase, chữ ký số và chống trùng lặp / replay mọi giao dịch trong block
        List<Transaction> txs = block.getTransactions();
        Set<String> blockTxIds = new HashSet<>();
        boolean hasCoinbase = false;
        for (int t = 0; t < txs.size(); t++) {
            Transaction tx = txs.get(t);
            if (tx.isCoinbase()) {
                if (t != 0 || hasCoinbase || tx.getAmount() > MINING_REWARD) {
                    return false;
                }
                hasCoinbase = true;
            } else {
                if (!tx.isSignatureValid()) {
                    return false;
                }
                if (!blockTxIds.add(tx.getTxId()) || this.chainTxIds.contains(tx.getTxId())) {
                    return false;
                }
            }
        }

        this.chain.add(block);
        for (Transaction tx : txs) {
            if (!tx.isCoinbase()) {
                this.chainTxIds.add(tx.getTxId());
            }
        }
        notifyChainChanged();
        return true;
    }

    public synchronized boolean isChainValid() {
        return this.isValidChain(this.chain);
    }

    public synchronized boolean isValidChain(List<Block> chainToCheck) {
        if (chainToCheck == null || chainToCheck.isEmpty()) {
            return false;
        }
        Block genesisBlock = chainToCheck.get(0);

        String target = "0".repeat(genesisBlock.getDifficulty());
        if (genesisBlock.getIndex() != 0 || !"0".equals(genesisBlock.getPreviousHash())) {
            return false;
        }

        if (!genesisBlock.getHash().equals(genesisBlock.calculateHash())) {
            return false;
        }

        if(!genesisBlock.getHash().startsWith(target) || genesisBlock.getDifficulty() <= 0) {
            return false;
        }


        String genesisMerkleRoot = genesisBlock.getMerkleRoot();
        if (!Objects.equals(genesisMerkleRoot, MerkleTree.calculateMerkleRoot(genesisBlock.getTransactions()))) {
            return false;
        }
        Set<String> seenChainTxIds = new HashSet<>();
        for (int i = 1; i < chainToCheck.size(); i++) {
            Block currentBlock = chainToCheck.get(i);
            Block previousBlock = chainToCheck.get(i - 1);

            if (currentBlock.getIndex() != previousBlock.getIndex() + 1) {
                return false;
            }

            String expectedMerkleRoot = MerkleTree.calculateMerkleRoot(currentBlock.getTransactions());
            if (!Objects.equals(currentBlock.getMerkleRoot(), expectedMerkleRoot)) {
                return false;
            }

            List<Transaction> transactions = currentBlock.getTransactions();
            Set<String> blockTxIds = new HashSet<>();
            boolean hasCoinbase = false ;            
            // Thẩm định tính toàn vẹn chữ ký mọi giao dịch trong block
            for (int t = 0; t < transactions.size(); t++) {
                Transaction tx = transactions.get(t);
                if (tx.isCoinbase()) {
                    /**
                     * Quy tac 1: Coinbase bat buoc phai o vi tri dau tien (index 0) trong danh sach giao dich cua block.
                     * Quy tac 2: Block chi duoc phep co duy nhat 1 giao dich Coinbase, neu co nhieu hon 1 giao dich Coinbase thi block bi coi la khong hop le.
                     * Quy tac 3: Giao dich Coinbase khong vuot qua so luong coin reward quy dinh (MINING_REWARD) va phai co nguoi nhan hop le (minerAddress).
                     */
                    if (t != 0 || hasCoinbase || tx.getAmount() > MINING_REWARD) {
                        return false;
                    }
                    hasCoinbase = true;
                } else {
                    if (!tx.isSignatureValid()) {
                        return false;
                    }
                    if (!blockTxIds.add(tx.getTxId()) || !seenChainTxIds.add(tx.getTxId())) {
                        return false;
                    }
                }
            }

            if (!currentBlock.getHash().equals(currentBlock.calculateHash())) {
                return false;
            }

            if (!currentBlock.getPreviousHash().equals(previousBlock.getHash())) {
                return false;
            }

            // Độ khó trong cùng 1 epoch không được phép tự ý thay đổi
            // if (i % DIFFICULTY_ADJUSTMENT_INTERVAL != 0 && currentBlock.getDifficulty() != previousBlock.getDifficulty()) {
            //     return false;
            // }

            if (currentBlock.getTimestamp() < previousBlock.getTimestamp()) {
                return false;
            }
            if (currentBlock.getDifficulty() != computeNextDifficulty(chainToCheck.subList(0, i))) {
                return false;
            }

            String expectedTarget = "0".repeat(currentBlock.getDifficulty());
            if (!currentBlock.getHash().startsWith(expectedTarget) || currentBlock.getDifficulty() <= 0) {
                return false;
            }
        }
        return true;
    }

    /**
     * Thay thế chuỗi hiện tại bằng chuỗi mới có tổng công sức tính toán (Chainwork) lớn hơn và hợp lệ hơn (Nakamoto Consensus).
     *
     * @param newChain Chuỗi khối mới nhận được từ peer.
     * @return true nếu thay thế thành công, false nếu chuỗi mới có Chainwork thấp hơn hoặc không hợp lệ.
     */
    public synchronized boolean replaceChain(List<Block> newChain) {
        if (newChain == null || newChain.isEmpty()) {
            return false;
        }

        // Genesis block của chuỗi mới phải khớp với Genesis block của mạng này
        if (!newChain.get(0).getHash().equals(this.chain.get(0).getHash())) {
            return false;
        }

        // Quy tắc Nakamoto Consensus: Chỉ thay thế khi chuỗi mới có tổng Chainwork LỚN HƠN chuỗi hiện tại
        if (calculateChainwork(newChain).compareTo(calculateChainwork(this.chain)) <= 0) {
            return false;
        }

        // Toàn bộ chuỗi mới phải hợp lệ
        if (!isValidChain(newChain)) {
            return false;
        }

        this.chain.clear();
        this.chain.addAll(newChain);
        this.chainTxIds.clear();
        for (Block b : this.chain) {
            for (Transaction tx : b.getTransactions()) {
                if (!tx.isCoinbase()) {
                    this.chainTxIds.add(tx.getTxId());
                }
            }
        }
        notifyChainChanged();
        return true;
    }

    /**
     * Tính tổng công sức tính toán Proof of Work tích lũy (Chainwork) của một chuỗi khối.
     * Mỗi block có độ khó hex d tương ứng với khối lượng băm trung bình là 16^d.
     */
    public static BigInteger calculateChainwork(List<Block> chain) {
        if (chain == null || chain.isEmpty()) {
            return BigInteger.ZERO;
        }
        BigInteger totalWork = BigInteger.ZERO;
        for (Block b : chain) {
            totalWork = totalWork.add(BigInteger.valueOf(16).pow(Math.min(b.getDifficulty(), 64)));
        }
        return totalWork;
    }

    public synchronized boolean isTransactionOnChain(String txId) {
        if (txId == null || txId.isEmpty()) {
            return false;
        }
        return this.chainTxIds.contains(txId);
    }

    public synchronized List<Block> getChain() {
        return Collections.unmodifiableList(new ArrayList<>(this.chain));
    }

    public synchronized int getSize() {
        return this.chain.size();
    }

    public int getDifficulty() {
        return this.difficulty;
    }
    
    /**
     * Tính toán số dư khả dụng hiện tại của một địa chỉ ví bằng cách duyệt toàn bộ chuỗi.
     */
    public synchronized long getBalance(String address){
        if (address == null || address.isEmpty()) {
            return 0L;
        }
        long balance = 0L;
        for (Block block : this.chain) {
            for (Transaction tx : block.getTransactions()) {
                if (address.equals(tx.getTo())) {
                    balance += tx.getAmount();
                }
                if (address.equals(tx.getFrom())) {
                    balance -= tx.getAmount();
                }
            }
        }
        return balance;
    }

    public synchronized boolean isSolvent(Transaction tx) {
        if (tx == null) {
            return false;
        }
        if (tx.isCoinbase()) {
            return true;
        }
        return getBalance(tx.getFrom()) >= tx.getAmount();
    }

    public synchronized List<Block> getBlocksFrom(int fromIndex, int maxCount){
        if (fromIndex < 0 || fromIndex >= this.chain.size() || maxCount<=0) {
            return Collections.emptyList();
        }
        int toIndex = Math.min(fromIndex + maxCount, this.chain.size());
        return Collections.unmodifiableList(new ArrayList<>(this.chain.subList(fromIndex, toIndex)));
    }
}
