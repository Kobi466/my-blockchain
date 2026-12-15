package dev.myblockchain.network.protocol.handler;

import java.io.IOException;
import java.util.List;
import java.util.Objects;

import dev.myblockchain.core.Block;
import dev.myblockchain.core.Blockchain;
import dev.myblockchain.network.connection.PeerConnection;
import dev.myblockchain.network.message.Message;
import dev.myblockchain.network.message.MessageSerializer;
import dev.myblockchain.network.message.MessageType;
import dev.myblockchain.network.message.payload.BlocksPayload;
import dev.myblockchain.network.message.payload.GetBlocksPayload;
import dev.myblockchain.network.protocol.MessageHandler;

public class GetBlocksHandler implements MessageHandler{
    private final Blockchain blockchain;
    
    public GetBlocksHandler(Blockchain blockchain) {
        this.blockchain = Objects.requireNonNull(blockchain, "blockchain cannot be null");
    }

    @Override
    public void handle(PeerConnection peer, Message message) {
        if (message.getType() != MessageType.GET_BLOCKS) {
            return;
        }

        try {
            GetBlocksPayload payload = MessageSerializer.deserializePayload(message.getPayload(), GetBlocksPayload.class);
            int safeMaxCount = Math.min(payload.maxCount(), GetBlocksPayload.DEFAULT_MAX_COUNT);
            List<Block> blocks = this.blockchain.getBlocksFrom(payload.fromIndex(), safeMaxCount);
            BlocksPayload blocksPayload = BlocksPayload.fromBlocks(blocks);
            String payloadMessage = MessageSerializer.serializePayload(blocksPayload);
            Message replyMessage = new Message(MessageType.BLOCKS, message.getRequestId(), payloadMessage);
            peer.send(replyMessage);
        } catch (IOException | IllegalArgumentException e) {
            System.err.println("Failed to handle GET_BLOCKS from " + peer.getRemoteAddress() + ": " + e.getMessage());
        }
    }
}
