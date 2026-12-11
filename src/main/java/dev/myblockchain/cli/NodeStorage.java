package dev.myblockchain.cli;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import dev.myblockchain.core.Block;
import dev.myblockchain.core.CryptoUtil;
import dev.myblockchain.core.Wallet;
import dev.myblockchain.network.message.payload.BlockPayload;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermission;
import java.security.KeyPair;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Quản lý thư mục dữ liệu bền vững (datadir) của một Blockchain Node:
 * - node-id.txt : Danh tính cố định của node qua các lần tắt/bật lại
 * - wallet.json : Cặp khóa ví (quyền 0600 trên POSIX) để không mất coin đã đào
 * - chain.json  : Bản sao chuỗi khối trên đĩa (luôn được thẩm định lại khi nạp)
 * - peers.json  : Danh bạ các peer đã kết nối (dùng chung với PeerPersistence)
 */
public class NodeStorage {
    private static final String NODE_ID_FILE = "node-id.txt";
    private static final String WALLET_FILE = "wallet.json";
    private static final String CHAIN_FILE = "chain.json";
    private static final String PEERS_FILE = "peers.json";

    private static final ObjectMapper MAPPER = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
            .enable(SerializationFeature.INDENT_OUTPUT);

    private final Path dataDir;

    public record WalletRecord(
            @JsonProperty("address") String address,
            @JsonProperty("publicKeyHex") String publicKeyHex,
            @JsonProperty("privateKeyHex") String privateKeyHex
    ) {}

    public NodeStorage(Path dataDir) {
        this.dataDir = Objects.requireNonNull(dataDir, "dataDir cannot be null");
    }

    public Path getDataDir() {
        return dataDir;
    }

    public Path getPeersPath() {
        return dataDir.resolve(PEERS_FILE);
    }

    public Path getWalletPath() {
        return dataDir.resolve(WALLET_FILE);
    }

    public Path getChainPath() {
        return dataDir.resolve(CHAIN_FILE);
    }

    public Path getNodeIdPath() {
        return dataDir.resolve(NODE_ID_FILE);
    }

    /**
     * Nạp nodeId đã lưu từ node-id.txt; nếu chưa có thì sinh mới và lưu bền vững xuống đĩa.
     */
    public static String loadOrCreateNodeId(Path dataDir, String prefix, boolean exactPrefix) throws IOException {
        Objects.requireNonNull(dataDir, "dataDir cannot be null");
        Path idPath = dataDir.resolve(NODE_ID_FILE);
        if (Files.exists(idPath) && Files.isRegularFile(idPath)) {
            String existing = Files.readString(idPath, StandardCharsets.UTF_8).trim();
            if (!existing.isEmpty() && !existing.contains("|") && existing.length() <= 64) {
                return existing;
            }
        }
        String generated = exactPrefix
                ? prefix
                : prefix + "-" + UUID.randomUUID().toString().substring(0, 4);
        writeBytesAtomic(idPath, generated.getBytes(StandardCharsets.UTF_8), false);
        return generated;
    }

    /**
     * Lưu ví hiện tại xuống wallet.json bằng ghi nguyên tử và giới hạn quyền chỉ chủ sở hữu đọc/ghi (0600).
     */
    public synchronized void saveWallet(Wallet wallet) throws IOException {
        Objects.requireNonNull(wallet, "wallet cannot be null");
        WalletRecord record = new WalletRecord(
                wallet.getAddress(),
                wallet.getPublicKeyHex(),
                CryptoUtil.privateKeyToHex(wallet.getPrivateKey())
        );
        byte[] json = MAPPER.writeValueAsBytes(record);
        writeBytesAtomic(getWalletPath(), json, true);
    }

    /**
     * Khôi phục ví từ wallet.json; trả về Optional.empty() nếu chưa có file hoặc file bị lỗi/giả mạo.
     */
    public synchronized Optional<Wallet> loadWallet() {
        Path walletPath = getWalletPath();
        if (!Files.exists(walletPath) || !Files.isRegularFile(walletPath)) {
            return Optional.empty();
        }
        try {
            if (Files.size(walletPath) == 0) {
                return Optional.empty();
            }
            WalletRecord record = MAPPER.readValue(walletPath.toFile(), WalletRecord.class);
            if (record == null || record.publicKeyHex() == null || record.privateKeyHex() == null) {
                return Optional.empty();
            }
            PublicKey pub = CryptoUtil.publicKeyFromHex(record.publicKeyHex());
            PrivateKey priv = CryptoUtil.privateKeyFromHex(record.privateKeyHex());
            Wallet wallet = new Wallet(new KeyPair(pub, priv));
            if (record.address() != null && !record.address().equals(wallet.getAddress())) {
                System.err.println("[STORAGE] Cảnh báo: Địa chỉ ví trong " + walletPath + " không khớp với PublicKey.");
                return Optional.empty();
            }
            return Optional.of(wallet);
        } catch (Exception e) {
            System.err.println("[STORAGE] Không thể nạp ví từ " + walletPath + ": " + e.getMessage());
            return Optional.empty();
        }
    }

    /**
     * Lưu toàn bộ chuỗi khối hiện tại xuống chain.json bằng ghi nguyên tử.
     */
    public synchronized void saveChain(List<Block> blocks) throws IOException {
        if (blocks == null || blocks.isEmpty()) {
            return;
        }
        List<BlockPayload> payloads = blocks.stream()
                .map(BlockPayload::fromBlock)
                .toList();
        byte[] json = MAPPER.writeValueAsBytes(payloads);
        writeBytesAtomic(getChainPath(), json, false);
    }

    /**
     * Đọc danh sách Block từ chain.json (dữ liệu thô chưa thẩm định; caller phải kiểm tra isValidChain/replaceChain).
     */
    public synchronized List<Block> loadChain() {
        Path chainPath = getChainPath();
        if (!Files.exists(chainPath) || !Files.isRegularFile(chainPath)) {
            return Collections.emptyList();
        }
        try {
            if (Files.size(chainPath) == 0) {
                return Collections.emptyList();
            }
            List<BlockPayload> payloads = MAPPER.readValue(
                    chainPath.toFile(),
                    new TypeReference<List<BlockPayload>>() {}
            );
            if (payloads == null || payloads.isEmpty()) {
                return Collections.emptyList();
            }
            return payloads.stream()
                    .map(BlockPayload::toBlock)
                    .toList();
        } catch (Exception e) {
            System.err.println("[STORAGE] Không thể nạp chuỗi khối từ " + chainPath + ": " + e.getMessage());
            return Collections.emptyList();
        }
    }

    private static void writeBytesAtomic(Path targetPath, byte[] content, boolean ownerOnly) throws IOException {
        Path parent = targetPath.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Path tmpFile = targetPath.resolveSibling(targetPath.getFileName().toString() + ".tmp");
        try {
            Files.write(tmpFile, content);
            if (ownerOnly) {
                setOwnerOnlyPermissionsQuietly(tmpFile);
            }
            try {
                Files.move(tmpFile, targetPath, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmpFile, targetPath, StandardCopyOption.REPLACE_EXISTING);
            }
            if (ownerOnly) {
                setOwnerOnlyPermissionsQuietly(targetPath);
            }
        } finally {
            Files.deleteIfExists(tmpFile);
        }
    }

    private static void setOwnerOnlyPermissionsQuietly(Path path) {
        try {
            Set<PosixFilePermission> perms = EnumSet.of(
                    PosixFilePermission.OWNER_READ,
                    PosixFilePermission.OWNER_WRITE
            );
            Files.setPosixFilePermissions(path, perms);
        } catch (UnsupportedOperationException | IOException ignored) {
            // Hệ điều hành không hỗ trợ POSIX permissions (ví dụ Windows)
        }
    }
}
