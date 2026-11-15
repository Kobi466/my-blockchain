package dev.myblockchain.network.message.payload;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.Collections;
import java.util.List;

public record PeersPayload(
        @JsonProperty("peers") List<PeerInfo> peers
) {
    public PeersPayload {
        peers = (peers == null) ? Collections.emptyList() : List.copyOf(peers);
    }
}