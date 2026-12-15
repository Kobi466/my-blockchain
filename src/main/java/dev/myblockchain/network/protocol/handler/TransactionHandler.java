package dev.myblockchain.network.protocol.handler;

import java.io.IOException;
import java.util.Objects;

import dev.myblockchain.core.Mempool;
import dev.myblockchain.network.connection.PeerConnection;
import dev.myblockchain.network.message.Message;
import dev.myblockchain.network.message.MessageSerializer;
import dev.myblockchain.network.message.MessageType;
import dev.myblockchain.network.message.payload.TransactionPayload;
import dev.myblockchain.network.peer.PeerManager;
import dev.myblockchain.network.protocol.MessageHandler;

public class TransactionHandler implements MessageHandler{
    private final Mempool mempool;
    private final PeerManager peerManager;

    public TransactionHandler(Mempool mempool, PeerManager peerManager) {
        this.mempool = Objects.requireNonNull(mempool, "mempool cannot be null");
        this.peerManager = Objects.requireNonNull(peerManager, "peerManager cannot be null");
    }

    @Override
    public void handle(PeerConnection peer, Message message) {
        if (message.getType()!=MessageType.TRANSACTION) {
            return;
        }

        try {
            TransactionPayload payload = MessageSerializer.deserializePayload(message.getPayload(), TransactionPayload.class);
            var transaction = payload.toTransaction();
            if (transaction.isCoinbase()) {
                System.err.println("[P2P] Từ chối Tx Coinbase gửi qua TRANSACTION message: " + transaction.getTxId());
                return;
            }
            if (!transaction.isSignatureValid()) {
                return;
            }
            boolean added;
            synchronized (this.mempool) {
                if (this.mempool.contains(transaction.getTxId()) || this.peerManager.getBlockchain().isTransactionOnChain(transaction.getTxId())) {
                    return;
                }
                long onChain = this.peerManager.getBlockchain().getBalance(transaction.getFrom());
                long pending = this.mempool.getPendingOutgoing(transaction.getFrom());
                long available = onChain - pending;
                if (available < transaction.getAmount()) {
                    System.err.println("[P2P Solvency Filter] Từ chối Tx " + transaction.getTxId()
                            + ": Người gửi không đủ số dư khả dụng (onChain=" + onChain
                            + ", pending=" + pending + ", available=" + available
                            + ", amount=" + transaction.getAmount() + ")");
                    return;
                }
                added = this.mempool.addTransaction(transaction);
            }
            if (added) {
                this.peerManager.broadcast(message, peer);
            }
        } catch (IllegalStateException e) {
            System.err.println("Mempool full, dropping TRANSACTION from " + peer.getRemoteAddress() + ": " + e.getMessage());
        } catch (IOException e) {
            System.err.println("Failed to handle TRANSACTION from " + peer.getRemoteAddress() + ": " + e.getMessage());
        }

    }
    
}
