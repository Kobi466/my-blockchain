package dev.myblockchain.network.protocol.handler;

import java.io.IOException;
import java.util.List;
import java.util.Objects;

import dev.myblockchain.core.Block;
import dev.myblockchain.core.Blockchain;
import dev.myblockchain.core.Mempool;
import dev.myblockchain.core.Transaction;
import dev.myblockchain.network.connection.PeerConnection;
import dev.myblockchain.network.message.Message;
import dev.myblockchain.network.message.MessageSerializer;
import dev.myblockchain.network.message.MessageType;
import dev.myblockchain.network.message.payload.BlocksPayload;
import dev.myblockchain.network.message.payload.GetBlocksPayload;
import dev.myblockchain.network.protocol.MessageHandler;

public class BlocksHandler implements  MessageHandler{

    private final Blockchain blockchain;
    private final Mempool mempool;

    public BlocksHandler(Blockchain blockchain, Mempool mempool) {
        this.blockchain = Objects.requireNonNull(blockchain, "blockchain cannot be null");
        this.mempool = Objects.requireNonNull(mempool, "mempool cannot be null");
    }

    @Override
    public void handle(PeerConnection peer, Message message) {
        if (message.getType()!=MessageType.BLOCKS) {
            return;
        }

        try {
            BlocksPayload payload = MessageSerializer.deserializePayload(message.getPayload(), BlocksPayload.class);
            List<Block> newBlocks = payload.toBlocks();
            
            if (newBlocks == null || newBlocks.isEmpty()) {
                return;
            }
            //noi thang vao nhanh hien tai
            if (newBlocks.get(0).getIndex() == this.blockchain.getLatestBlock().getIndex() + 1) {
                int addedCount = 0;
                boolean forkDetected = false;
                for (Block block : newBlocks) {
                    boolean added = this.blockchain.addMinedBlock(block);
                    if (added) {
                        this.mempool.removeTransactions(block.getTransactions());
                        addedCount++;
                    } else {
                        Block currentLatest = this.blockchain.getLatestBlock();
                        if (block != null && block.getIndex() == currentLatest.getIndex() + 1
                                && !Objects.equals(block.getPreviousHash(), currentLatest.getHash())) {
                            forkDetected = true;
                        } else {
                            System.err.println("Failed to append synced block #" + (block != null ? block.getIndex() : -1));
                        }
                        break;
                    }
                }
                if (forkDetected) {
                    sendGetBlocks(peer, 0);
                    return;
                }
                // Tiếp tục đồng bộ nếu còn block ở peer (pagination)
                if (addedCount > 0 && (newBlocks.size() >= GetBlocksPayload.DEFAULT_MAX_COUNT
                        || (peer.getRemotePeerInfo() != null && this.blockchain.getSize() < peer.getRemotePeerInfo().chainHeight()))) {
                    sendGetBlocks(peer, this.blockchain.getSize());
                }
            }
            //reorg
            else if (newBlocks.get(0).getIndex() == 0) {
                List<Block> oldChain = this.blockchain.getChain();
                boolean replaced = this.blockchain.replaceChain(newBlocks);
                if (replaced) {
                    for (Block b : newBlocks) {
                        this.mempool.removeTransactions(b.getTransactions());
                    }
                    for (Block oldBlock : oldChain) {
                        for (Transaction tx : oldBlock.getTransactions()) {
                            if (!tx.isCoinbase() && !this.blockchain.isTransactionOnChain(tx.getTxId())) {
                                try {
                                    this.mempool.addTransaction(tx);
                                } catch (IllegalStateException ignored) {
                                }
                            }
                        }
                    }
                    System.out.println("Chain replaced successfully (Reorg). New height: " + blockchain.getSize());
                }
            }
        } catch (IOException e) {
            System.err.println("Failed to handle BLOCKS from " + peer.getRemoteAddress() + ": " + e.getMessage());
        }
    }

    private void sendGetBlocks(PeerConnection peer, int fromIndex) {
        try {
            peer.send(new Message(
                    MessageType.GET_BLOCKS,
                    Message.generateRequestId(),
                    MessageSerializer.serializePayload(new GetBlocksPayload(fromIndex, GetBlocksPayload.DEFAULT_MAX_COUNT))
            ));
        } catch (IOException e) {
            System.err.println("Failed to request blocks (fromIndex=" + fromIndex + "): " + e.getMessage());
        }
    }
    
}
