package dev.myblockchain.network.protocol.handler;

import java.io.IOException;
import java.util.Objects;

import dev.myblockchain.core.Blockchain;
import dev.myblockchain.network.connection.ConnectionState;
import dev.myblockchain.network.connection.PeerConnection;
import dev.myblockchain.network.message.Message;
import dev.myblockchain.network.message.MessageSerializer;
import dev.myblockchain.network.message.MessageType;
import dev.myblockchain.network.message.payload.GetBlocksPayload;
import dev.myblockchain.network.message.payload.HandshakeAckPayload;
import dev.myblockchain.network.message.payload.HandshakePayload;
import dev.myblockchain.network.peer.PeerManager;
import dev.myblockchain.network.protocol.MessageHandler;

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
        if (peer.getState()==ConnectionState.ACTIVE) {
            System.err.println("Unexpected re-handshake from active peer " + peer.getRemoteAddress());
            peer.close();
            return;
        }
        try {
            HandshakePayload payload = MessageSerializer.deserializePayload(message.getPayload(), HandshakePayload.class);
            // validate yourself
            if (payload.nodeId().equals(localNodeId)) {
                System.err.println("Received handshake from self, rejecting connection.");
                sendAck(peer, message.getRequestId(), HandshakeAckPayload.STATUS_REJECTED, "Cannot connect to self");
                peer.close();
                return;
            }

            if (payload.listenPort() > 0) {
                String hostToRemember = (payload.publicHost() != null && !payload.publicHost().isBlank())
                        ? payload.publicHost()
                        : peer.getRemoteHost();
                peerManager.addKnownPeer(hostToRemember, payload.listenPort());
            }

            if (!peerManager.registerActivePeer(payload.nodeId(), peer)) {
                System.out.println("Rejecting incoming connection from " + payload.nodeId() + ": duplicate nodeId or max active peers reached.");
                sendAck(peer, message.getRequestId(), HandshakeAckPayload.STATUS_REJECTED, "Duplicate nodeId or max active peers reached");
                peer.close();
                return;
            }

            peer.setRemotePeerInfo(payload);
            peer.setState(ConnectionState.ACTIVE);
            sendAck(peer, message.getRequestId(), HandshakeAckPayload.STATUS_SUCCESS, "Handshake successful");
            this.requestBlocksIfNeeded(peer, payload.chainHeight(), payload.latestBlockHash());
            this.peerManager.requestPeers(peer);
            System.out.println("Handshake completed with peer: " + payload.nodeId() + " (Height: " + payload.chainHeight() + ")");
        } catch (Exception e) {
            System.err.println("Failed to handle HANDSHAKE: " + e.getMessage());
            peer.close();
        }
    }

    private void handleHandshakeAck(PeerConnection peer, Message message) {
        // Handle the handshake acknowledgment message
        if (peer.getState() == ConnectionState.ACTIVE) {
            peer.close();
            return;
        }
        try {
            HandshakeAckPayload payloadAck = MessageSerializer.deserializePayload(message.getPayload(), HandshakeAckPayload.class);
            if (payloadAck.isSuccess()){
                if (payloadAck.nodeId().equals(localNodeId)) {
                    System.err.println("Received HANDSHAKE_ACK from self, closing connection.");
                    peer.close();
                    return;
                }
                if (!peerManager.registerActivePeer(payloadAck.nodeId(), peer)) {
                    System.out.println("Closing outbound connection to " + payloadAck.nodeId() + ": duplicate nodeId or max active peers reached.");
                    peer.close();
                    return;
                }
                peer.setState(ConnectionState.ACTIVE);
                int remoteListenPort = peer.getRemotePeerInfo() != null ? peer.getRemotePeerInfo().listenPort() : 0;
                if (remoteListenPort > 0) {
                    peerManager.addKnownPeer(peer.getRemoteHost(), remoteListenPort);
                }
                HandshakePayload peerInfo = new HandshakePayload(
                    payloadAck.nodeId(),
                    remoteListenPort,
                    payloadAck.chainHeight(),
                    payloadAck.latestBlockHash()
                );
                peer.setRemotePeerInfo(peerInfo);
                this.requestBlocksIfNeeded(peer, payloadAck.chainHeight(), payloadAck.latestBlockHash());
                this.peerManager.requestPeers(peer);
                System.out.println("Received HANDSHAKE_ACK SUCCESS from " + payloadAck.nodeId());
            } else {
                System.err.println("Handshake rejected by peer: " + payloadAck.message());
                peer.close();
            }
        } catch (Exception e) {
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
                this.blockchain.getSize(),
                this.blockchain.getLatestBlock().getHash()
        );
        String payload = MessageSerializer.serializePayload(ackPayload);
        Message ackMessage = new Message(
            MessageType.HANDSHAKE_ACK,
            requestId,
            payload
        );
        peer.send(ackMessage);
    }

    private void requestBlocksIfNeeded(PeerConnection peer, int remoteHeight, String remoteLatestHash) {
        int localSize = this.blockchain.getSize();
        String localLatestHash = this.blockchain.getLatestBlock().getHash();
        boolean behind = remoteHeight > localSize;
        boolean sameHeightDifferentTip = remoteHeight == localSize
                && remoteLatestHash != null
                && !remoteLatestHash.equals(localLatestHash);
        if (!behind && !sameHeightDifferentTip) {
            return;
        }
        int fromIndex = behind ? localSize : 0;
        try {
            GetBlocksPayload reqPayload = new GetBlocksPayload(fromIndex, 100);
            String payloadJson = MessageSerializer.serializePayload(reqPayload);
            Message reqMsg = new Message(MessageType.GET_BLOCKS, Message.generateRequestId(), payloadJson);
            peer.send(reqMsg);
            System.out.println("Syncing blocks from " + peer.getRemoteAddress()
                    + " (local=" + localSize + ", remote=" + remoteHeight + ", fromIndex=" + fromIndex + ")");
        } catch (IOException e) {
            System.err.println("Failed to send GET_BLOCKS: " + e.getMessage());
        }
    }
}