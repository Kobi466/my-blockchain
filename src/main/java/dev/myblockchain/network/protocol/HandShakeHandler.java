package dev.myblockchain.network.protocol;

import java.io.IOException;
import java.util.Objects;

import dev.myblockchain.core.Blockchain;
import dev.myblockchain.network.connection.ConnectionState;
import dev.myblockchain.network.connection.PeerConnection;
import dev.myblockchain.network.message.Message;
import dev.myblockchain.network.message.MessageSerializer;
import dev.myblockchain.network.message.MessageType;
import dev.myblockchain.network.message.payload.HandshakeAckPayload;
import dev.myblockchain.network.message.payload.HandshakePayload;
import dev.myblockchain.network.peer.PeerManager;

public class HandShakeHandler implements MessageHandler {
    private final String localNodeId;
    private final int localListenPort;
    private final Blockchain blockchain;
    private final PeerManager peerManager;

    public HandShakeHandler(String localNodeId, int localListenPort, Blockchain blockchain, PeerManager peerManager) {
        this.localNodeId = Objects.requireNonNull(localNodeId, "localNodeId cannot be null");
        this.localListenPort = localListenPort;
        this.blockchain = Objects.requireNonNull(blockchain, "blockchain cannot be null");
        this.peerManager = Objects.requireNonNull(peerManager, "peerManager cannot be null");
    }

    @Override
    public void handle(PeerConnection peer, Message message) {
        switch (message.getType()) {
            case HANDSHAKE:
                handleHandshake(peer, message);
                break;
            case HANDSHAKE_ACK:
                handleHandshakeAck(peer, message);
                break;
            default:
                System.err.println("Received unexpected message type: " + message.getType());
        }
    }

    private void handleHandshake(PeerConnection peer, Message message) {
        // Handle the handshake message
        try {
            HandshakePayload payload = MessageSerializer.deserializePayload(message.getPayload(), HandshakePayload.class);
            // validate yourself
            if (payload.nodeId().equals(localNodeId)) {
                System.err.println("Received handshake from self, rejecting connection.");
                sendAck(peer, message.getRequestId(), HandshakeAckPayload.STATUS_REJECTED, "Cannot connect to self");
                peer.close();
                return;
            }

            peer.setRemotePeerInfo(payload);
            peer.setState(ConnectionState.ACTIVE);
            peerManager.registerActivePeer(payload.nodeId(), peer);
            sendAck(peer, message.getRequestId(), HandshakeAckPayload.STATUS_SUCCESS, "Handshake successful");
            System.out.println("Handshake completed with peer: " + payload.nodeId() + " (Height: " + payload.chainHeight() + ")");
        } catch (IOException e) {
            System.err.println("Failed to handle HANDSHAKE: " + e.getMessage());
            peer.close();
        }
    }

    private void handleHandshakeAck(PeerConnection peer, Message message) {
        // Handle the handshake acknowledgment message
        try {
            HandshakeAckPayload payloadAck = MessageSerializer.deserializePayload(message.getPayload(), HandshakeAckPayload.class);
            if (payloadAck.isSuccess()){
                peer.setState(ConnectionState.ACTIVE);
                HandshakePayload peerInfo = new HandshakePayload(
                    payloadAck.nodeId(),
                    peer.getRemotePeerInfo() != null ? peer.getRemotePeerInfo().listenPort() : 0,
                    payloadAck.chainHeight(),
                    payloadAck.latestBlockHash()
                );
                peer.setRemotePeerInfo(peerInfo);
                peerManager.registerActivePeer(payloadAck.nodeId(), peer);
                System.out.println("Received HANDSHAKE_ACK SUCCESS from " + payloadAck.nodeId());
            } else {
                System.err.println("Handshake rejected by peer: " + payloadAck.message());
                peer.close();
            }
        } catch (IOException e) {
            System.err.println("Failed to handle HANDSHAKE_ACK: " + e.getMessage());
            peer.close();
        }
    }

    private void sendAck(PeerConnection peer, String requestId, String status, String messageText) throws IOException {
        // Send a handshake acknowledgment message back to the peer
        var ackPayload = new HandshakeAckPayload(
                status,
                messageText,
                localNodeId,
                blockchain.getSize(),
                blockchain.getLatestBlock().getHash()
        );
        String payload = MessageSerializer.serializePayload(ackPayload);
        Message ackMessage = new Message(
            MessageType.HANDSHAKE_ACK,
            requestId,
            payload
        );
        peer.send(ackMessage);
    }
}