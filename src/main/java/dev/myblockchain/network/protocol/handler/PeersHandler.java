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
    private static final int MAX_PEERS_PER_MESSAGE = 50;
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
            int processed = 0;
            for(PeerInfo info : payload.peers()){
                if (info == null) continue;
                if (++processed > MAX_PEERS_PER_MESSAGE) break;
                if (info.port() <= 0 || info.port() > 65535) continue;
                if (info.host() == null || info.host().isBlank()) continue;
                if (info.nodeId().equals(peerManager.getNodeId())) continue;
                if (("localhost".equalsIgnoreCase(info.host()) || "127.0.0.1".equals(info.host()))
                        && info.port() == peerManager.getActualPort()) {
                    continue;
                }
                peerManager.addKnownPeer(info.host(), info.port());
                if (peerManager.getActivePeers().containsKey(info.nodeId())) {
                    continue;
                }
                if (peerManager.getActivePeers().size() >= PeerManager.MAX_ACTIVE_PEERS) {
                    continue;
                }
                Thread connectThread = new Thread(()->{
                        try{
                            this.peerManager.connectTo(info.host(), info.port());
                            System.out.println("Partial Mesh: Discovered and connecting to peer: " + info.nodeId() + "@" + info.host() + ":" + info.port());
                        }catch(IOException e){
                            System.err.println("Could not connect to discovered peer " + info.nodeId() + ": " + e.getMessage());
                        }
                    }
                    , "peer-discovery-"+info.nodeId()
                );
                connectThread.setDaemon(true);
                connectThread.start();
            }
        } catch (IOException e) {
            System.err.println("Failed to handle PEERS from " + peer.getRemoteAddress() + ": " + e.getMessage());
        }
    }
    
}
