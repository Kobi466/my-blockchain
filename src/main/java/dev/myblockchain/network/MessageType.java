package dev.myblockchain.network;

public enum MessageType {
    HELLO,
    HELLO_ACK,

    GET_PEERS,
    PEERS,

    PING,
    PONG,

    TRANSACTION,
    BLOCK,

    GET_BLOCKS,
    BLOCKS,
}
