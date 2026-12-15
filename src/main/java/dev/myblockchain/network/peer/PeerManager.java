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
import dev.myblockchain.network.lan.LanDiscovery;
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
    private boolean enableLanDiscovery = false;
    private int lanDiscoveryPort = LanDiscovery.DEFAULT_DISCOVERY_PORT;
    private long lanAnnounceIntervalMs = LanDiscovery.DEFAULT_ANNOUNCE_INTERVAL_MS;
    private String publicHost = null;
    private LanDiscovery lanDiscovery;
    private final Set<String> inFlightLanPeers = ConcurrentHashMap.newKeySet();

    private static final int CONNECT_TIMEOUT_MILLIS = 5_000;
    public static final int MAX_ACTIVE_PEERS = 8;

    public PeerManager(String nodeId, int requestedPort, Blockchain blockchain, Mempool mempool) {
        this.nodeId = Objects.requireNonNull(nodeId, "nodeId cannot be null");
        this.requestedPort = requestedPort;
        this.blockchain = Objects.requireNonNull(blockchain, "blockchain cannot be null");
        this.mempool = Objects.requireNonNull(mempool, "mempool cannot be null");
        this.persistencePath = null;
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

        if (enableLanDiscovery && this.publicHost == null) {
            String detectedIp = LanDiscovery.detectLocalLanIp();
            if (detectedIp != null) {
                this.publicHost = detectedIp;
                log("[LAN] Tự động nhận diện địa chỉ IP LAN: " + this.publicHost + ":" + actualPort);
            }
        }

        this.serverThread = new Thread(this::acceptLoop);
        this.serverThread.setDaemon(true);
        this.serverThread.start();
        System.out.println("P2P Node [" + nodeId + "] listening on port " + actualPort);

        if (enableLanDiscovery) {
            try {
                String genesisHash = blockchain.getChain().get(0).getHash();
                this.lanDiscovery = new LanDiscovery(
                        this.nodeId,
                        this.actualPort,
                        genesisHash,
                        this.lanDiscoveryPort,
                        this.lanAnnounceIntervalMs,
                        this::handleLanPeerDiscovered,
                        () -> running.get() && activePeers.size() < MAX_ACTIVE_PEERS
                );
                this.lanDiscovery.start();
                log("[LAN] Đã bật tự động tìm kiếm Node trong mạng LAN (UDP Multicast "
                        + LanDiscovery.MULTICAST_GROUP + ":" + this.lanDiscoveryPort + ")");
            } catch (IOException e) {
                System.err.println("[LAN] Không thể khởi động LAN Discovery: " + e.getMessage());
            }
        }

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
                if (!isSelfAddress(r.host(), r.port())) {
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

    public boolean registerActivePeer(String peerNodeId, PeerConnection peer) {
        if (peerNodeId == null || peer == null) {
            return false;
        }
        synchronized (activePeers) {
            if (activePeers.containsKey(peerNodeId) || activePeers.size() >= MAX_ACTIVE_PEERS) {
                return false;
            }
            activePeers.put(peerNodeId, peer);
            return true;
        }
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
        if (lanDiscovery != null) {
            try {
                lanDiscovery.close();
            } catch (Exception ignored) {}
            lanDiscovery = null;
        }
        inFlightLanPeers.clear();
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
                if (isSelfAddress(target.getHostString(), target.getPort())) {
                    continue;
                }
                if (isAlreadyConnected(target.getHostString(), target.getPort())) {
                    continue;
                }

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
            .filter(target -> !isSelfAddress(target.getHostString(), target.getPort()))
            .filter(target -> !isAlreadyConnected(target.getHostString(), target.getPort()))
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

    private void handleLanPeerDiscovered(LanDiscovery.DiscoveredPeer peer) {
        if (!running.get() || peer == null) {
            return;
        }
        if (peer.nodeId().equals(this.nodeId) || isSelfAddress(peer.host(), peer.tcpPort())) {
            return;
        }
        addKnownPeer(peer.host(), peer.tcpPort());

        if (activePeers.size() >= MAX_ACTIVE_PEERS
                || activePeers.containsKey(peer.nodeId())
                || isAlreadyConnected(peer.host(), peer.tcpPort())) {
            return;
        }

        // Quy tắc tie-breaking: chỉ node có nodeId nhỏ hơn theo thứ tự từ điển mới chủ động gọi connectTo()
        // để tránh 2 node nối trùng 2 chiều cùng lúc.
        if (this.nodeId.compareTo(peer.nodeId()) >= 0) {
            return;
        }

        if (!inFlightLanPeers.add(peer.nodeId())) {
            return;
        }

        Thread connectThread = new Thread(() -> {
            try {
                connectTo(peer.host(), peer.tcpPort());
                log("[LAN] Tự động kết nối tới Node phát hiện qua LAN: "
                        + peer.nodeId() + "@" + peer.host() + ":" + peer.tcpPort());
            } catch (IOException e) {
                System.err.println("[LAN] Không thể kết nối tới "
                        + peer.nodeId() + "@" + peer.host() + ":" + peer.tcpPort() + ": " + e.getMessage());
            } finally {
                inFlightLanPeers.remove(peer.nodeId());
            }
        }, "lan-connect-" + peer.nodeId());
        connectThread.setDaemon(true);
        connectThread.start();
    }

    public boolean isSelfAddress(String host, int port) {
        if (port != this.actualPort || host == null) {
            return false;
        }
        String normalized = normalizeHost(host);
        if ("127.0.0.1".equals(normalized) || "localhost".equals(normalized) || "::1".equals(normalized)) {
            return true;
        }
        return this.publicHost != null && normalizeHost(this.publicHost).equals(normalized);
    }

    public boolean isAlreadyConnected(String host, int port) {
        if (host == null || port <= 0) {
            return false;
        }
        String targetHost = normalizeHost(host);
        return activePeers.values().stream().anyMatch(p -> {
            var info = p.getRemotePeerInfo();
            int remotePort = (info != null && info.listenPort() > 0) ? info.listenPort() : p.getRemotePort();
            if (remotePort != port) {
                return false;
            }
            String remoteHost = normalizeHost(p.getRemoteHost());
            String advertisedHost = (info != null && info.publicHost() != null && !info.publicHost().isBlank())
                    ? normalizeHost(info.publicHost())
                    : null;
            return targetHost.equals(remoteHost) || (advertisedHost != null && targetHost.equals(advertisedHost));
        });
    }

    private static String normalizeHost(String host) {
        String trimmed = host.trim().toLowerCase();
        return "localhost".equals(trimmed) ? "127.0.0.1" : trimmed;
    }

    public void addKnownPeer(String host, int port) {
        if (host != null && !host.isBlank() && port > 0 && port <= 65535) {
            if (!isSelfAddress(host, port)) {
                knownPeers.add(new InetSocketAddress(host, port));
            }
        }
    }

    public Set<InetSocketAddress> getKnownPeers() {
        return Collections.unmodifiableSet(knownPeers);
    }

    public void setEnableLanDiscovery(boolean enableLanDiscovery) {
        this.enableLanDiscovery = enableLanDiscovery;
    }

    public boolean isEnableLanDiscovery() {
        return this.enableLanDiscovery;
    }

    public void setLanDiscoveryPort(int lanDiscoveryPort) {
        this.lanDiscoveryPort = lanDiscoveryPort;
    }

    public int getLanDiscoveryPort() {
        return this.lanDiscoveryPort;
    }

    public void setLanAnnounceIntervalMs(long lanAnnounceIntervalMs) {
        this.lanAnnounceIntervalMs = lanAnnounceIntervalMs;
    }

    public void setPublicHost(String publicHost) {
        this.publicHost = publicHost;
    }

    public String getPublicHost() {
        return this.publicHost;
    }
}
