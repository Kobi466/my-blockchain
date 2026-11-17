package dev.myblockchain.network.message.payload;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.Objects;

/**
 * Payload phản hồi trong bản tin HANDSHAKE_ACK xác nhận chấp thuận hoặc từ chối kết nối.
 *
 * @param status Trạng thái phản hồi ("SUCCESS" hoặc "REJECTED")
 * @param message Thông điệp mô tả chi tiết (ví dụ: "Handshake accepted" hoặc lý do từ chối)
 * @param chainHeight Chiều cao chuỗi hiện tại của node phản hồi
 * @param latestBlockHash Mã hash của block mới nhất của node phản hồi
 */
public record HandshakeAckPayload(
        @JsonProperty("status") String status,
        @JsonProperty("message") String message,
        @JsonProperty("nodeId") String nodeId,
        @JsonProperty("chainHeight") int chainHeight,
        @JsonProperty("latestBlockHash") String latestBlockHash
) {
    public static final String STATUS_SUCCESS = "SUCCESS";
    public static final String STATUS_REJECTED = "REJECTED";

    public HandshakeAckPayload {
        Objects.requireNonNull(status, "status cannot be null");
        Objects.requireNonNull(nodeId, "nodeId cannot be null");
        Objects.requireNonNull(latestBlockHash, "latestBlockHash cannot be null");
        message = message != null ? message : "";
        if (chainHeight < 0) {
            throw new IllegalArgumentException("chainHeight cannot be negative");
        }
    }

    @JsonIgnore 
    public boolean isSuccess() {
        return STATUS_SUCCESS.equalsIgnoreCase(status);
    }
}