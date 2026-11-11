package dev.myblockchain.network.message;


public enum MessageType {
    // 1. Handshake
    HANDSHAKE,
    HANDSHAKE_ACK,

    // 2. Peer Discovery
    GET_PEERS,
    PEERS,

    // 3. Heartbeat
    PING,
    PONG,

    // 4. Gossip
    TRANSACTION,
    BLOCK,

    // 5. Chain Synchronization
    GET_BLOCKS,
    BLOCKS
}