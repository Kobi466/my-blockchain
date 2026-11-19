package dev.myblockchain.network.peer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.stream.Collectors;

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
    private final Set<InetSocketAddress> knownPeers = ConcurrentHashMap.newKeySet();    
    private final AtomicBoolean running = new AtomicBoolean(false);
    private Thread serverThread;
    private ScheduledExecutorService heartbeatExecutor;
    private final List<InetSocketAddress> seedNodes = new CopyOnWriteArrayList<>();
    private final List<Consumer<String>> logListeners = new CopyOnWriteArrayList<>();
    private boolean autoDiscoveryEnabled = false;
    private Path persistencePath;
    private boolean enableUpnp = false;
    private String publicHost = null;
    private dev.myblockchain.network.nat.UpnpManager upnpManager;

    private static final int CONNECT_TIMEOUT_MILLIS = 5_000;
    public static final int MAX_ACTIVE_PEERS = 8;

    public PeerManager(String nodeId, int requestedPort, Blockchain blockchain, Mempool mempool) {
        this.nodeId = Objects.requireNonNull(nodeId, "nodeId cannot be null");
        this.requestedPort = requestedPort;
        this.blockchain = Objects.requireNonNull(blockchain, "blockchain cannot be null");
        this.mempool = Objects.requireNonNull(mempool, "mempool cannot be null");
        this.persistencePath = Path.of("peers-" + nodeId + ".json");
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
        if (running.get()) {
            return;
        }
        this.serverSocket = new ServerSocket(this.requestedPort);
        this.actualPort = serverSocket.getLocalPort();
        this.running.set(true);

        if (enableUpnp && this.publicHost == null) {
            try {
                this.upnpManager = new dev.myblockchain.network.nat.UpnpManager();
                this.publicHost = upnpManager.openPort(actualPort);
                if (this.publicHost != null) {
                    log("UPnP đã mở cổng thành công: " + this.publicHost + ":" + actualPort);
                }
            } catch (Exception e) {
                System.err.println("[UPnP] Lỗi mở cổng: " + e.getMessage());
            }
        }

        this.serverThread = new Thread(this::acceptLoop);
        this.serverThread.setDaemon(true);
        this.serverThread.start();
        System.out.println("P2P Node [" + nodeId + "] listening on port " + actualPort);

        //Ping pong 10s 1 lan giu ket noi socket va phat hien peer chet va xoa no
        this.heartbeatExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "peer-heartbeat-" + nodeId);
            t.setDaemon(true);
            return t;
        });
        this.heartbeatExecutor.scheduleAtFixedRate(() -> {
            if (running.get()) {
                pingAllPeers();
            if (activePeers.size() < MAX_ACTIVE_PEERS) {
                tryConnectMorePeers();
            }
            if (!activePeers.isEmpty()) {
                saveActivePeers();
            }
        }
        }, 10, 10, TimeUnit.SECONDS);

        if (persistencePath != null) {
            List<PeerRecord> saved = PeerPersistence.loadPeers(persistencePath);
            for (PeerRecord r : saved) {
                if (r.port() != actualPort) {
                    addSeedNode(r.host(), r.port());
                }
            }
            if (!saved.isEmpty()) {
                log("Đã nạp " + saved.size() + " peer từ tệp danh bạ " + persistencePath);
            }
        }

        if (!seedNodes.isEmpty()) {
            discoverBootstrapPeers();
        }
    }

    private void acceptLoop(){
        while(running.get()&&!serverSocket.isClosed()){
            try {
                Socket clientSocket = serverSocket.accept();
                clientSocket.setSoTimeout(30_000);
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
        Socket socket = new Socket();
        socket.connect(new InetSocketAddress(host, port), CONNECT_TIMEOUT_MILLIS);
        socket.setSoTimeout(30_000);
        PeerConnection peerConnection = new PeerConnection(socket, this.dispatcher);
        peerConnection.setState(ConnectionState.HANDSHAKING);
        HandshakePayload handshakePayload = new HandshakePayload(
                this.nodeId,
                this.publicHost,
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
        if (heartbeatExecutor != null) {
            heartbeatExecutor.shutdownNow();
        }
        if (upnpManager != null) {
            try {
                upnpManager.close();
            } catch (Exception ignored) {}
            upnpManager = null;
        }
        saveActivePeers();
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

    public synchronized void saveActivePeers() {
        if (persistencePath == null || activePeers.isEmpty()) {
            return;
        }
        List<PeerRecord> records = new ArrayList<>();
        for (Map.Entry<String, PeerConnection> entry : activePeers.entrySet()) {
            PeerConnection conn = entry.getValue();
            var info = conn.getRemotePeerInfo();
            int port = (info != null && info.listenPort() > 0) ? info.listenPort() : conn.getRemotePort();
            String host = conn.getRemoteHost();
            if (port > 0 && port <= 65535) {
                records.add(new PeerRecord(entry.getKey(), host, port, conn.getLastSeen()));
            }
        }
        try {
            PeerPersistence.savePeers(persistencePath, records);
        } catch (IOException e) {
            System.err.println("Không thể lưu danh bạ peers vào " + persistencePath + ": " + e.getMessage());
        }
    }

    public void setPersistencePath(Path path) {
        this.persistencePath = path;
    }

    public Path getPersistencePath() {
        return this.persistencePath;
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

    public void addLogListener(Consumer<String> listener) {
        if (listener != null) {
            this.logListeners.add(listener);
        }
    }

    public void log(String message) {
        for (Consumer<String> listener : logListeners) {
            try {
                listener.accept(message);
            } catch (Exception ignored) {}
        }
    }

    public void addSeedNode(String host, int port) {
        if (host != null && !host.isBlank() && port > 0 && port <= 65535) {
            this.seedNodes.add(new InetSocketAddress(host, port));
        }
    }

    public void setAutoDiscoveryEnabled(boolean enabled) {
        this.autoDiscoveryEnabled = enabled;
    }

    public boolean isAutoDiscoveryEnabled() {
        return this.autoDiscoveryEnabled;
    }

    public void discoverBootstrapPeers() {
        Thread discoveryThread = new Thread(() -> {
            try {
                Thread.sleep(500);
            } catch (InterruptedException ignored) {}

            List<InetSocketAddress> targets = new ArrayList<>(seedNodes);

            for (InetSocketAddress target : targets) {
                if (!running.get()) break;
                if (target.getPort() == actualPort && ("127.0.0.1".equals(target.getHostString()) || "localhost".equalsIgnoreCase(target.getHostString()))) {
                    continue;
                }
                boolean alreadyConnected = activePeers.values().stream().anyMatch(p -> {
                    var info = p.getRemotePeerInfo();
                    return info != null && info.listenPort() == target.getPort();
                });
                if (alreadyConnected) continue;

                Thread probeThread = new Thread(() -> {
                    try {
                        connectTo(target.getHostString(), target.getPort());
                        log("Tự động kết nối thành công tới seed peer: " + target.getHostString() + ":" + target.getPort());
                    } catch (Exception ignored) {
                        // Seed node not up yet, which is completely expected
                    }
                }, "probe-" + target.getPort());
                probeThread.setDaemon(true);
                probeThread.start();
            }
        }, "peer-bootstrap-" + nodeId);
        discoveryThread.setDaemon(true);
        discoveryThread.start();
    }

    public void tryConnectMorePeers(){
        if (this.activePeers.size()>=MAX_ACTIVE_PEERS||!running.get()) {
            return;
        }
        List<InetSocketAddress> candidates = knownPeers.stream()
            .filter(target -> activePeers.values().stream().noneMatch(p -> {
                var info = p.getRemotePeerInfo();
                return info != null && info.listenPort() == target.getPort();
            }))
            .collect(Collectors.toList());

        if (candidates.isEmpty()) return;
        Collections.shuffle(candidates);
        InetSocketAddress chosen = candidates.get(0);
    
        Thread t = new Thread(() -> {
            try {
                connectTo(chosen.getHostString(), chosen.getPort());
            } catch (Exception ignored) {
                
            }
        }, "partial-connect-" + chosen.getPort());
        t.setDaemon(true);
        t.start();
    }

    public void addKnownPeer(String host, int port) {
        if (host != null && !host.isBlank() && port > 0 && port <= 65535) {
            if (!("localhost".equalsIgnoreCase(host) || "127.0.0.1".equals(host)) || port != actualPort) {
                knownPeers.add(new InetSocketAddress(host, port));
            }
        }
    }

    public Set<InetSocketAddress> getKnownPeers() {
        return Collections.unmodifiableSet(knownPeers);
    }

    public void setEnableUpnp(boolean enableUpnp) {
        this.enableUpnp = enableUpnp;
    }

    public boolean isEnableUpnp() {
        return this.enableUpnp;
    }

    public void setPublicHost(String publicHost) {
        this.publicHost = publicHost;
    }

    public String getPublicHost() {
        return this.publicHost;
    }
}
