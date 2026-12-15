package dev.myblockchain.network.protocol.handler;

import dev.myblockchain.core.Block;
import dev.myblockchain.core.Blockchain;
import dev.myblockchain.core.Mempool;
import dev.myblockchain.network.connection.PeerConnection;
import dev.myblockchain.network.message.Message;
import dev.myblockchain.network.message.MessageSerializer;
import dev.myblockchain.network.message.MessageType;
import dev.myblockchain.network.message.payload.BlockPayload;
import dev.myblockchain.network.message.payload.GetBlocksPayload;
import dev.myblockchain.network.peer.PeerManager;
import dev.myblockchain.network.protocol.MessageHandler;

import java.util.Objects;

public class BlockHandler implements MessageHandler {
    private final Blockchain blockchain;
    private final Mempool mempool;
    private final PeerManager peerManager;

    public BlockHandler(Blockchain blockchain, Mempool mempool, PeerManager peerManager) {
        this.blockchain = Objects.requireNonNull(blockchain, "blockchain cannot be null");
        this.mempool = Objects.requireNonNull(mempool, "mempool cannot be null");
        this.peerManager = Objects.requireNonNull(peerManager, "peerManager cannot be null");
    }

    @Override
    public void handle(PeerConnection peer, Message message) {
        if (message.getType() != MessageType.BLOCK) {
            return;
        }

        try {
            BlockPayload payload = MessageSerializer.deserializePayload(
                    message.getPayload(), BlockPayload.class);
            var block = payload.toBlock();

            Block latest = blockchain.getLatestBlock();
            if (block.getIndex() <= latest.getIndex()) {
                return;
            }

            boolean accepted = blockchain.addMinedBlock(block);
            if (accepted) {
                mempool.removeTransactions(block.getTransactions());
                peerManager.broadcast(message, peer);
            } else if (block.getIndex() > latest.getIndex() + 1) {
                // Thiếu block trung gian thì tiếp tục đồng bộ nối tiếp từ vị trí hiện tại
                requestBlocks(peer, blockchain.getSize());
            } else if (!block.getPreviousHash().equals(latest.getHash())) {
                // Cùng chiều cao kế tiếp nhưng lệch previousHash => phát hiện fork, xin từ gốc để Reorg
                requestBlocks(peer, 0);
            }
        } catch (Exception e) {
            System.err.println("Failed to handle BLOCK from " + peer.getRemoteAddress() + ": " + e.getMessage());
        }
    }

    private void requestBlocks(PeerConnection peer, int fromIndex) {
        try {
            GetBlocksPayload reqPayload = new GetBlocksPayload(fromIndex, GetBlocksPayload.DEFAULT_MAX_COUNT);
            String payloadJson = MessageSerializer.serializePayload(reqPayload);
            peer.send(new Message(MessageType.GET_BLOCKS, Message.generateRequestId(), payloadJson));
        } catch (Exception e) {
            System.err.println("Failed to request sync blocks from " + peer.getRemoteAddress() + ": " + e.getMessage());
        }
    }
}
