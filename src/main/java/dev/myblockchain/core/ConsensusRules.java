package dev.myblockchain.core;

import java.math.BigInteger;
import java.util.List;

/**
 * Các quy tắc toán học thuần túy của cơ chế đồng thuận Proof of Work:
 * - Thuật toán tự điều chỉnh độ khó (DAA)
 * - Tính tổng công sức tích lũy (Chainwork)
 * - Kiểm tra mục tiêu PoW và biên thời gian hợp lệ
 */
public final class ConsensusRules {

    private ConsensusRules() {}

    /**
     * Tính độ khó cho block kế tiếp dựa trên lịch sử chuỗi hiện tại (DAA).
     */
    public static int computeNextDifficulty(List<Block> chain) {
        Block latestBlock = chain.get(chain.size() - 1);
        int nextIndex = latestBlock.getIndex() + 1;
        if (nextIndex % Blockchain.DIFFICULTY_ADJUSTMENT_INTERVAL != 0) {
            return latestBlock.getDifficulty();
        }

        // Chu kỳ đầu (nextIndex == 5): đo từ block #1 để tránh DEFAULT_GENESIS_TIMESTAMP cố định làm tụt độ khó.
        // Các chu kỳ sau: đo trọn DIFFICULTY_ADJUSTMENT_INTERVAL khoảng thời gian từ cuối chu kỳ trước.
        boolean isFirstEpoch = chain.size() == Blockchain.DIFFICULTY_ADJUSTMENT_INTERVAL;
        int anchorIndex = isFirstEpoch
                ? 1
                : chain.size() - Blockchain.DIFFICULTY_ADJUSTMENT_INTERVAL - 1;
        long intervals = isFirstEpoch
                ? (Blockchain.DIFFICULTY_ADJUSTMENT_INTERVAL - 2L)
                : Blockchain.DIFFICULTY_ADJUSTMENT_INTERVAL;

        Block previousAdjustmentBlock = chain.get(anchorIndex);
        BigInteger actualTimeTaken = BigInteger.valueOf(latestBlock.getTimestamp())
                .subtract(BigInteger.valueOf(previousAdjustmentBlock.getTimestamp()));
        BigInteger expectedTime = BigInteger.valueOf(Blockchain.TARGET_BLOCK_TIME_MS * intervals);

        int currentDifficulty = latestBlock.getDifficulty();
        if (actualTimeTaken.compareTo(expectedTime.divide(BigInteger.TWO)) < 0) {
            return Math.min(64, currentDifficulty + 1);
        }
        if (actualTimeTaken.compareTo(expectedTime.multiply(BigInteger.TWO)) > 0) {
            return Math.max(1, currentDifficulty - 1);
        }
        return currentDifficulty;
    }

    /**
     * Tính tổng công sức Proof of Work tích lũy (Chainwork) của một chuỗi khối.
     * Mỗi block có độ khó hex d tương ứng với khối lượng băm trung bình là 16^d.
     */
    public static BigInteger calculateChainwork(List<Block> chain) {
        if (chain == null || chain.isEmpty()) {
            return BigInteger.ZERO;
        }
        BigInteger totalWork = BigInteger.ZERO;
        for (Block b : chain) {
            if (b == null) {
                return BigInteger.ZERO;
            }
            totalWork = totalWork.add(BigInteger.valueOf(16).pow(Math.min(b.getDifficulty(), 64)));
        }
        return totalWork;
    }

    /**
     * Kiểm tra hash của block có đáp ứng mục tiêu độ khó PoW (số lượng ký tự '0' ở đầu) hay không.
     */
    public static boolean meetsDifficultyTarget(Block block) {
        if (block == null || block.getHash() == null || block.getDifficulty() <= 0) {
            return false;
        }
        String expectedTarget = "0".repeat(block.getDifficulty());
        return block.getHash().startsWith(expectedTarget);
    }

    /**
     * Kiểm tra timestamp không âm, không lùi so với block trước và không vượt quá biên tương lai cho phép.
     */
    public static boolean isTimestampValid(long timestamp, long minTimestamp, long maxAllowedTimestamp) {
        return timestamp >= 0 && timestamp >= minTimestamp && timestamp <= maxAllowedTimestamp;
    }
}
