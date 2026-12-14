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

/**
 * Quản lý trạng thái chuỗi khối (chain, chainTxIds), số dư tài khoản, đào khối và đồng bộ Reorg.
 * Các quy tắc toán học đồng thuận nằm ở {@link ConsensusRules} và thẩm định nằm ở {@link ChainValidator}.
 */
public class Blockchain {
    public static final int DEFAULT_DIFFICULTY = 5;
    public static final int DIFFICULTY_ADJUSTMENT_INTERVAL = 5;
    public static final long TARGET_BLOCK_TIME_MS = 1000L;
    public static final long MINING_REWARD = 50L;
    public static final long DEFAULT_GENESIS_TIMESTAMP = 1731800000000L;
    public static final long MAX_FUTURE_DRIFT_MS = 120_000L;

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
        Block genesisBlock = createGenesisBlock(genesisTimestamp);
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

    public synchronized int getNextDifficulty() {
        return ConsensusRules.computeNextDifficulty(this.chain);
    }

    /**
     * Đào block mới từ Mempool và tự động chèn Coinbase Reward ở vị trí đầu tiên (index 0).
     * Vòng lặp PoW (mineBlock) chạy ngoài lock synchronized để không chặn các thread khác truy cập Blockchain.
     * @param minerAddress địa chỉ ví nhận phần thưởng đào (coinbase)
     * @param mempool Mempool chứa các giao dịch đang chờ xác nhận
     * @param maxBatchSize số lượng giao dịch tối đa được chọn từ Mempool
     * @return Block mới được đào thành công và chèn vào cuối chuỗi
     */
    public Block minePendingTransactions(String minerAddress, Mempool mempool, int maxBatchSize) {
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

        while (true) {
            List<Transaction> pendingBatch = mempool.peekBatch(maxBatchSize).stream()
                    .filter(tx -> !tx.isCoinbase())
                    .toList();

            Block tipSnapshot;
            int nextDifficulty;
            List<Transaction> validBatch = new ArrayList<>();
            List<Transaction> alreadyConfirmed = new ArrayList<>();
            List<Transaction> transactionsToMine = new ArrayList<>();

            synchronized (this) {
                selectValidPendingTransactions(pendingBatch, validBatch, alreadyConfirmed);
                transactionsToMine.add(Transaction.createCoinbase(minerAddress, MINING_REWARD));
                transactionsToMine.addAll(validBatch);
                tipSnapshot = this.getLatestBlock();
                nextDifficulty = this.getNextDifficulty();
            }

            Block newBlock = new Block(
                    tipSnapshot.getIndex() + 1,
                    System.currentTimeMillis(),
                    tipSnapshot.getHash(),
                    transactionsToMine,
                    0L,
                    nextDifficulty
            );
            newBlock.mineBlock(nextDifficulty);

            boolean appended = false;
            synchronized (this) {
                if (this.getLatestBlock().getHash().equals(tipSnapshot.getHash())) {
                    this.chain.add(newBlock);
                    indexBlockTransactions(validBatch);
                    notifyChainChanged();
                    appended = true;
                }
            }

            if (appended) {
                List<Transaction> toRemove = new ArrayList<>(validBatch);
                toRemove.addAll(alreadyConfirmed);
                mempool.removeTransactions(toRemove);
                return newBlock;
            }
        }
    }

    private void selectValidPendingTransactions(
            List<Transaction> pendingBatch,
            List<Transaction> validBatch,
            List<Transaction> alreadyConfirmed
    ) {
        Map<String, Long> runningBalances = new HashMap<>();
        for (Transaction tx : pendingBatch) {
            if (this.chainTxIds.contains(tx.getTxId())) {
                alreadyConfirmed.add(tx);
                continue;
            }
            long bal = runningBalances.computeIfAbsent(tx.getFrom(), this::getBalance);
            if (bal < tx.getAmount()) {
                continue;
            }
            long newToBal = 0L;
            boolean hasValidTo = tx.getTo() != null && !tx.getTo().isEmpty();
            if (hasValidTo) {
                long toBal = runningBalances.computeIfAbsent(tx.getTo(), this::getBalance);
                try {
                    newToBal = Math.addExact(toBal, tx.getAmount());
                } catch (ArithmeticException overflow) {
                    continue;
                }
            }
            validBatch.add(tx);
            runningBalances.put(tx.getFrom(), bal - tx.getAmount());
            if (hasValidTo) {
                runningBalances.put(tx.getTo(), newToBal);
            }
        }
    }

    // test case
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
        indexBlockTransactions(transactions);
        notifyChainChanged();
    }

    /**
     * Thẩm định và tiếp nhận một khối đã được đào từ một node khác trên mạng P2P gửi tới.
     */
    public synchronized boolean addMinedBlock(Block block) {
        if (!ChainValidator.isValidNextBlock(block, this.chain, this.chainTxIds, this::getBalance)) {
            return false;
        }
        this.chain.add(block);
        indexBlockTransactions(block.getTransactions());
        notifyChainChanged();
        return true;
    }

    public synchronized boolean isChainValid() {
        return ChainValidator.isValidChain(this.chain);
    }

    public synchronized boolean isValidChain(List<Block> chainToCheck) {
        return ChainValidator.isValidChain(chainToCheck);
    }

    /**
     * Thay thế chuỗi hiện tại bằng chuỗi mới có tổng Chainwork lớn hơn và hợp lệ (Nakamoto Consensus).
     */
    public synchronized boolean replaceChain(List<Block> newChain) {
        if (newChain == null || newChain.isEmpty() || newChain.get(0) == null || newChain.get(0).getHash() == null) {
            return false;
        }
        if (!newChain.get(0).getHash().equals(this.chain.get(0).getHash())) {
            return false;
        }
        if (ConsensusRules.calculateChainwork(newChain).compareTo(ConsensusRules.calculateChainwork(this.chain)) <= 0) {
            return false;
        }
        if (!ChainValidator.isValidChain(newChain)) {
            return false;
        }

        this.chain.clear();
        this.chain.addAll(newChain);
        this.chainTxIds.clear();
        for (Block b : this.chain) {
            indexBlockTransactions(b.getTransactions());
        }
        notifyChainChanged();
        return true;
    }

    public static BigInteger calculateChainwork(List<Block> chain) {
        return ConsensusRules.calculateChainwork(chain);
    }

    private void indexBlockTransactions(List<Transaction> transactions) {
        if (transactions == null) {
            return;
        }
        for (Transaction tx : transactions) {
            if (!tx.isCoinbase()) {
                this.chainTxIds.add(tx.getTxId());
            }
        }
    }

    public synchronized boolean isTransactionOnChain(String txId) {
        return txId != null && !txId.isEmpty() && this.chainTxIds.contains(txId);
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
     * Tính toán số dư hiện tại của một địa chỉ ví bằng cách duyệt toàn bộ chuỗi (chống tràn long bằng BigInteger).
     */
    public synchronized long getBalance(String address) {
        if (address == null || address.isEmpty()) {
            return 0L;
        }
        BigInteger balance = BigInteger.ZERO;
        for (Block block : this.chain) {
            for (Transaction tx : block.getTransactions()) {
                if (address.equals(tx.getTo())) {
                    balance = balance.add(BigInteger.valueOf(tx.getAmount()));
                }
                if (address.equals(tx.getFrom())) {
                    balance = balance.subtract(BigInteger.valueOf(tx.getAmount()));
                }
            }
        }
        if (balance.compareTo(BigInteger.valueOf(Long.MAX_VALUE)) >= 0) {
            return Long.MAX_VALUE;
        }
        if (balance.compareTo(BigInteger.valueOf(Long.MIN_VALUE)) <= 0) {
            return Long.MIN_VALUE;
        }
        return balance.longValueExact();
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

    public synchronized List<Block> getBlocksFrom(int fromIndex, int maxCount) {
        if (fromIndex < 0 || fromIndex >= this.chain.size() || maxCount <= 0) {
            return Collections.emptyList();
        }
        int toIndex = Math.min(fromIndex + maxCount, this.chain.size());
        return Collections.unmodifiableList(new ArrayList<>(this.chain.subList(fromIndex, toIndex)));
    }
}
