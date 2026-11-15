package dev.myblockchain.network.peer;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

import dev.myblockchain.core.Block;
import dev.myblockchain.core.Blockchain;
import dev.myblockchain.core.Mempool;
import dev.myblockchain.core.Transaction;
import dev.myblockchain.network.connection.ConnectionState;
import dev.myblockchain.network.connection.PeerConnection;
import dev.myblockchain.network.message.Message;
import dev.myblockchain.network.message.MessageSerializer;
import dev.myblockchain.network.message.MessageType;
import dev.myblockchain.network.message.payload.BlockPayload;
import dev.myblockchain.network.message.payload.HandshakePayload;
import dev.myblockchain.network.message.payload.PingPayload;
import dev.myblockchain.network.message.payload.TransactionPayload;
import dev.myblockchain.network.protocol.MessageDispatcher;
import dev.myblockchain.network.protocol.handler.BlockHandler;
import dev.myblockchain.network.protocol.handler.BlocksHandler;
import dev.myblockchain.network.protocol.handler.GetBlocksHandler;
import dev.myblockchain.network.protocol.handler.GetPeersHandler;
import dev.myblockchain.network.protocol.handler.HandShakeHandler;
import dev.myblockchain.network.protocol.handler.PeersHandler;
import dev.myblockchain.network.protocol.handler.PingHandler;
import dev.myblockchain.network.protocol.handler.PongHandler;
import dev.myblockchain.network.protocol.handler.TransactionHandler;

/**
 * Trình quản lý mạng ngang hàng của một Node:
 * Mở ServerSocket lắng nghe các kết nối đến, chủ động kết nối tới các peer khác,
 * và quản lý danh bạ các peer đang hoạt động (Active Peers).
 */
public class PeerManager implements AutoCloseable {
    private final String nodeId;
    private final int requestedPort;
    private final Blockchain blockchain;
    private final Mempool mempool;
    private final MessageDispatcher dispatcher;

    private ServerSocket serverSocket;
    private int actualPort;
    private final Map<String, PeerConnection> activePeers = new ConcurrentHashMap<>();
    private final AtomicBoolean running = new AtomicBoolean(false);
    private Thread serverThread;

    public PeerManager(String nodeId, int requestedPort, Blockchain blockchain, Mempool mempool) {
        this.nodeId = Objects.requireNonNull(nodeId, "nodeId cannot be null");
        this.requestedPort = requestedPort;
        this.blockchain = Objects.requireNonNull(blockchain, "blockchain cannot be null");
        this.mempool = Objects.requireNonNull(mempool, "mempool cannot be null");
        this.dispatcher = new MessageDispatcher();

        HandShakeHandler handShakeHandler = new HandShakeHandler(nodeId, requestedPort, blockchain, this);
        this.dispatcher.registerHandler(MessageType.HANDSHAKE, handShakeHandler);
        this.dispatcher.registerHandler(MessageType.HANDSHAKE_ACK, handShakeHandler);

        TransactionHandler txHandler = new TransactionHandler(this.mempool, this);
        this.dispatcher.registerHandler(MessageType.TRANSACTION, txHandler);

        BlockHandler blockHandler = new BlockHandler(this.blockchain, this.mempool, this);
        this.dispatcher.registerHandler(MessageType.BLOCK, blockHandler);

        GetBlocksHandler getBlocksHandler = new GetBlocksHandler(this.blockchain);
        this.dispatcher.registerHandler(MessageType.GET_BLOCKS, getBlocksHandler);

        BlocksHandler blocksHandler = new BlocksHandler(this.blockchain, this.mempool);
        this.dispatcher.registerHandler(MessageType.BLOCKS, blocksHandler);

        PingHandler pingHandler = new PingHandler();
        this.dispatcher.registerHandler(MessageType.PING, pingHandler);

        PongHandler pongHandler = new PongHandler();
        this.dispatcher.registerHandler(MessageType.PONG, pongHandler);

        GetPeersHandler getPeersHandler = new GetPeersHandler(this);
        this.dispatcher.registerHandler(MessageType.GET_PEERS, getPeersHandler);

        PeersHandler peersHandler = new PeersHandler(this);
        this.dispatcher.registerHandler(MessageType.PEERS, peersHandler);
    }

    public PeerManager(String nodeId, int requestedPort, Blockchain blockchain) {
        this(nodeId, requestedPort, blockchain, new Mempool());
    }


    public synchronized void start() throws IOException{
        if (running.getAndSet(true)){
            return; // Already running
        }
        this.serverSocket = new ServerSocket(this.requestedPort);
        this.actualPort = serverSocket.getLocalPort();

        this.serverThread = new Thread(this::acceptLoop);
        this.serverThread.setDaemon(true);
        this.serverThread.start();
        System.out.println("P2P Node [" + nodeId + "] listening on port " + actualPort);
    }

    private void acceptLoop(){
        while(running.get()&&!serverSocket.isClosed()){
            try {
                Socket clientSocket = serverSocket.accept();
                PeerConnection peerConnection = new PeerConnection(clientSocket, this.dispatcher);
                peerConnection.startListening(() -> removePeer(peerConnection));
            } catch (IOException e) {
                if (running.get()) {
                    System.err.println("Error accepting connection on port " + actualPort + ": " + e.getMessage());
                }
            }
        }
    }

    public PeerConnection connectTo(String host, int port) throws IOException{
        if (!running.get()){
            throw new IllegalStateException("PeerManager is not running. Call start() before connecting to peers.");
        }
        Socket socket = new Socket(host, port);
        PeerConnection peerConnection = new PeerConnection(socket, this.dispatcher);
        peerConnection.setState(ConnectionState.HANDSHAKING);
        HandshakePayload handshakePayload = new HandshakePayload(
                this.nodeId,
                this.actualPort,
                blockchain.getSize(),
                blockchain.getLatestBlock().getHash()
        );
        peerConnection.setRemotePeerInfo(new HandshakePayload("pending@" + host + ":" + port, port, 0, ""));
        peerConnection.startListening(() -> removePeer(peerConnection));
        String payload = MessageSerializer.serializePayload(handshakePayload);
        Message handshakeMessage = new Message(MessageType.HANDSHAKE, payload);
        peerConnection.send(handshakeMessage);
        return peerConnection;
    }

    public void broadcastTransaction(Transaction tx){
        try {
            String payload = MessageSerializer.serializePayload(TransactionPayload.fromTransaction(tx));
            Message message = new Message(MessageType.TRANSACTION, payload);
            this.broadcast(message, null);
        } catch (IOException e) {
            System.err.println("Failed to serialize transaction for broadcast: " + e.getMessage());
        }
    }

    public void broadcastBlock(Block block) {
        try {
            String payload = MessageSerializer.serializePayload(BlockPayload.fromBlock(block));
            Message msg = new Message(MessageType.BLOCK, payload);
            this.broadcast(msg, null);
        } catch (IOException e) {
            System.err.println("Failed to serialize block for broadcast: " + e.getMessage());
        }
    }

    public void broadcast(Message message, PeerConnection excludePeer){
        for(PeerConnection peer : activePeers.values()){
            if (peer!=excludePeer && peer.getState() == ConnectionState.ACTIVE) {
                try {
                    peer.send(message);
                } catch (IOException e) {
                    System.err.println("Failed to broadcast message to " + peer.getRemoteAddress() + ": " + e.getMessage());
                }
            }
        }
    }

    public void registerActivePeer(String peerNodeId, PeerConnection peer) {
        activePeers.put(peerNodeId, peer);
    }

    public void removePeer(PeerConnection peer) {
        activePeers.values().removeIf(p -> p == peer);
    }

    @Override
    public synchronized void close() {
        if (!running.getAndSet(false)) {
            return;
        }
        try {
            if (serverSocket != null && !serverSocket.isClosed()) {
                serverSocket.close();
            }
        } catch (IOException ignored) {}

        for (PeerConnection peer : activePeers.values()) {
            peer.close();
        }
        activePeers.clear();
    }

    public void sendPing(PeerConnection peer){
        try {
            Message message = new Message(
                MessageType.PING, 
                Message.generateRequestId(), 
                MessageSerializer.serializePayload(new PingPayload())
            );
            peer.send(message);
        } catch (IOException e) {
            System.err.println("Failed to send PING to " + peer.getRemoteAddress() + ": " + e.getMessage());
        }
    }

    public void pingAllPeers(){
        for (PeerConnection peer : this.activePeers.values()) {
            if (peer.getState() == ConnectionState.ACTIVE) {
                sendPing(peer);
            }
        }
    }

    public void checkPeerHealth(long timeoutMillis){
        long now = System.currentTimeMillis();
        for(Map.Entry<String, PeerConnection> entry : activePeers.entrySet()){
            PeerConnection peer = entry.getValue();
            if (now-peer.getLastSeen()>timeoutMillis) {
                System.out.println("Peer " + entry.getKey() + " timed out. Closing connection.");
                peer.close();
                activePeers.remove(entry.getKey());
            }
        }
    }

    public void requestPeers(PeerConnection peer){
        try {
            peer.send(
                new Message(
                    MessageType.GET_PEERS,
                    Message.generateRequestId(),
                    "{}"
                )
            );
        } catch (IOException e) {
            System.err.println("Failed to send GET_PEERS to " + peer.getRemoteAddress() + ": " + e.getMessage());
        }
    }

    public int getActualPort() {
        return actualPort;
    }

    public Map<String, PeerConnection> getActivePeers() {
        return activePeers;
    }

    public String getNodeId() {
        return nodeId;
    }

    public MessageDispatcher getDispatcher() {
        return dispatcher;
    }

    public Mempool getMempool(){
        return this.mempool;
    }

    public Blockchain getBlockchain(){
        return this.blockchain;
    }
}
