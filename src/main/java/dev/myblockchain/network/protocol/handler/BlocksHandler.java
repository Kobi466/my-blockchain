package dev.myblockchain.network.protocol.handler;

import java.io.IOException;
import java.util.List;
import java.util.Objects;

import dev.myblockchain.core.Block;
import dev.myblockchain.core.Blockchain;
import dev.myblockchain.core.Mempool;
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
            
            if (newBlocks.isEmpty()||newBlocks == null) {
                return;
            }
            // noi tiep vao chuoi hien tai
            if (newBlocks.get(0).getIndex()==this.blockchain.getLatestBlock().getIndex()+1) {
                int addedCount = 0;
                for(Block block : newBlocks){
                    boolean added = this.blockchain.addMinedBlock(block);
                    if (added) {
                        this.mempool.removeTransactions(block.getTransactions());
                        addedCount++;
                    } else {
                        System.err.println("Failed to append synced block #" + block.getIndex());
                        break;
                    }
                }
                // Tiep tuc dong bo neu con block o peer (pagination)
                if (addedCount > 0 && (newBlocks.size() >= 100 || (peer.getRemotePeerInfo() != null && this.blockchain.getSize() < peer.getRemotePeerInfo().chainHeight()))) {
                    try {
                        peer.send(new Message(
                            MessageType.GET_BLOCKS,
                            Message.generateRequestId(),
                            MessageSerializer.serializePayload(new GetBlocksPayload(this.blockchain.getSize(), 100))
                        ));
                    } catch (IOException e) {
                        System.err.println("Failed to request next batch of blocks: " + e.getMessage());
                    }
                }
            } 
            // reorg
            else if (newBlocks.get(0).getIndex()==0 && newBlocks.size() > this.blockchain.getSize()){
                boolean replaced = this.blockchain.replaceChain(newBlocks);
                if (replaced) {
                    for (Block b : newBlocks){
                        this.mempool.removeTransactions(b.getTransactions());
                    }
                    System.out.println("Chain replaced successfully. New height: " + blockchain.getSize());
                }
            }
        } catch (IOException e) {
            System.err.println("Failed to handle BLOCKS from " + peer.getRemoteAddress() + ": " + e.getMessage());
        }
    }
    
}
