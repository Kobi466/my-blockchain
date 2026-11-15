package dev.myblockchain.network.message.payload;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.Objects;

public record PeerInfo(
        @JsonProperty("nodeId") String nodeId,
        @JsonProperty("host") String host,
        @JsonProperty("port") int port
) {
    public PeerInfo {
        Objects.requireNonNull(nodeId, "nodeId cannot be null");
        Objects.requireNonNull(host, "host cannot be null");
        if (port <= 0 || port > 65535) {
            throw new IllegalArgumentException("Invalid port: " + port);
        }
    }
}