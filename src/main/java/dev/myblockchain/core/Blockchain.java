package dev.myblockchain.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

public class Blockchain {
    public static final int DEFAULT_DIFFICULTY = 4;
    public static final int DIFFICULTY_ADJUSTMENT_INTERVAL = 5;
    public static final long TARGET_BLOCK_TIME_MS = 1000L;
    public static final long MINING_REWARD = 50L;
    
    private final int difficulty;
    private final List<Block> chain;

    public Blockchain() {
        this(DEFAULT_DIFFICULTY);
    }

     public Blockchain(int difficulty) {
        this(difficulty, System.currentTimeMillis());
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

    public Block getLatestBlock() {
        return this.chain.get(this.chain.size() - 1);
    }

    /**
     * Thuật toán tự điều chỉnh độ khó (DAA):
     * Sau mỗi chu kỳ DIFFICULTY_ADJUSTMENT_INTERVAL blocks, tính toán lại độ khó dựa trên thời gian thực tế.
     */
    public int getNextDifficulty(){
        Block latestBlock = getLatestBlock();
        int nextIndex = latestBlock.getIndex() + 1;
        if(nextIndex % DIFFICULTY_ADJUSTMENT_INTERVAL != 0){
            return latestBlock.getDifficulty();
        }
        Block previousAdjustmentBlock = this.chain.get(nextIndex - DIFFICULTY_ADJUSTMENT_INTERVAL);
        long actualTimeTaken = latestBlock.getTimestamp() - previousAdjustmentBlock.getTimestamp();
        // System.out.println("Actual time taken for last " + DIFFICULTY_ADJUSTMENT_INTERVAL + " blocks: " + actualTimeTaken + " ms");
        long expectedTime = TARGET_BLOCK_TIME_MS * (DIFFICULTY_ADJUSTMENT_INTERVAL - 1);
        // System.out.println("Expected time for last " + DIFFICULTY_ADJUSTMENT_INTERVAL + " blocks: " + expectedTime + " ms");
        int currentDifficulty = latestBlock.getDifficulty();
        if (actualTimeTaken < expectedTime / 2) {
            return currentDifficulty + 1;
        } else if (actualTimeTaken > expectedTime * 2) {
            return Math.max(1, currentDifficulty - 1);
        } else {
            return currentDifficulty;
        }

        // this.difficulty = nextDifficulty;
    }


    /**
     * Đào block mới từ Mempool và tự động chèn Coinbase Reward cho thợ đào ở vị trí đầu tiên (index 0).
     *
     * @param minerAddress Địa chỉ ví của thợ đào nhận thưởng.
     * @param mempool      Hàng đợi giao dịch Mempool.
     * @param maxBatchSize Số lượng giao dịch tối đa lấy từ Mempool.
     * @return Block mới được đào thành công và đã thêm vào chuỗi.
     */
    public Block minePendingTransactions(String minerAddress, Mempool mempool, int maxBatchSize){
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
        List<Transaction> pendingBatch = mempool.pollBatch(maxBatchSize);
        List<Transaction> transactionsToMine = new ArrayList<>();
        transactionsToMine.add(0, coinbaseTx); // Thêm giao dịch Coinbase vào đầu danh sách giao dịch
        transactionsToMine.addAll(pendingBatch); // Thêm các giao dịch còn lại từ Mempool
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
        mempool.removeTransactions(pendingBatch);
        return newBlock;
    }

    public void addBlock(List<Transaction> transactions) {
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

        // Kiểm tra quy tắc Coinbase và chữ ký số mọi giao dịch trong block
        List<Transaction> txs = block.getTransactions();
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
            }
        }

        this.chain.add(block);
        return true;
    }

    public boolean isChainValid() {
        return this.isValidChain(this.chain);
    }

    public boolean isValidChain(List<Block> chainToCheck) {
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
                }
            }

            if (!currentBlock.getHash().equals(currentBlock.calculateHash())) {
                return false;
            }

            if (!currentBlock.getPreviousHash().equals(previousBlock.getHash())) {
                return false;
            }

            // Độ khó trong cùng 1 epoch không được phép tự ý thay đổi
            if (i % DIFFICULTY_ADJUSTMENT_INTERVAL != 0 && currentBlock.getDifficulty() != previousBlock.getDifficulty()) {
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
     * Thay thế chuỗi hiện tại bằng chuỗi mới dài hơn và hợp lệ hơn (Nakamoto Consensus / Longest Chain Rule).
     *
     * @param newChain Chuỗi khối mới nhận được từ peer.
     * @return true nếu thay thế thành công, false nếu chuỗi mới ngắn hơn hoặc không hợp lệ.
     */
    public synchronized boolean replaceChain(List<Block> newChain) {
        if (newChain == null || newChain.size() <= this.chain.size()) {
            return false; // Chỉ thay thế khi chuỗi mới DÀI HƠN chuỗi hiện tại
        }

        // Genesis block của chuỗi mới phải khớp với Genesis block của mạng này
        if (!newChain.get(0).getHash().equals(this.chain.get(0).getHash())) {
            return false;
        }

        // Toàn bộ chuỗi mới phải hợp lệ
        if (!isValidChain(newChain)) {
            return false;
        }

        this.chain.clear();
        this.chain.addAll(newChain);
        return true;
    }


    public List<Block> getChain() {
        return Collections.unmodifiableList(chain);
    }

    public int getSize() {
        return this.chain.size();
    }

    public int getDifficulty() {
        return this.difficulty;
    }
    
    /**
     * Tính toán số dư khả dụng hiện tại của một địa chỉ ví bằng cách duyệt toàn bộ chuỗi.
     */
    public long getBalance(String address){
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

    public synchronized List<Block> getBlocksFrom(int fromIndex, int maxCount){
        if (fromIndex < 0 || fromIndex >= this.chain.size() || maxCount<=0) {
            return Collections.emptyList();
        }
        int toIndex = Math.min(fromIndex + maxCount, this.chain.size());
        return Collections.unmodifiableList(new ArrayList<>(this.chain.subList(fromIndex, toIndex)));
    }
}
