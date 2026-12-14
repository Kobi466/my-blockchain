package dev.myblockchain.core;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

/**
 * Bộ thẩm định thuần túy cho từng Block mới nhận từ P2P và cho toàn bộ chuỗi khối:
 * - Liên kết index, previousHash, hash, PoW target, DAA difficulty, timestamp
 * - Merkle Root, quy tắc Coinbase, chữ ký số ECDSA, chống replay và kiểm tra số dư (Solvency Guard)
 */
public final class ChainValidator {

    private ChainValidator() {}

    /**
     * Thẩm định một block mới dự kiến nối vào cuối chuỗi hiện tại.
     */
    public static boolean isValidNextBlock(
            Block block,
            List<Block> currentChain,
            Set<String> chainTxIds,
            Function<String, Long> balanceLookup
    ) {
        if (block == null || currentChain == null || currentChain.isEmpty()) {
            return false;
        }
        if (block.getHash() == null || block.getPreviousHash() == null) {
            return false;
        }

        Block latestBlock = currentChain.get(currentChain.size() - 1);
        long maxAllowedTimestamp = System.currentTimeMillis() + Blockchain.MAX_FUTURE_DRIFT_MS;

        if (block.getIndex() != latestBlock.getIndex() + 1) {
            return false;
        }
        if (!block.getPreviousHash().equals(latestBlock.getHash())) {
            return false;
        }
        if (!ConsensusRules.isTimestampValid(block.getTimestamp(), latestBlock.getTimestamp(), maxAllowedTimestamp)) {
            return false;
        }
        if (block.getDifficulty() != ConsensusRules.computeNextDifficulty(currentChain)) {
            return false;
        }
        if (!block.getHash().equals(block.calculateHash()) || !ConsensusRules.meetsDifficultyTarget(block)) {
            return false;
        }
        if (!Objects.equals(block.getMerkleRoot(), MerkleTree.calculateMerkleRoot(block.getTransactions()))) {
            return false;
        }

        Map<String, Long> runningBalances = new HashMap<>();
        return validateAndApplyBlockTransactions(block, runningBalances, null, chainTxIds, balanceLookup);
    }

    /**
     * Thẩm định toàn bộ một chuỗi khối từ Genesis Block đến đỉnh chuỗi.
     */
    public static boolean isValidChain(List<Block> chainToCheck) {
        if (chainToCheck == null || chainToCheck.isEmpty()) {
            return false;
        }

        long maxAllowedTimestamp = System.currentTimeMillis() + Blockchain.MAX_FUTURE_DRIFT_MS;
        Block genesisBlock = chainToCheck.get(0);
        if (!isValidGenesisBlock(genesisBlock, maxAllowedTimestamp)) {
            return false;
        }

        Set<String> seenChainTxIds = new HashSet<>();
        Map<String, Long> runningBalances = new HashMap<>();

        for (int i = 1; i < chainToCheck.size(); i++) {
            Block currentBlock = chainToCheck.get(i);
            Block previousBlock = chainToCheck.get(i - 1);

            if (currentBlock == null || currentBlock.getHash() == null || currentBlock.getPreviousHash() == null) {
                return false;
            }
            if (currentBlock.getIndex() != previousBlock.getIndex() + 1) {
                return false;
            }
            if (!currentBlock.getPreviousHash().equals(previousBlock.getHash())) {
                return false;
            }
            if (!ConsensusRules.isTimestampValid(currentBlock.getTimestamp(), previousBlock.getTimestamp(), maxAllowedTimestamp)) {
                return false;
            }
            if (currentBlock.getDifficulty() != ConsensusRules.computeNextDifficulty(chainToCheck.subList(0, i))) {
                return false;
            }
            if (!currentBlock.getHash().equals(currentBlock.calculateHash()) || !ConsensusRules.meetsDifficultyTarget(currentBlock)) {
                return false;
            }
            if (!Objects.equals(currentBlock.getMerkleRoot(), MerkleTree.calculateMerkleRoot(currentBlock.getTransactions()))) {
                return false;
            }
            if (!validateAndApplyBlockTransactions(currentBlock, runningBalances, seenChainTxIds, null, null)) {
                return false;
            }
        }
        return true;
    }

    private static boolean isValidGenesisBlock(Block genesisBlock, long maxAllowedTimestamp) {
        if (genesisBlock == null || genesisBlock.getHash() == null || genesisBlock.getPreviousHash() == null) {
            return false;
        }
        if (genesisBlock.getTransactions() == null || !genesisBlock.getTransactions().isEmpty()) {
            return false;
        }
        if (genesisBlock.getIndex() != 0 || !"0".equals(genesisBlock.getPreviousHash())) {
            return false;
        }
        if (!genesisBlock.getHash().equals(genesisBlock.calculateHash()) || !ConsensusRules.meetsDifficultyTarget(genesisBlock)) {
            return false;
        }
        if (!ConsensusRules.isTimestampValid(genesisBlock.getTimestamp(), 0L, maxAllowedTimestamp)) {
            return false;
        }
        return Objects.equals(genesisBlock.getMerkleRoot(), MerkleTree.calculateMerkleRoot(genesisBlock.getTransactions()));
    }

    /**
     * Thẩm định toàn bộ giao dịch trong một block: quy tắc Coinbase, chữ ký số, chống replay,
     * kiểm tra số dư khả dụng (Solvency Guard) và chống tràn số nguyên long.
     */
    static boolean validateAndApplyBlockTransactions(
            Block block,
            Map<String, Long> runningBalances,
            Set<String> seenChainTxIds,
            Set<String> existingChainTxIds,
            Function<String, Long> balanceLookup
    ) {
        List<Transaction> txs = block.getTransactions();
        if (txs == null) {
            return false;
        }

        Set<String> blockTxIds = new HashSet<>();
        boolean hasCoinbase = false;

        for (int t = 0; t < txs.size(); t++) {
            Transaction tx = txs.get(t);
            if (tx == null) {
                return false;
            }
            if (tx.isCoinbase()) {
                if (t != 0 || hasCoinbase || tx.getAmount() <= 0 || tx.getAmount() > Blockchain.MINING_REWARD) {
                    return false;
                }
                hasCoinbase = true;
                if (!creditBalance(runningBalances, tx.getTo(), tx.getAmount(), balanceLookup)) {
                    return false;
                }
            } else {
                if (!tx.isSignatureValid()) {
                    return false;
                }
                if (!blockTxIds.add(tx.getTxId())) {
                    return false;
                }
                if (existingChainTxIds != null && existingChainTxIds.contains(tx.getTxId())) {
                    return false;
                }
                if (seenChainTxIds != null && !seenChainTxIds.add(tx.getTxId())) {
                    return false;
                }

                long senderBal = getOrLoadBalance(runningBalances, tx.getFrom(), balanceLookup);
                if (senderBal < tx.getAmount()) {
                    return false;
                }
                if (!creditBalance(runningBalances, tx.getTo(), tx.getAmount(), balanceLookup)) {
                    return false;
                }
                runningBalances.put(tx.getFrom(), senderBal - tx.getAmount());
            }
        }
        return true;
    }

    private static long getOrLoadBalance(
            Map<String, Long> runningBalances,
            String address,
            Function<String, Long> balanceLookup
    ) {
        if (balanceLookup != null) {
            return runningBalances.computeIfAbsent(address, balanceLookup);
        }
        return runningBalances.getOrDefault(address, 0L);
    }

    private static boolean creditBalance(
            Map<String, Long> runningBalances,
            String to,
            long amount,
            Function<String, Long> balanceLookup
    ) {
        if (to == null || to.isEmpty()) {
            return true;
        }
        long current = getOrLoadBalance(runningBalances, to, balanceLookup);
        try {
            runningBalances.put(to, Math.addExact(current, amount));
            return true;
        } catch (ArithmeticException overflow) {
            return false;
        }
    }
}
