package dev.myblockchain.cli;

import java.io.IOException;
import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

import dev.myblockchain.core.Block;
import dev.myblockchain.core.Blockchain;
import dev.myblockchain.core.Mempool;
import dev.myblockchain.core.Transaction;
import dev.myblockchain.core.Wallet;
import dev.myblockchain.network.connection.PeerConnection;
import dev.myblockchain.network.peer.PeerManager;

/**
 * Lớp điều phối trung gian (Facade) kết nối tầng Core (Blockchain, Mempool, Wallet)
 * và tầng Network (PeerManager, P2P) mà không làm ô nhiễm mã nguồn của hai tầng này.
 */
public class BlockchainNode implements AutoCloseable {

    private final String nodeId;
    private final int port;
    private final Blockchain blockchain;
    private final Mempool mempool;
    private final PeerManager peerManager;
    private final NodeStorage storage;
    private volatile Wallet activeWallet;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final List<Consumer<String>> logListeners = new CopyOnWriteArrayList<>();

    public BlockchainNode(String nodeId, int port, int difficulty) {
        this(nodeId, port, difficulty, null);
    }

    public BlockchainNode(String nodeId, int port, int difficulty, Path dataDir) {
        this.nodeId = Objects.requireNonNull(nodeId, "nodeId cannot be null");
        this.port = port;
        this.blockchain = new Blockchain(difficulty);
        this.mempool = new Mempool();
        this.peerManager = new PeerManager(this.nodeId, this.port, this.blockchain, this.mempool);
        this.peerManager.addLogListener(this::log);

        if (dataDir != null) {
            this.storage = new NodeStorage(dataDir);
            this.peerManager.setPersistencePath(this.storage.getPeersPath());
            this.activeWallet = this.storage.loadWallet().orElseGet(() -> {
                Wallet created = new Wallet();
                persistWalletQuietly(created);
                return created;
            });
            restoreChainFromStorage();
            this.blockchain.setOnChainChanged(this::persistChainQuietly);
        } else {
            this.storage = null;
            this.activeWallet = new Wallet(); // Mặc định sinh ví ban đầu cho Node
        }
    }

    private void restoreChainFromStorage() {
        List<Block> savedBlocks = this.storage.loadChain();
        if (savedBlocks.size() <= 1) {
            return;
        }
        boolean restored = this.blockchain.replaceChain(savedBlocks);
        if (restored) {
            log("[STORAGE] Đã khôi phục chuỗi khối từ đĩa: " + this.blockchain.getSize()
                    + " blocks (" + this.storage.getChainPath() + ")");
        } else {
            log("[STORAGE] Cảnh báo: Bỏ qua dữ liệu chuỗi khối trên đĩa do không hợp lệ hoặc khác Genesis Hash.");
        }
    }

    private void persistChainQuietly(List<Block> blocks) {
        if (this.storage == null) {
            return;
        }
        try {
            this.storage.saveChain(blocks);
        } catch (IOException e) {
            System.err.println("[STORAGE] Không thể lưu chuỗi khối: " + e.getMessage());
        }
    }

    private void persistWalletQuietly(Wallet wallet) {
        if (this.storage == null || wallet == null) {
            return;
        }
        try {
            this.storage.saveWallet(wallet);
        } catch (IOException e) {
            System.err.println("[STORAGE] Không thể lưu ví: " + e.getMessage());
        }
    }

    public Path getDataDir() {
        return this.storage != null ? this.storage.getDataDir() : null;
    }

    public void addLogListener(Consumer<String> listener) {
        if (listener != null) {
            this.logListeners.add(listener);
        }
    }

    public void log(String message) {
        String timestamp = new SimpleDateFormat("HH:mm:ss").format(new Date());
        String logLine = "[" + timestamp + "] " + message;
        System.out.println(logLine);
        for (Consumer<String> listener : logListeners) {
            try {
                listener.accept(logLine);
            } catch (Exception ignored) {}
        }
    }

    public void addSeedNode(String host, int port) {
        this.peerManager.addSeedNode(host, port);
    }

    public void enableAutoDiscovery(boolean enabled) {
        this.peerManager.setAutoDiscoveryEnabled(enabled);
    }

    public boolean isAutoDiscoveryEnabled() {
        return this.peerManager.isAutoDiscoveryEnabled();
    }

    public void triggerAutoDiscovery() {
        this.peerManager.discoverBootstrapPeers();
    }

    public void setPersistencePath(Path path) {
        this.peerManager.setPersistencePath(path);
    }

    public Path getPersistencePath() {
        return this.peerManager.getPersistencePath();
    }

    public void setEnableLanDiscovery(boolean enabled) {
        this.peerManager.setEnableLanDiscovery(enabled);
    }

    public boolean isEnableLanDiscovery() {
        return this.peerManager.isEnableLanDiscovery();
    }

    public void setLanDiscoveryPort(int port) {
        this.peerManager.setLanDiscoveryPort(port);
    }

    public void setPublicHost(String host) {
        this.peerManager.setPublicHost(host);
    }

    public String getPublicHost() {
        return this.peerManager.getPublicHost();
    }

    public void saveActivePeers() {
        this.peerManager.saveActivePeers();
    }

    public synchronized void start() throws IOException {
        if (running.getAndSet(true)) {
            return;
        }
        this.peerManager.start();
        log("[NODE] Khởi động Blockchain Node [" + nodeId + "] trên cổng P2P " + getActualPort());
    }

    @Override
    public synchronized void close() {
        if (!running.getAndSet(false)) {
            return;
        }
        log("[NODE] Đang tắt Blockchain Node [" + nodeId + "]");
        persistWalletQuietly(this.activeWallet);
        persistChainQuietly(this.blockchain.getChain());
        this.peerManager.close();
    }

    public void connectPeer(String host, int port) throws IOException {
        log("[P2P] Chủ động kết nối tới peer: " + host + ":" + port);
        this.peerManager.connectTo(host, port);
    }

    /**
     * Đào khối mới: Gom pending txs trong Mempool, tạo Coinbase reward cho activeWallet,
     * đào PoW và phát tán block mới tới các peer trên mạng P2P.
     */
    public Block mineBlock(int maxBatchSize) {
        log("[MINER] Bắt đầu đào khối mới... Đang gom giao dịch từ Mempool (tối đa " + maxBatchSize + " txs)");
        Block minedBlock = this.blockchain.minePendingTransactions(this.activeWallet.getAddress(), this.mempool, maxBatchSize);
        if (minedBlock != null) {
            log("[POW] Đào thành công Block #" + minedBlock.getIndex() + " | Nonce: " + minedBlock.getNonce() + " | Hash: " + minedBlock.getHash().substring(0, 16) + "...");
            this.peerManager.broadcastBlock(minedBlock);
            log("[GOSSIP] Đã broadcast Block #" + minedBlock.getIndex() + " tới " + getActivePeers().size() + " peer(s)");
        }
        return minedBlock;
    }

    /**
     * Tạo và ký giao dịch chuyển coin từ activeWallet tới ví nhận, đưa vào Mempool cục bộ
     * và phát tán thông điệp TRANSACTION tới mạng P2P.
     */
    public Transaction sendTransaction(String receiverAddress, long amount) {
        Objects.requireNonNull(receiverAddress, "Receiver address cannot be null");
        if (amount <= 0) {
            throw new IllegalArgumentException("Amount must be strictly positive");
        }
        long onChainBalance = this.blockchain.getBalance(this.activeWallet.getAddress());
        long pendingOutgoing = this.mempool.getPendingOutgoing(this.activeWallet.getAddress());
        long availableBalance = onChainBalance - pendingOutgoing;
        if (availableBalance < amount) {
            throw new IllegalStateException("Số dư khả dụng không đủ! Số dư trên chuỗi: " + onChainBalance
                    + " coin, đang chờ duyệt trong Mempool: " + pendingOutgoing
                    + " coin -> Khả dụng: " + availableBalance + " coin, yêu cầu: " + amount + " coin");
        }

        Transaction tx = new Transaction(
                this.activeWallet.getAddress(),
                receiverAddress,
                amount,
                this.activeWallet.getPublicKeyHex()
        );
        tx.sign(this.activeWallet.getPrivateKey());

        boolean added = this.mempool.addTransaction(tx);
        if (!added) {
            throw new IllegalStateException("Không thể thêm giao dịch vào Mempool (có thể đã tồn tại hoặc không hợp lệ)");
        }
        log("[TX] Đã tạo & ký Tx " + tx.getTxId().substring(0, 16) + "... chuyển " + amount + " coin -> " + receiverAddress.substring(0, 16) + "...");
        this.peerManager.broadcastTransaction(tx);
        log("[GOSSIP] Đã broadcast giao dịch tới " + getActivePeers().size() + " peer(s)");
        return tx;
    }

    public Wallet createNewWallet() {
        this.activeWallet = new Wallet();
        persistWalletQuietly(this.activeWallet);
        return this.activeWallet;
    }

    public void setActiveWallet(Wallet wallet) {
        this.activeWallet = Objects.requireNonNull(wallet, "Wallet cannot be null");
        persistWalletQuietly(this.activeWallet);
    }

    public Wallet getActiveWallet() {
        return activeWallet;
    }

    public String getNodeId() {
        return nodeId;
    }

    public int getActualPort() {
        return peerManager.getActualPort();
    }

    public Blockchain getBlockchain() {
        return blockchain;
    }

    public Mempool getMempool() {
        return mempool;
    }

    public Map<String, PeerConnection> getActivePeers() {
        return Collections.unmodifiableMap(peerManager.getActivePeers());
    }

    public long getBalance(String address) {
        return blockchain.getBalance(address);
    }

    public long getPendingOutgoing(String address) {
        return mempool.getPendingOutgoing(address);
    }

    public long getAvailableBalance(String address) {
        long onChain = blockchain.getBalance(address);
        long pending = mempool.getPendingOutgoing(address);
        return Math.max(0L, onChain - pending);
    }

    public List<Block> getChain() {
        return blockchain.getChain();
    }

    public int getChainSize() {
        return blockchain.getSize();
    }

    public int getNextDifficulty() {
        return blockchain.getNextDifficulty();
    }

    public boolean isRunning() {
        return running.get();
    }
}
