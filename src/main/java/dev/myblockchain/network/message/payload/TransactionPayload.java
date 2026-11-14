package dev.myblockchain.network.message.payload;

import com.fasterxml.jackson.annotation.JsonProperty;
import dev.myblockchain.core.Transaction;

public record TransactionPayload(
        @JsonProperty("from") String from,
        @JsonProperty("to") String to,
        @JsonProperty("amount") long amount,
        @JsonProperty("timestamp") long timestamp,
        @JsonProperty("senderPublicKey") String senderPublicKey,
        @JsonProperty("signature") String signature
) {
    public static TransactionPayload fromTransaction(Transaction tx) {
        return new TransactionPayload(
                tx.getFrom(),
                tx.getTo(),
                tx.getAmount(),
                tx.getTimestamp(),
                tx.getSenderPublicKey(),
                tx.getSignature()
        );
    }

    public Transaction toTransaction() {
        return new Transaction(from, to, amount, timestamp, senderPublicKey, signature);
    }
}
