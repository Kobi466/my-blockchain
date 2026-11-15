package dev.myblockchain.network.protocol.handler;

import dev.myblockchain.network.connection.PeerConnection;
import dev.myblockchain.network.message.Message;
import dev.myblockchain.network.message.MessageType;
import dev.myblockchain.network.protocol.MessageHandler;

public class PongHandler implements MessageHandler{

    @Override
    public void handle(PeerConnection peer, Message message) {
        if (message.getType()==MessageType.PONG) {
            peer.touch();
        }
    }
    
}
