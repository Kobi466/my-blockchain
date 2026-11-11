package dev.myblockchain.network.protocol;

import dev.myblockchain.network.connection.PeerConnection;
import dev.myblockchain.network.message.Message;

@FunctionalInterface
public interface MessageHandler {
    /**
     * Xử lý một bản tin nhận được từ một PeerConnection.
     * 
     * @param peer Kết nối PeerConnection từ đó bản tin được nhận.
     * @param message Bản tin nhận được cần được xử lý.
     */
    void handle(PeerConnection peer, Message message);
}
