package dev.myblockchain.network.message.payload;

import com.fasterxml.jackson.annotation.JsonProperty;
import dev.myblockchain.core.Block;

import java.util.Collections;
import java.util.List;
import java.util.Objects;


public record BlocksPayload(
        @JsonProperty("blocks") List<BlockPayload> blocks
) {
    public BlocksPayload {
        blocks = (blocks == null) ? Collections.emptyList() : List.copyOf(blocks);
    }

    public static BlocksPayload fromBlocks(List<Block> blockList) {
        if (blockList == null || blockList.isEmpty()) {
            return new BlocksPayload(Collections.emptyList());
        }
        List<BlockPayload> payloads = blockList.stream()
                .filter(Objects::nonNull)
                .map(BlockPayload::fromBlock)
                .toList();
        return new BlocksPayload(payloads);
    }

    public List<Block> toBlocks() {
        if (blocks == null || blocks.isEmpty()) {
            return Collections.emptyList();
        }
        return blocks.stream()
                .filter(Objects::nonNull)
                .map(BlockPayload::toBlock)
                .toList();
    }
}
