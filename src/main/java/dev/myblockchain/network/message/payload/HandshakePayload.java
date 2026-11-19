package dev.myblockchain.network.message.payload;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.Objects;

/**
 * Payload chứa thông số của node gửi đi trong bản tin HANDSHAKE mở màn.
 *
 * @param nodeId Định danh duy nhất của node (ví dụ: "node-1" hoặc "127.0.0.1:8001")
 * @param publicHost Địa chỉ Public IP hoặc Hostname công khai (từ UPnP hoặc VPS); null nếu chạy sau NAT kín
 * @param listenPort Cổng TCP ServerSocket mà node này đang mở để nhận kết nối từ peer khác
 * @param chainHeight Chiều cao chuỗi hiện tại của node (số lượng block hiện có)
 * @param latestBlockHash Mã hash của block mới nhất trên chuỗi
 */
public record HandshakePayload(
        @JsonProperty("nodeId") String nodeId,
        @JsonProperty("publicHost") String publicHost,
        @JsonProperty("listenPort") int listenPort,
        @JsonProperty("chainHeight") int chainHeight,
        @JsonProperty("latestBlockHash") String latestBlockHash
) {
    public HandshakePayload(String nodeId, int listenPort, int chainHeight, String latestBlockHash) {
        this(nodeId, null, listenPort, chainHeight, latestBlockHash);
    }

    public HandshakePayload {
        Objects.requireNonNull(nodeId, "nodeId cannot be null");
        Objects.requireNonNull(latestBlockHash, "latestBlockHash cannot be null");
        if (listenPort <= 0 || listenPort > 65535) {
            throw new IllegalArgumentException("Invalid listen port: " + listenPort);
        }
        if (chainHeight < 0) {
            throw new IllegalArgumentException("chainHeight cannot be negative");
        }
    }
}