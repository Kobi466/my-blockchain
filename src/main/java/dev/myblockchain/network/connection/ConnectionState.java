package dev.myblockchain.network.connection;

/**
 * Máy trạng thái của một kết nối Socket P2P giữa hai Node.
 */
public enum ConnectionState {
    DISCONNECTED, // Chưa kết nối hoặc đã đóng hoàn toàn
    CONNECTING,   // Đang trong tiến trình mở Socket TCP
    CONNECTED,    // Socket TCP đã mở thành công nhưng CHƯA chào hỏi
    HANDSHAKING,  // Đang trao đổi bản tin HANDSHAKE / HANDSHAKE_ACK
    ACTIVE,       // Bắt tay thành công, được phép truyền nhận Transaction/Block
    CLOSING       // Đang trong tiến trình ngắt kết nối
}