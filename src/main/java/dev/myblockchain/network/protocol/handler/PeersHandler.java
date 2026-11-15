package dev.myblockchain.network.protocol.handler;

import java.io.IOException;
import java.util.Objects;

import dev.myblockchain.network.connection.PeerConnection;
import dev.myblockchain.network.message.Message;
import dev.myblockchain.network.message.MessageSerializer;
import dev.myblockchain.network.message.MessageType;
import dev.myblockchain.network.message.payload.PeerInfo;
import dev.myblockchain.network.message.payload.PeersPayload;
import dev.myblockchain.network.peer.PeerManager;
import dev.myblockchain.network.protocol.MessageHandler;

public class PeersHandler implements MessageHandler{
    private final PeerManager peerManager;

    public PeersHandler(PeerManager peerManager) {
        this.peerManager = Objects.requireNonNull(peerManager, "peerManager cannot be null");
    }
    @Override
    public void handle(PeerConnection peer, Message message) {
        if (message.getType() != MessageType.PEERS) {
            return;
        }

        try {
            PeersPayload payload = MessageSerializer.deserializePayload(message.getPayload(), PeersPayload.class);
            if (payload==null || payload.peers()==null) {
                return;
            }
            for(PeerInfo info : payload.peers()){
                if (info == null) continue;
                if (info.nodeId().equals(peerManager.getNodeId())) continue;
                if (("localhost".equals(info.host()) || "127.0.0.1".equals(info.host()))
                        && info.port() == peerManager.getActualPort()) {
                    continue;
                }
                if (peerManager.getActivePeers().containsKey(info.nodeId())) {
                    continue;
                }
                try {
                    peerManager.connectTo(info.host(), info.port());
                    System.out.println("Discovered and connecting to peer: " + info.nodeId() + "@" + info.host() + ":" + info.port());
                } catch (IOException e) {
                    System.err.println("Could not connect to discovered peer " + info.nodeId() + ": " + e.getMessage());
                }
            }
        } catch (IOException e) {
            System.err.println("Failed to handle PEERS from " + peer.getRemoteAddress() + ": " + e.getMessage());
        }
    }
    
}
