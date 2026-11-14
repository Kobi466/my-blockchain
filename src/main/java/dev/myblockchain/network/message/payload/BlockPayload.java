package dev.myblockchain.network.message.payload;

import com.fasterxml.jackson.annotation.JsonProperty;
import dev.myblockchain.core.Block;
import dev.myblockchain.core.Transaction;

import java.util.Collections;
import java.util.List;

public record BlockPayload(
        @JsonProperty("index") int index,
        @JsonProperty("timestamp") long timestamp,
        @JsonProperty("previousHash") String previousHash,
        @JsonProperty("transactions") List<TransactionPayload> transactions,
        @JsonProperty("nonce") long nonce,
        @JsonProperty("difficulty") int difficulty,
        @JsonProperty("hash") String hash
) {
    public static BlockPayload fromBlock(Block block) {
        List<TransactionPayload> txPayloads = block.getTransactions().stream()
                .map(TransactionPayload::fromTransaction)
                .toList();
        return new BlockPayload(
                block.getIndex(),
                block.getTimestamp(),
                block.getPreviousHash(),
                txPayloads,
                block.getNonce(),
                block.getDifficulty(),
                block.getHash()
        );
    }

    public Block toBlock() {
        List<Transaction> txList = (transactions == null)
                ? Collections.emptyList()
                : transactions.stream().map(TransactionPayload::toTransaction).toList();
        return new Block(index, timestamp, previousHash, txList, nonce, difficulty);
    }
}
