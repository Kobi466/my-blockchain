package dev.myblockchain.network.protocol;

import java.util.EnumMap;
import java.util.Map;

import dev.myblockchain.network.connection.ConnectionState;
import dev.myblockchain.network.connection.PeerConnection;
import dev.myblockchain.network.message.Message;
import dev.myblockchain.network.message.MessageType;

public class MessageDispatcher {
    private final Map<MessageType, MessageHandler> handlers = new EnumMap<>(MessageType.class);

    public void registerHandler(MessageType messageType, MessageHandler handler) {
        handlers.put(messageType, handler);
    }

    public void dispatch(PeerConnection peer, Message message) {
        if (peer == null || message == null) {
            return;
        }
        if (peer.getState() != ConnectionState.ACTIVE &&
                message.getType() != MessageType.HANDSHAKE &&
                message.getType() != MessageType.HANDSHAKE_ACK
            ) {
                System.err.println("Rejected message " + message.getType() + " from non-active peer: " + peer.getRemoteAddress());
                return;
        }
        MessageHandler handler = handlers.get(message.getType());
        if (handler != null) {
            try{
                handler.handle(peer, message);
            } catch (Exception e) {
                System.err.println("Error handling message " + message.getType() + " from peer " + peer.getRemoteAddress() + ": " + e.getMessage());
            }
        } else {
            System.out.println("Unhandled message type: " + message.getType());
        }

    }
}
