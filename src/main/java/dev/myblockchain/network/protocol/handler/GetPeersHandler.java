package dev.myblockchain.network.protocol.handler;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import dev.myblockchain.network.connection.PeerConnection;
import dev.myblockchain.network.message.Message;
import dev.myblockchain.network.message.MessageSerializer;
import dev.myblockchain.network.message.MessageType;
import dev.myblockchain.network.message.payload.PeerInfo;
import dev.myblockchain.network.message.payload.PeersPayload;
import dev.myblockchain.network.peer.PeerManager;
import dev.myblockchain.network.protocol.MessageHandler;

public class GetPeersHandler implements MessageHandler{
    private final PeerManager peerManager;

    public GetPeersHandler(PeerManager peerManager) {
        this.peerManager = Objects.requireNonNull(peerManager, "peerManager cannot be null");
    }

    @Override
    public void handle(PeerConnection peer, Message message) {
        if (message.getType() != MessageType.GET_PEERS) {
            return;
        }
        
        try {
            List<PeerInfo> peerList = new ArrayList<>();
        for (Map.Entry<String, PeerConnection> entry : peerManager.getActivePeers().entrySet()) {
            String peerId = entry.getKey();
            PeerConnection conn = entry.getValue();

            if (peer.getRemotePeerInfo()!=null&&peerId.equals(peer.getRemotePeerInfo().nodeId())) {
                continue;
            }
            if (conn.getRemotePeerInfo()!=null) {
                String host = conn.getRemotePeerInfo().publicHost();
                if (host == null || host.isBlank()) {
                    host = conn.getHost();
                }
                int port = conn.getRemotePeerInfo().listenPort();
                if (host != null && !host.isBlank() && port > 0) {
                    peerList.add(new PeerInfo(peerId, host, port));
                }
            }
        }
        PeersPayload payload = new PeersPayload(peerList);
            peer.send(
                new Message(
                    MessageType.PEERS,
                    message.getRequestId(),
                    MessageSerializer.serializePayload(payload)
                )
            );
        } catch (IOException e) {
             System.err.println("Failed to handle GET_PEERS from " + peer.getRemoteAddress() + ": " + e.getMessage());
        }
    } 
}
