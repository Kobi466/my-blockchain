package dev.myblockchain.network.peer;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.Objects;

/**
 * Bản ghi thông tin Peer dùng để lưu trữ danh bạ bền vững vào tệp peers.json.
 */
public record PeerRecord(
        @JsonProperty("nodeId") String nodeId,
        @JsonProperty("host") String host,
        @JsonProperty("port") int port,
        @JsonProperty("lastSeen") long lastSeen
) {
    public PeerRecord {
        Objects.requireNonNull(nodeId, "nodeId cannot be null");
        Objects.requireNonNull(host, "host cannot be null");
        if (port <= 0 || port > 65535) {
            throw new IllegalArgumentException("Port must be between 1 and 65535: " + port);
        }
    }
}
