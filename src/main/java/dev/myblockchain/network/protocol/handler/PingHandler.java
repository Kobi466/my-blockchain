package dev.myblockchain.network.protocol.handler;

import java.io.IOException;

import dev.myblockchain.network.connection.PeerConnection;
import dev.myblockchain.network.message.Message;
import dev.myblockchain.network.message.MessageSerializer;
import dev.myblockchain.network.message.MessageType;
import dev.myblockchain.network.message.payload.PongPayload;
import dev.myblockchain.network.protocol.MessageHandler;

public class PingHandler implements MessageHandler{

    @Override
    public void handle(PeerConnection peer, Message message) {
        if (message.getType() != MessageType.PING) {
            return;
        }

        try {
            String pongPayload = MessageSerializer.serializePayload(new PongPayload());
            Message replyMessage = new Message(MessageType.PONG, message.getRequestId(), pongPayload);
            peer.send(replyMessage);
        } catch (IOException e) {
            System.err.println("Failed to send PONG to " + peer.getRemoteAddress() + ": " + e.getMessage());
        }
        
    }
    
}
